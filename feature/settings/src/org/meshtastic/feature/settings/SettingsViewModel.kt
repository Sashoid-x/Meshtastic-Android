/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.meshtastic.feature.settings

import androidx.lifecycle.ViewModel
import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import okio.BufferedSink
import org.meshtastic.core.common.BuildConfigProvider
import org.meshtastic.core.common.database.DatabaseManager
import org.meshtastic.core.common.state.HiddenFeaturesUnlock
import org.meshtastic.core.common.util.CommonUri
import org.meshtastic.core.common.util.UnitsOverride
import org.meshtastic.core.domain.usecase.settings.ExportDataUseCase
import org.meshtastic.core.domain.usecase.settings.ExportMessagesUseCase
import org.meshtastic.core.domain.usecase.settings.ExportNodeDatabaseUseCase
import org.meshtastic.core.domain.usecase.settings.ImportMessagesFromCsvUseCase
import org.meshtastic.core.domain.usecase.settings.ImportMessagesUseCase
import org.meshtastic.core.domain.usecase.settings.IsOtaCapableUseCase
import org.meshtastic.core.domain.usecase.settings.SetMeshLogSettingsUseCase
import org.meshtastic.core.model.AppUpdateCheckState
import org.meshtastic.core.model.BackupPacketType
import org.meshtastic.core.model.ImgbbExpiration
import org.meshtastic.core.model.MeshpicRetention
import org.meshtastic.core.model.MessageImportResult
import org.meshtastic.core.model.MyNodeInfo
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.NodeListDensity
import org.meshtastic.core.model.PhotoHostingProvider
import org.meshtastic.core.model.ReactionNotificationMode
import org.meshtastic.core.model.util.RANGE_TEST_PORT
import org.meshtastic.core.repository.AppUpdateService
import org.meshtastic.core.repository.FileService
import org.meshtastic.core.repository.MeshLogPrefs
import org.meshtastic.core.repository.NodeRepository
import org.meshtastic.core.repository.NotificationPrefs
import org.meshtastic.core.repository.RadioConfigRepository
import org.meshtastic.core.repository.RadioController
import org.meshtastic.core.repository.UiPrefs
import org.meshtastic.core.ui.viewmodel.safeLaunch
import org.meshtastic.core.ui.viewmodel.stateInWhileSubscribed
import org.meshtastic.proto.LocalConfig
import org.meshtastic.sdk.ConnectionState

private const val PEEK_SAMPLE_SIZE_BYTES = 1024L
private const val UTF8_BOM_SIZE = 3L
private val UTF8_BOM = okio.ByteString.of(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

@ViewModelKey
@ContributesIntoMap(AppScope::class, binding<ViewModel>())
@Suppress("LongParameterList", "TooManyFunctions")
class SettingsViewModel(
    radioConfigRepository: RadioConfigRepository,
    private val radioController: RadioController,
    nodeRepository: NodeRepository,
    private val uiPrefs: UiPrefs,
    private val buildConfigProvider: BuildConfigProvider,
    private val databaseManager: DatabaseManager,
    private val meshLogPrefs: MeshLogPrefs,
    private val notificationPrefs: NotificationPrefs,
    private val setMeshLogSettingsUseCase: SetMeshLogSettingsUseCase,
    private val exportDataUseCase: ExportDataUseCase,
    private val exportNodeDatabaseUseCase: ExportNodeDatabaseUseCase,
    private val exportMessagesUseCase: ExportMessagesUseCase,
    private val importMessagesUseCase: ImportMessagesUseCase,
    private val importMessagesFromCsvUseCase: ImportMessagesFromCsvUseCase,
    isOtaCapableUseCase: IsOtaCapableUseCase,
    private val fileService: FileService,
    private val hiddenFeaturesUnlock: HiddenFeaturesUnlock,
    private val appUpdateService: AppUpdateService,
) : ViewModel() {
    val myNodeInfo: StateFlow<MyNodeInfo?> = nodeRepository.myNodeInfo

    val myNodeNum
        get() = myNodeInfo.value?.myNodeNum

    val ourNodeInfo: StateFlow<Node?> = nodeRepository.ourNodeInfo

    val isConnected =
        radioController.connectionState
            .map { it is ConnectionState.Connected }
            .stateInWhileSubscribed(initialValue = false)

    val localConfig: StateFlow<LocalConfig> =
        radioConfigRepository.localConfigFlow.stateInWhileSubscribed(initialValue = LocalConfig.Builder().build())

    val provideLocation: StateFlow<Boolean> =
        myNodeInfo
            .flatMapLatest { myNodeEntity ->
                // When myNodeInfo changes, set up emissions for the "provide-location-nodeNum" pref.
                if (myNodeEntity == null) {
                    flowOf(false)
                } else {
                    uiPrefs.shouldProvideNodeLocation(myNodeEntity.myNodeNum)
                }
            }
            .stateInWhileSubscribed(initialValue = false)

    fun startProvidingLocation() {
        radioController.startProvideLocation()
    }

    fun stopProvidingLocation() {
        radioController.stopProvideLocation()
    }

    // Process-scoped shared state so other features (e.g. the nightly firmware channel) see the same unlock.
    val hiddenFeaturesUnlocked: StateFlow<Boolean> = hiddenFeaturesUnlock.unlocked

    val appVersionName
        get() = buildConfigProvider.versionName

    val updateCheckState: StateFlow<AppUpdateCheckState> = appUpdateService.updateState

    fun checkForUpdates() {
        safeLaunch { appUpdateService.checkForUpdates(isManual = true) }
    }

    fun dismissUpdate() {
        appUpdateService.dismissUpdate()
    }

    fun skipUpdate(version: String) {
        appUpdateService.skipVersion(version)
    }

    val isOtaCapable: StateFlow<Boolean> = isOtaCapableUseCase().stateInWhileSubscribed(initialValue = false)

    // Device DB cache limit (bounded by DatabaseConstants)
    val dbCacheLimit: StateFlow<Int> = databaseManager.cacheLimit

    fun setDbCacheLimit(limit: Int) {
        databaseManager.setCacheLimit(limit)
    }

    /** How many currently-cached device databases would be evicted if the cache limit were lowered to [limit]. */
    suspend fun cachedDeviceCountExceeding(limit: Int): Int =
        (databaseManager.cachedDeviceDbCount() - limit).coerceAtLeast(0)

    // Notifications
    val messagesEnabled = notificationPrefs.messagesEnabled
    val nodeEventsEnabled = notificationPrefs.nodeEventsEnabled
    val lowBatteryEnabled = notificationPrefs.lowBatteryEnabled
    val reactionsEnabled = notificationPrefs.reactionsEnabled
    val newWaypointsEnabled = notificationPrefs.newWaypointsEnabled

    fun setMessagesEnabled(enabled: Boolean) = notificationPrefs.setMessagesEnabled(enabled)

    fun setNodeEventsEnabled(enabled: Boolean) = notificationPrefs.setNodeEventsEnabled(enabled)

    fun setLowBatteryEnabled(enabled: Boolean) = notificationPrefs.setLowBatteryEnabled(enabled)

    fun setReactionsEnabled(enabled: Boolean) = notificationPrefs.setReactionsEnabled(enabled)

    fun setNewWaypointsEnabled(enabled: Boolean) = notificationPrefs.setNewWaypointsEnabled(enabled)

    // MeshLog retention period (bounded by MeshLogPrefsImpl constants)
    val meshLogRetentionDays: StateFlow<Int>
        field: MutableStateFlow<Int> = MutableStateFlow(meshLogPrefs.retentionDays.value)

    val meshLogLoggingEnabled: StateFlow<Boolean>
        field: MutableStateFlow<Boolean> = MutableStateFlow(meshLogPrefs.loggingEnabled.value)

    fun setMeshLogRetentionDays(days: Int) {
        setMeshLogSettingsUseCase.setRetentionDays(days)
        meshLogRetentionDays.value = days.coerceIn(MeshLogPrefs.MIN_RETENTION_DAYS, MeshLogPrefs.MAX_RETENTION_DAYS)
    }

    fun setMeshLogLoggingEnabled(enabled: Boolean) {
        setMeshLogSettingsUseCase.setLoggingEnabled(enabled)
        meshLogLoggingEnabled.value = enabled
    }

    fun setProvideLocation(value: Boolean) {
        myNodeNum?.let { uiPrefs.setShouldProvideNodeLocation(it, value) }
    }

    val theme = uiPrefs.theme

    fun setTheme(theme: Int) {
        uiPrefs.setTheme(theme)
    }

    val unitsOverride = uiPrefs.unitsOverride

    fun setUnitsOverride(override: UnitsOverride) {
        uiPrefs.setUnitsOverride(override.value)
    }

    val showFullMessageTimestamps = uiPrefs.showFullMessageTimestamps

    fun setShowFullMessageTimestamps(show: Boolean) {
        uiPrefs.setShowFullMessageTimestamps(show)
    }

    val textCompressionEnabled = uiPrefs.textCompressionEnabled

    fun setTextCompressionEnabled(enabled: Boolean) {
        uiPrefs.setTextCompressionEnabled(enabled)
    }

    val pixelArtEnabled = uiPrefs.pixelArtEnabled

    fun setPixelArtEnabled(enabled: Boolean) {
        uiPrefs.setPixelArtEnabled(enabled)
    }

    val meshPicEnabled = uiPrefs.meshPicEnabled

    fun setMeshPicEnabled(enabled: Boolean) {
        uiPrefs.setMeshPicEnabled(enabled)
    }

    val meshVoiceEnabled = uiPrefs.meshVoiceEnabled

    fun setMeshVoiceEnabled(enabled: Boolean) {
        uiPrefs.setMeshVoiceEnabled(enabled)
    }

    val photoHostingEnabled = uiPrefs.photoHostingEnabled

    fun setPhotoHostingEnabled(enabled: Boolean) {
        uiPrefs.setPhotoHostingEnabled(enabled)
    }

    val photoHostingProvider = uiPrefs.photoHostingProvider

    fun setPhotoHostingProvider(provider: PhotoHostingProvider) {
        uiPrefs.setPhotoHostingProvider(provider)
    }

    val imgbbApiKey = uiPrefs.imgbbApiKey

    fun setImgbbApiKey(apiKey: String) {
        uiPrefs.setImgbbApiKey(apiKey)
    }

    val imgbbExpiration = uiPrefs.imgbbExpiration

    fun setImgbbExpiration(expiration: ImgbbExpiration) {
        uiPrefs.setImgbbExpiration(expiration)
    }

    val meshpicRetention = uiPrefs.meshpicRetention

    fun setMeshpicRetention(retention: MeshpicRetention) {
        uiPrefs.setMeshpicRetention(retention)
    }

    val linkPreviewEnabled = uiPrefs.linkPreviewEnabled

    fun setLinkPreviewEnabled(enabled: Boolean) {
        uiPrefs.setLinkPreviewEnabled(enabled)
    }

    val insertPhotoLinkEnabled = uiPrefs.insertPhotoLinkEnabled

    fun setInsertPhotoLinkEnabled(enabled: Boolean) {
        uiPrefs.setInsertPhotoLinkEnabled(enabled)
    }

    val showBellButton = uiPrefs.showBellButton

    fun setShowBellButton(show: Boolean) {
        uiPrefs.setShowBellButton(show)
    }

    val reactionNotificationMode = uiPrefs.reactionNotificationMode

    fun setReactionNotificationMode(mode: ReactionNotificationMode) {
        uiPrefs.setReactionNotificationMode(mode)
    }

    val pinnedMessagesEnabled = uiPrefs.pinnedMessagesEnabled

    fun setPinnedMessagesEnabled(enabled: Boolean) {
        uiPrefs.setPinnedMessagesEnabled(enabled)
    }

    val autoTopologyDiscoveryEnabled = uiPrefs.autoTopologyDiscoveryEnabled

    fun setAutoTopologyDiscoveryEnabled(enabled: Boolean) {
        uiPrefs.setAutoTopologyDiscoveryEnabled(enabled)
    }

    val autoTopologyDiscoveryIntervalMinutes = uiPrefs.autoTopologyDiscoveryIntervalMinutes

    fun setAutoTopologyDiscoveryIntervalMinutes(minutes: Int) {
        uiPrefs.setAutoTopologyDiscoveryIntervalMinutes(minutes)
    }

    val advThemeColorsJson = uiPrefs.advThemeColorsJson

    fun setAdvThemeColorsJson(json: String) {
        uiPrefs.setAdvThemeColorsJson(json)
    }

    fun setAdvThemeColors(colors: org.meshtastic.core.model.AdvThemeColors) {
        uiPrefs.setAdvThemeColorsJson(colors.toJson())
    }

    fun resetAdvThemeColors() {
        uiPrefs.setAdvThemeColorsJson("")
    }

    val messageBubbleSpacing = uiPrefs.messageBubbleSpacing

    fun setMessageBubbleSpacing(spacing: Int) {
        uiPrefs.setMessageBubbleSpacing(spacing)
    }

    val messageBubblePadding = uiPrefs.messageBubblePadding

    fun setMessageBubblePadding(padding: Int) {
        uiPrefs.setMessageBubblePadding(padding)
    }

    val messageBubbleCornerRadius = uiPrefs.messageBubbleCornerRadius

    fun setMessageBubbleCornerRadius(radius: Int) {
        uiPrefs.setMessageBubbleCornerRadius(radius)
    }

    val messageFontSizeScale = uiPrefs.messageFontSizeScale

    fun setMessageFontSizeScale(scale: Float) {
        uiPrefs.setMessageFontSizeScale(scale)
    }

    val reactionChipSpacing = uiPrefs.reactionChipSpacing

    fun setReactionChipSpacing(spacing: Int) {
        uiPrefs.setReactionChipSpacing(spacing)
    }

    val pressureInMmHg = uiPrefs.pressureInMmHg

    fun setPressureInMmHg(enabled: Boolean) {
        uiPrefs.setPressureInMmHg(enabled)
    }

    /** Set the application locale. Empty string means system default. */
    fun setLocale(languageTag: String) {
        uiPrefs.setLocale(languageTag)
    }

    fun showAppIntro() {
        uiPrefs.setAppIntroCompleted(false)
    }

    fun unlockHiddenFeatures() {
        hiddenFeaturesUnlock.unlock()
    }

    /**
     * Export all persisted packet data to a CSV file at the given URI.
     *
     * @param uri The destination URI for the CSV file.
     * @param filterPortnum If provided, only packets with this port number will be exported.
     */
    fun saveDataCsv(uri: CommonUri, filterPortnum: Int? = null) {
        safeLaunch(tag = "saveDataCsv") {
            fileService.write(uri) { writer -> performDataExport(writer, filterPortnum) }
        }
    }

    /** Export only Range Test packets, from radios older than 2.8 that still run the module. */
    fun saveRangeTestCsv(uri: CommonUri) = saveDataCsv(uri, filterPortnum = RANGE_TEST_PORT.value)

    private suspend fun performDataExport(writer: BufferedSink, filterPortnum: Int?) {
        val myNodeNum = myNodeNum ?: return
        exportDataUseCase(writer, myNodeNum, filterPortnum)
    }

    /** Export the current device's node database as a JSON file at the given URI. */
    fun saveNodeDbJson(uri: CommonUri) {
        safeLaunch(tag = "saveNodeDbJson") { fileService.write(uri) { sink -> exportNodeDatabaseUseCase(sink) } }
    }

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    /** Export chat messages, reactions, and conversation settings to a JSON file at the given URI. */
    fun exportMessages(
        uri: CommonUri,
        types: Set<BackupPacketType> = BackupPacketType.entries.toSet(),
        onResult: (Boolean, Int) -> Unit,
    ) {
        _isExporting.value = true
        safeLaunch(tag = "exportMessages") {
            try {
                var count = 0
                val success = fileService.write(uri) { sink -> count = exportMessagesUseCase(sink, types) }
                onResult(success, count)
            } finally {
                _isExporting.value = false
            }
        }
    }

    /** Import chat messages, reactions, and conversation settings from a JSON or CSV file at the given URI. */
    @Suppress("TooGenericExceptionCaught")
    fun importMessages(
        uri: CommonUri,
        types: Set<BackupPacketType> = BackupPacketType.entries.toSet(),
        onResult: (Boolean, MessageImportResult?, String?) -> Unit,
    ) {
        _isImporting.value = true
        safeLaunch(tag = "importMessages") {
            var result: MessageImportResult? = null
            var errorMsg: String? = null
            try {
                val success =
                    fileService.read(uri) { source ->
                        try {
                            val peeked = source.peek()
                            if (peeked.rangeEquals(0, UTF8_BOM)) {
                                peeked.skip(UTF8_BOM_SIZE)
                            }
                            peeked.request(PEEK_SAMPLE_SIZE_BYTES)
                            val sample = peeked.readUtf8(peeked.buffer.size).trim().trim('\uFEFF')
                            val isJson = sample.startsWith("{") || sample.startsWith("[")
                            result =
                                if (isJson) {
                                    importMessagesUseCase(source, types)
                                } else {
                                    importMessagesFromCsvUseCase(source, types)
                                }
                        } catch (e: Exception) {
                            Logger.e(e) { "Error parsing import stream: ${e.message}" }
                            errorMsg = e.message ?: e.toString()
                            throw e
                        }
                    }
                onResult(success && result != null, result, errorMsg)
            } catch (e: Exception) {
                Logger.e(e) { "Unhandled error during importMessages: ${e.message}" }
                onResult(false, null, errorMsg ?: e.message ?: e.toString())
            } finally {
                _isImporting.value = false
            }
        }
    }

    // Node list layout preferences
    val nodeListDensity = uiPrefs.nodeListDensity
    val shouldShowPower = uiPrefs.shouldShowPower
    val shouldShowLastHeard = uiPrefs.shouldShowLastHeard
    val lastHeardIsRelative = uiPrefs.lastHeardIsRelative
    val shouldShowLocation = uiPrefs.shouldShowLocation
    val shouldShowHops = uiPrefs.shouldShowHops
    val shouldShowSignal = uiPrefs.shouldShowSignal
    val shouldShowChannel = uiPrefs.shouldShowChannel
    val shouldShowRole = uiPrefs.shouldShowRole
    val shouldShowTelemetry = uiPrefs.shouldShowTelemetry

    fun setNodeListDensity(value: String) = uiPrefs.setNodeListDensity(value)

    fun setShouldShowPower(value: Boolean) = uiPrefs.setShouldShowPower(value)

    fun setShouldShowLastHeard(value: Boolean) = uiPrefs.setShouldShowLastHeard(value)

    fun setLastHeardIsRelative(value: Boolean) = uiPrefs.setLastHeardIsRelative(value)

    fun setShouldShowLocation(value: Boolean) = uiPrefs.setShouldShowLocation(value)

    fun setShouldShowHops(value: Boolean) = uiPrefs.setShouldShowHops(value)

    fun setShouldShowSignal(value: Boolean) = uiPrefs.setShouldShowSignal(value)

    fun setShouldShowChannel(value: Boolean) = uiPrefs.setShouldShowChannel(value)

    fun setShouldShowRole(value: Boolean) = uiPrefs.setShouldShowRole(value)

    fun setShouldShowTelemetry(value: Boolean) = uiPrefs.setShouldShowTelemetry(value)

    // Aggregated node list settings — nested combines because typed overloads max at 5 args
    val nodeListSettings =
        combine(
            combine(
                nodeListDensity,
                shouldShowPower,
                shouldShowLastHeard,
                lastHeardIsRelative,
                shouldShowLocation,
            ) { density, power, lastHeard, heardRelative, location ->
                NodeListSettingsState(
                    density = NodeListDensity.fromName(density),
                    showPower = power,
                    showLastHeard = lastHeard,
                    lastHeardIsRelative = heardRelative,
                    showLocation = location,
                )
            },
            combine(shouldShowHops, shouldShowSignal, shouldShowChannel, shouldShowRole, shouldShowTelemetry) {
                    hops,
                    signal,
                    channel,
                    role,
                    telemetry,
                ->
                NodeListSettingsState(
                    showHops = hops,
                    showSignal = signal,
                    showChannel = channel,
                    showRole = role,
                    showTelemetry = telemetry,
                )
            },
        ) { first, second ->
            first.copy(
                showHops = second.showHops,
                showSignal = second.showSignal,
                showChannel = second.showChannel,
                showRole = second.showRole,
                showTelemetry = second.showTelemetry,
            )
        }
            .stateInWhileSubscribed(initialValue = NodeListSettingsState())
}

/** Aggregated state for node list display settings to reduce recomposition overhead. */
data class NodeListSettingsState(
    val density: NodeListDensity = NodeListDensity.COMPLETE,
    val showPower: Boolean = false,
    val showLastHeard: Boolean = false,
    val lastHeardIsRelative: Boolean = false,
    val showLocation: Boolean = false,
    val showHops: Boolean = false,
    val showSignal: Boolean = false,
    val showChannel: Boolean = false,
    val showRole: Boolean = false,
    val showTelemetry: Boolean = false,
)
