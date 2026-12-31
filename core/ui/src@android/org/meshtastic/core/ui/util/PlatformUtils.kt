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
@file:Suppress(
    "TooManyFunctions",
    "LongMethod",
    "MagicNumber",
    "CyclomaticComplexMethod",
    "ComposableParamOrder",
    "TooGenericExceptionCaught",
    "ReturnCount",
)

package org.meshtastic.core.ui.util

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import co.touchlab.kermit.Logger
import com.eygraber.uri.toAndroidUri
import com.eygraber.uri.toKmpUri
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.meshtastic.core.common.gpsDisabled
import org.meshtastic.core.common.hasBluetoothLe
import org.meshtastic.core.common.util.CommonUri
import org.meshtastic.core.common.util.ioDispatcher
import org.meshtastic.core.resources.getStringSuspend
import java.io.File
import java.net.URLEncoder
import java.util.UUID

@Composable
actual fun rememberShareText(): (text: String, subject: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { text, subject ->
            try {
                val send =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                    }
                context.startActivity(
                    Intent.createChooser(send, subject).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
                )
            } catch (ex: ActivityNotFoundException) {
                Logger.d { "No app available to share to: $ex" }
            }
        }
    }
}

actual fun shareSavesImage(): Boolean = false

@Composable
actual fun rememberShareTextWithImage(): (text: String, subject: String, image: ImageBitmap) -> Unit {
    val context = LocalContext.current
    val shareText = rememberShareText()
    return remember(context, shareText) {
        { text, subject, image ->
            val uri = writeSharedQrPng(context, image)
            if (uri == null) {
                shareText(text, subject)
            } else {
                try {
                    val send =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_TEXT, text)
                            putExtra(Intent.EXTRA_SUBJECT, subject)
                            clipData = ClipData.newRawUri(null, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    val textOnly =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                            putExtra(Intent.EXTRA_SUBJECT, subject)
                        }
                    context.startActivity(
                        Intent.createChooser(send, subject).apply {
                            putExtra(Intent.EXTRA_ALTERNATE_INTENTS, arrayOf(textOnly))
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                    )
                } catch (ex: ActivityNotFoundException) {
                    Logger.d { "No app available to share to: $ex" }
                }
            }
        }
    }
}

@Composable
actual fun rememberOpenNfcSettings(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        {
            val intent = Intent(Settings.ACTION_NFC_SETTINGS)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(intent)
        }
    }
}

@Composable
actual fun rememberShowToast(): suspend (String) -> Unit {
    val context = LocalContext.current
    return remember(context) { { text -> context.showToast(text) } }
}

@Composable
actual fun rememberShowToastResource(): suspend (StringResource) -> Unit {
    val context = LocalContext.current
    return remember(context) { { stringResource -> context.showToast(getStringSuspend(stringResource)) } }
}

@Composable
actual fun rememberOpenMap(): (latitude: Double, longitude: Double, label: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { lat, lon, label ->
            val encodedLabel = URLEncoder.encode(label, "utf-8")
            val uri = "geo:0,0?q=$lat,$lon&z=17&label=$encodedLabel".toUri()
            val intent = Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

            try {
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                }
            } catch (ex: ActivityNotFoundException) {
                Logger.d { "Failed to open geo intent: $ex" }
            }
        }
    }
}

@Composable
actual fun rememberOpenUrl(): (url: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { url ->
            try {
                val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            } catch (ex: ActivityNotFoundException) {
                Logger.d { "Failed to open URL intent: $ex" }
            }
        }
    }
}

@Composable
@Suppress("Wrapping")
actual fun rememberSaveFileLauncher(
    onUriReceived: (org.meshtastic.core.common.util.CommonUri) -> Unit,
): (defaultFilename: String, mimeType: String) -> Unit {
    val launcher =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == android.app.Activity.RESULT_OK) {
                result.data?.data?.let { uri -> onUriReceived(uri.toKmpUri()) }
            }
        }

    return remember(launcher) {
        { defaultFilename, mimeType ->
            val intent =
                Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = mimeType
                    putExtra(Intent.EXTRA_TITLE, defaultFilename)
                }
            launcher.launch(intent)
        }
    }
}

@Composable
actual fun rememberOpenDocumentTreeLauncher(onTreeUriSelect: (CommonUri?) -> Unit): () -> Unit {
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            onTreeUriSelect(uri?.toKmpUri())
        }
    return remember(launcher) { { launcher.launch(null) } }
}

// HyperOS 4 / Android 17 intercepts the legacy file picker with Mi File Manager and fails to deliver its result
// (`deliverResultsIfNeeded` NPE). The system photo picker is a different surface and is not affected, so visual media
// goes through it; documents remain the fallback for other MIME types and older devices without the photo picker.
private const val MAX_PICKED_MEDIA = 6

private fun isVisualMediaMimeType(mimeType: String): Boolean =
    mimeType.startsWith("image/") || mimeType.startsWith("video/")

private fun visualMediaRequest(mimeTypes: List<String>): PickVisualMediaRequest = PickVisualMediaRequest(
    when {
        mimeTypes.none { it.startsWith("video/") } -> ActivityResultContracts.PickVisualMedia.ImageOnly
        mimeTypes.none { it.startsWith("image/") } -> ActivityResultContracts.PickVisualMedia.VideoOnly
        else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
    },
)

@Composable
actual fun rememberOpenFileLauncher(onUriReceived: (CommonUri?) -> Unit): (mimeType: String) -> Unit {
    val visualLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            onUriReceived(uri?.toKmpUri())
        }
    val documentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            onUriReceived(uri?.toKmpUri())
        }
    return remember(visualLauncher, documentLauncher) {
        { mimeType ->
            if (isVisualMediaMimeType(mimeType)) {
                visualLauncher.launch(visualMediaRequest(listOf(mimeType)))
            } else {
                documentLauncher.launch(mimeType)
            }
        }
    }
}

@Composable
actual fun rememberOpenMultipleFilesLauncher(onUrisSelect: (List<CommonUri>) -> Unit): (mimeType: String) -> Unit {
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED_MEDIA)) { uris ->
            onUrisSelect(uris.map { it.toKmpUri() })
        }
    return remember(launcher) {
        { mimeType -> launcher.launch(visualMediaRequest(listOf(mimeType))) }
    }
}

@Composable
actual fun rememberOpenMultipleDocumentsLauncher(
    onUrisSelect: (List<CommonUri>) -> Unit,
): (mimeTypes: List<String>) -> Unit {
    val visualLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED_MEDIA)) { uris ->
            onUrisSelect(uris.map { it.toKmpUri() })
        }
    val documentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            onUrisSelect(uris.map { it.toKmpUri() })
        }
    return remember(visualLauncher, documentLauncher) {
        { mimeTypes ->
            val visualOnly = mimeTypes.isNotEmpty() && mimeTypes.all(::isVisualMediaMimeType)
            if (visualOnly) {
                visualLauncher.launch(visualMediaRequest(mimeTypes))
            } else {
                documentLauncher.launch(mimeTypes.toTypedArray())
            }
        }
    }
}

@Composable
actual fun rememberOpenLocationSettings(): () -> Unit {
    val launcher =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
        ) { _ ->
        }
    return remember(launcher) {
        {
            try {
                launcher.launch(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            } catch (ex: ActivityNotFoundException) {
                Logger.w(ex) { "No location settings activity available" }
            }
        }
    }
}

// API level at which ACCESS_LOCAL_NETWORK became a real runtime permission (Android 17 / API 37).
// Hardcoded as an integer literal because Build.VERSION_CODES does not yet expose a named constant
// for API 37 in the SDK we compile against (current max named constant is VANILLA_ICE_CREAM / API 35).
// On older API levels the permission string is unknown to the system and requestPermission() returns
// an immediate denial, which would incorrectly disable any caller that disables itself on denial.
private const val LOCAL_NETWORK_PERMISSION_API = 37

@Composable
actual fun isGpsDisabled(): Boolean {
    val context = LocalContext.current
    return rememberOnResumeState { context.gpsDisabled() }
}

@Composable
actual fun rememberOpenBluetoothSettings(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (ex: ActivityNotFoundException) {
                Logger.w(ex) { "No Bluetooth settings activity available" }
            }
        }
    }
}

@Composable
actual fun rememberOpenWifiSettings(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        {
            try {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (ex: ActivityNotFoundException) {
                Logger.w(ex) { "No Wi-Fi settings activity available" }
            }
        }
    }
}

actual val bleScanRequiresLocationServices: Boolean =
    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S

@Composable
actual fun isBluetoothSupported(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.hasBluetoothLe() }
}

@Composable
actual fun isBluetoothDisabled(): Boolean {
    val context = LocalContext.current
    return rememberObservedFlag(
        read = {
            // adapter == null means the device has no Bluetooth at all — not "disabled", so don't nag.
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            adapter != null && !adapter.isEnabled
        },
        subscribe = { onChange ->
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(receiverContext: Context?, intent: Intent?) = onChange()
                }
            // ACTION_STATE_CHANGED is a protected system broadcast; NOT_EXPORTED keeps the receiver app-private.
            // Registered without a Handler, so onReceive is delivered on the main thread.
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            val unregister = { context.unregisterReceiver(receiver) }
            unregister
        },
    )
}

@Composable
actual fun isWifiUnavailable(): Boolean {
    val context = LocalContext.current
    return rememberObservedFlag(
        read = {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            // Scan every current network, not just `activeNetwork`: NSD/mDNS only needs *a* LAN, and
            // Android often keeps cellular as the default route (or leaves Wi-Fi unvalidated), which
            // previously stranded the banner "on" even after Wi-Fi returned.
            cm?.hasLocalNetwork() != true
        },
        subscribe = { onChange ->
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val handler = Handler(Looper.getMainLooper())
            // Three separate NetworkRequests are registered so changes to any individual transport
            // (Wi-Fi, Ethernet, or VPN) independently trigger a re-evaluation of local network
            // availability. Registering per-transport callbacks fires `onChange` on gain/loss/
            // capability-change of any Wi-Fi, Ethernet, or VPN network. VPN is tracked alongside the
            // physical LAN transports because a routed overlay (ZeroTier/Tailscale) is a valid
            // reachability path for a TCP node; cellular-only is not, so CELLULAR is excluded.
            val wifiRequest = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            val ethernetRequest =
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build()
            val vpnRequest = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN).build()
            val wifiCallback = localNetworkCallback(onChange)
            val ethernetCallback = localNetworkCallback(onChange)
            val vpnCallback = localNetworkCallback(onChange)
            cm.registerNetworkCallback(wifiRequest, wifiCallback, handler)
            cm.registerNetworkCallback(ethernetRequest, ethernetCallback, handler)
            cm.registerNetworkCallback(vpnRequest, vpnCallback, handler)
            val unregister = {
                cm.unregisterNetworkCallback(wifiCallback)
                cm.unregisterNetworkCallback(ethernetCallback)
                cm.unregisterNetworkCallback(vpnCallback)
            }
            unregister
        },
    )
}

/**
 * Returns `true` if any currently-tracked network carries a Wi-Fi, Ethernet, or VPN transport — the three transports
 * that can carry TCP traffic to a Meshtastic node and therefore back the network-scan discovery surfaced by
 * `ConnectionsScreen`. Cellular alone is **not** sufficient. Backs the `read` side of `isWifiUnavailable`; extracted so
 * the transport reduction can delegate to the platform-agnostic [anyNetworkScanTransportAvailable] helper (which is
 * unit-tested in `commonTest`).
 */
// ConnectivityManager.allNetworks is deprecated (API 31+) in favor of NetworkCallback-based discovery,
// but a synchronous snapshot of active networks is exactly what this transport probe needs. Suppress
// until a callback-based rewrite is warranted.
@Suppress("DEPRECATION")
private fun ConnectivityManager.hasLocalNetwork(): Boolean {
    val transports = allNetworks.mapNotNull { network ->
        getNetworkCapabilities(network)?.let { caps ->
            NetworkTransportInfo(
                hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                hasEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
                hasVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            )
        }
    }
    return anyNetworkScanTransportAvailable(transports)
}

/**
 * Bridges `ConnectivityManager` events to the `rememberObservedFlag` `onChange` trigger. Each callback registration
 * gets its own instance so `unregisterNetworkCallback` is symmetric.
 */
private fun localNetworkCallback(onChange: () -> Unit) = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) = onChange()

    override fun onLost(network: Network) = onChange()

    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = onChange()
}

@Composable
actual fun rememberOpenAppSettings(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        {
            val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            try {
                context.startActivity(intent)
            } catch (ex: ActivityNotFoundException) {
                Logger.w(ex) { "Failed to open app settings" }
            }
        }
    }
}

@Composable
actual fun rememberLocationPermissionState(): PermissionUiState = rememberRuntimePermissionState(
    permissions =
    arrayOf(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    ),
    // Coarse-only grants are an accepted degraded mode, so any granted permission counts.
    requireAll = false,
)

@Composable
actual fun rememberPreciseLocationPermissionState(): PermissionUiState = rememberRuntimePermissionState(
    // Android 12+ ignores a fine request that does not also ask for coarse. Fine leads so the rationale and the
    // requested flag follow the permission that decides the grant.
    permissions =
    arrayOf(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    ),
    requireAll = true,
)

@Composable
actual fun rememberBluetoothPermissionState(): PermissionUiState {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
        // Pre-Android 12 has no runtime Bluetooth permission — the platform gates BLE scanning on fine location
        // instead. Reporting "granted" here left a user who declined location with an empty device list and no way to
        // re-prompt, so surface the permission that actually blocks the scan. Fine specifically: API 29/30 return zero
        // scan results on a coarse-only grant.
        return rememberRuntimePermissionState(
            permissions = arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION),
            requireAll = true,
        )
    }
    return rememberRuntimePermissionState(
        permissions =
        arrayOf(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT),
        requireAll = true,
    )
}

@Composable
actual fun rememberNotificationPermissionState(): PermissionUiState {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
        // Pre-Android 13, no runtime notification permission required.
        return rememberGrantedPermissionState()
    }
    return rememberRuntimePermissionState(
        permissions = arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
        requireAll = true,
    )
}

@Composable
actual fun rememberLocalNetworkPermissionState(): PermissionUiState {
    if (android.os.Build.VERSION.SDK_INT < LOCAL_NETWORK_PERMISSION_API) {
        // Pre-Android 17, ACCESS_LOCAL_NETWORK is implicit via INTERNET; treat as granted.
        return rememberGrantedPermissionState()
    }
    return rememberRuntimePermissionState(
        permissions = arrayOf(android.Manifest.permission.ACCESS_LOCAL_NETWORK),
        requireAll = true,
    )
}

@Composable
actual fun rememberCameraPermissionState(): PermissionUiState =
    rememberRuntimePermissionState(permissions = arrayOf(android.Manifest.permission.CAMERA), requireAll = true)

/** A constant [PermissionUiState] for API levels where the permission is not gated at runtime. */
@Composable private fun rememberGrantedPermissionState(): PermissionUiState = remember { grantedPermissionUiState() }

/**
 * Shared engine behind every `rememberXxxPermissionState()`. Computes the [PermissionStatus] from the live grant state,
 * the persisted "has-been-requested" flag, and `shouldShowRequestPermissionRationale`, refreshing on `ON_RESUME`
 * (return from settings) and immediately after a request completes.
 *
 * @param requireAll when true, all [permissions] must be granted to count as [PermissionStatus.GRANTED]; when false,
 *   any single grant suffices (used by location so a coarse-only grant is accepted — R7).
 */
@Composable
private fun rememberRuntimePermissionState(permissions: Array<String>, requireAll: Boolean): PermissionUiState {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val tracker = remember(context) { PermissionRequestTracker(context) }
    val openAppSettings = rememberOpenAppSettings()
    // The permission whose rationale + requested flag represents the group.
    val primaryPermission = permissions.first()

    fun compute(): PermissionStatus {
        val granted =
            isPermissionGroupGranted(
                results =
                permissions.map {
                    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                },
                requireAll = requireAll,
            )
        val shouldShowRationale =
            if (activity != null) {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, primaryPermission)
            } else {
                // No Activity to query (e.g. a non-Activity-hosted composition). Assume a rationale is still warranted
                // rather than risk a false PERMANENTLY_DENIED that would strand the user with only a settings link.
                true
            }
        return computePermissionStatus(
            granted = granted,
            hasRequested = tracker.hasRequested(primaryPermission),
            shouldShowRationale = shouldShowRationale,
        )
    }

    val statusState = remember { mutableStateOf(compute()) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            // The OS has now adjudicated the request; only here is it true that we have asked the user. The result
            // callback runs on the main thread, so updating the state directly here is safe and recomposes the caller.
            tracker.markRequested(primaryPermission)
            statusState.value = compute()
        }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { statusState.value = compute() }

    val request = remember(launcher) { { launcher.launch(permissions) } }
    return PermissionUiState(status = statusState.value, request = request, openAppSettings = openAppSettings)
}

/**
 * Remembers a boolean derived from [read], kept live by an observer registered via [subscribe] for the duration of the
 * composition. [subscribe] receives an `onChange` callback to invoke whenever the underlying state may have changed and
 * must return a teardown function. The value is re-seeded via [read] at registration, so it is correct even before the
 * first event arrives. Used for adapter/connectivity state that changes outside the activity lifecycle (e.g. toggling
 * Bluetooth or Wi-Fi from the quick-settings shade).
 */
@Composable
private fun rememberObservedFlag(read: () -> Boolean, subscribe: (onChange: () -> Unit) -> () -> Unit): Boolean {
    val currentRead = rememberUpdatedState(read)
    val currentSubscribe = rememberUpdatedState(subscribe)
    val state = remember { mutableStateOf(read()) }
    DisposableEffect(Unit) {
        state.value = currentRead.value()
        val unsubscribe = currentSubscribe.value { state.value = currentRead.value() }
        onDispose { unsubscribe() }
    }
    return state.value
}

/**
 * Remembers a boolean state that is re-evaluated on each [Lifecycle.Event.ON_RESUME], ensuring the value stays fresh
 * when the user returns from a permission dialog or system settings screen.
 */
@Composable
private fun rememberOnResumeState(check: () -> Boolean): Boolean {
    val state = remember { mutableStateOf(check()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state.value = check() }
    return state.value
}

@Composable
actual fun rememberReadImageGrayValuesFromUri():
    suspend (uri: CommonUri, reqWidth: Int, reqHeight: Int) -> FloatArray? {
    val context = LocalContext.current
    return remember(context) {
        { uri, reqWidth, reqHeight ->
            withContext(ioDispatcher) {
                try {
                    val androidUri = uri.toAndroidUri()
                    var bitmap: android.graphics.Bitmap? = null
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, androidUri)
                        bitmap =
                            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                                decoder.isMutableRequired = true
                            }
                    } else {
                        context.contentResolver.openInputStream(androidUri)?.use { stream ->
                            val bytes = stream.readBytes()
                            bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }
                    val finalBitmap = bitmap
                    if (finalBitmap != null) {
                        val aspect = finalBitmap.width.toFloat() / finalBitmap.height.toFloat()
                        val targetWidth: Int
                        val targetHeight: Int
                        if (finalBitmap.width > finalBitmap.height) {
                            targetWidth = reqWidth
                            targetHeight = (reqWidth / aspect).toInt()
                        } else {
                            targetHeight = reqHeight
                            targetWidth = (reqHeight * aspect).toInt()
                        }

                        val scaled =
                            android.graphics.Bitmap.createScaledBitmap(
                                finalBitmap,
                                targetWidth.coerceAtLeast(1),
                                targetHeight.coerceAtLeast(1),
                                true,
                            )
                        val pixels = IntArray(targetWidth * targetHeight)
                        scaled.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)
                        if (scaled != finalBitmap) scaled.recycle()
                        finalBitmap.recycle()

                        // Create padded 500x500 (reqWidth x reqHeight) float array
                        val grayValues = FloatArray(reqWidth * reqHeight)
                        val startX = (reqWidth - targetWidth) / 2
                        val startY = (reqHeight - targetHeight) / 2

                        for (y in 0 until targetHeight) {
                            for (x in 0 until targetWidth) {
                                val color = pixels[y * targetWidth + x]
                                val r = android.graphics.Color.red(color)
                                val g = android.graphics.Color.green(color)
                                val b = android.graphics.Color.blue(color)
                                val luminance = (0.299f * r + 0.587f * g + 0.114f * b) / 255f

                                val outIdx = (startY + y) * reqWidth + (startX + x)
                                grayValues[outIdx] = luminance
                            }
                        }
                        grayValues
                    } else {
                        null
                    }
                } catch (e: Exception) {
                    Logger.e(e) { "Failed to read image from URI: $uri" }
                    null
                }
            }
        }
    }
}

@Composable
actual fun rememberReadBytesFromUri(): suspend (uri: CommonUri) -> ByteArray? {
    val context = LocalContext.current
    return remember(context) {
        { uri ->
            withContext(ioDispatcher) {
                try {
                    val androidUri = uri.toAndroidUri()
                    context.contentResolver.openInputStream(androidUri)?.use { stream -> stream.readBytes() }
                } catch (e: Exception) {
                    Logger.e(e) { "Failed to read bytes from URI: $uri" }
                    null
                }
            }
        }
    }
}

@Composable
actual fun rememberGetFileInfo(): suspend (uri: CommonUri) -> FileInfo? {
    val context = LocalContext.current
    return remember(context) {
        { uri ->
            withContext(ioDispatcher) {
                try {
                    val androidUri = uri.toAndroidUri()
                    var name = "file"
                    var size = -1L

                    context.contentResolver.query(androidUri, null, null, null, null)?.use { cursor ->
                        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIndex != -1) {
                                cursor.getString(nameIndex)?.let { name = it }
                            }
                            if (sizeIndex != -1) {
                                size = cursor.getLong(sizeIndex)
                            }
                        }
                    }

                    if (size <= 0L) {
                        context.contentResolver.openFileDescriptor(androidUri, "r")?.use { pfd -> size = pfd.statSize }
                    }

                    FileInfo(name = name, size = size)
                } catch (e: Exception) {
                    Logger.e(e) { "Failed to query file info for URI: $uri" }
                    null
                }
            }
        }
    }
}

@Composable
actual fun rememberSaveToDownloads(): suspend (fileName: String, data: ByteArray) -> String? {
    val context = LocalContext.current
    return remember(context) {
        { fileName, data ->
            withContext(ioDispatcher) {
                val path = saveFileToDownloads(fileName, data)
                if (path != null) {
                    try {
                        android.media.MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                    } catch (e: Exception) {
                        Logger.w(e) { "MediaScanner failed for $path" }
                    }
                }
                path
            }
        }
    }
}

actual fun saveFileToDownloads(fileName: String, data: ByteArray): String? {
    // 1. Try public Downloads/Meshtastic (legacy storage or if permission available)
    try {
        val downloadsDir =
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
        val meshtasticDir = java.io.File(downloadsDir, "Meshtastic")
        if (!meshtasticDir.exists()) {
            meshtasticDir.mkdirs()
        }
        val targetFile = java.io.File(meshtasticDir, fileName)
        targetFile.writeBytes(data)
        if (targetFile.exists() && targetFile.length() == data.size.toLong()) {
            return targetFile.absolutePath
        }
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        Logger.w(e) { "Could not save to public Downloads/Meshtastic, falling back to app files" }
    }

    // 2. Fallback: app's external files dir (fully writable on Android 10+ without permissions, accessible to
    // FileProvider)
    try {
        val context = org.meshtastic.core.common.ContextServices.app
        val baseDir =
            context?.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
                ?: context?.filesDir
                ?: android.os.Environment.getExternalStorageDirectory()
        val meshtasticDir = java.io.File(baseDir, "Meshtastic")
        if (!meshtasticDir.exists()) {
            meshtasticDir.mkdirs()
        }
        val targetFile = java.io.File(meshtasticDir, fileName)
        targetFile.writeBytes(data)
        if (targetFile.exists()) {
            return targetFile.absolutePath
        }
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        Logger.e(e) { "Failed to save file fallback: $fileName" }
    }

    return null
}

@Composable
actual fun rememberOpenFile(): (filePath: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { filePath ->
            try {
                val file = java.io.File(filePath)
                val uri =
                    androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                val extension = file.extension.lowercase()
                val mimeType = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
                val intent =
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                val chooser = Intent.createChooser(intent, file.name).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(chooser)
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                Logger.e(e) { "Failed to open file: $filePath" }
            }
        }
    }
}

private fun getLocalImageTargetFile(cacheDir: java.io.File, url: String): java.io.File {
    val dir = java.io.File(cacheDir, "shared_images").apply { mkdirs() }
    val hash = (url.hashCode().toLong() and 0xFFFFFFFFL).toString(16)
    val ext =
        when {
            url.contains(".png", ignoreCase = true) -> "png"
            url.contains(".webp", ignoreCase = true) -> "webp"
            url.contains(".gif", ignoreCase = true) -> "gif"
            url.contains(".bmp", ignoreCase = true) -> "bmp"
            else -> "jpg"
        }
    return java.io.File(dir, "img_$hash.$ext")
}

private fun isValidLocalImage(file: java.io.File): Boolean {
    if (!file.exists() || file.length() == 0L) return false
    if (file.extension.equals("gif", ignoreCase = true)) {
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(3)
                input.read(header) == 3 &&
                    header[0] == 'G'.code.toByte() &&
                    header[1] == 'I'.code.toByte() &&
                    header[2] == 'F'.code.toByte()
            }
        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
            false
        }
    }
    return true
}

@Composable
actual fun rememberGetLocalImageFile(): (url: String) -> String? {
    val context = LocalContext.current
    return remember(context) {
        { url ->
            val target = getLocalImageTargetFile(context.cacheDir, url)
            if (isValidLocalImage(target)) {
                target.absolutePath
            } else {
                if (target.exists()) target.delete()
                null
            }
        }
    }
}

@Composable
actual fun rememberSaveImageLocally(): (url: String, image: coil3.Image) -> String? {
    val context = LocalContext.current
    return remember(context) {
        { url, image ->
            try {
                val target = getLocalImageTargetFile(context.cacheDir, url)
                val isGif = target.extension.equals("gif", ignoreCase = true)
                if (isValidLocalImage(target)) {
                    target.absolutePath
                } else {
                    if (target.exists()) target.delete()
                    var copied = false
                    val snapshot = coil3.SingletonImageLoader.get(context).diskCache?.openSnapshot(url)
                    if (snapshot != null) {
                        try {
                            val okioPath = snapshot.data
                            val file = okioPath.toFile()
                            if (file.exists() && file.length() > 0L) {
                                file.copyTo(target, overwrite = true)
                                copied = true
                            }
                        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                            Logger.w(e) { "Failed to copy image from disk cache for $url" }
                        } finally {
                            snapshot.close()
                        }
                    }
                    if (!copied && !isGif) {
                        val bitmap =
                            (image as? coil3.BitmapImage)?.bitmap
                                ?: (image as? coil3.DrawableImage)?.let { drawableImage ->
                                    val d = drawableImage.drawable
                                    if (d is android.graphics.drawable.BitmapDrawable) {
                                        d.bitmap
                                    } else {
                                        val bm =
                                            android.graphics.Bitmap.createBitmap(
                                                d.intrinsicWidth.coerceAtLeast(1),
                                                d.intrinsicHeight.coerceAtLeast(1),
                                                android.graphics.Bitmap.Config.ARGB_8888,
                                            )
                                        val canvas = android.graphics.Canvas(bm)
                                        d.setBounds(0, 0, canvas.width, canvas.height)
                                        d.draw(canvas)
                                        bm
                                    }
                                }
                        if (bitmap != null) {
                            target.outputStream().use { out ->
                                if (target.extension.equals("png", ignoreCase = true)) {
                                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                                } else {
                                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                                }
                            }
                        }
                    }
                    if (isValidLocalImage(target)) target.absolutePath else null
                }
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                Logger.e(e) { "Failed to save local image for $url" }
                null
            }
        }
    }
}

@Composable
actual fun rememberShareFileOrUrl(): (filePath: String?, url: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { filePath: String?, url: String ->
            try {
                val intent = Intent(Intent.ACTION_SEND)
                if (filePath != null) {
                    val file = java.io.File(filePath)
                    if (file.exists()) {
                        val uri =
                            androidx.core.content.FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.provider",
                                file,
                            )
                        val mimeType =
                            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension)
                                ?: "image/*"
                        intent.type = mimeType
                        intent.putExtra(Intent.EXTRA_STREAM, uri)
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } else {
                        intent.type = "text/plain"
                        intent.putExtra(Intent.EXTRA_TEXT, url)
                    }
                } else {
                    intent.type = "text/plain"
                    intent.putExtra(Intent.EXTRA_TEXT, url)
                }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val chooser = Intent.createChooser(intent, null).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(chooser)
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                Logger.e(e) { "Failed to share: $url" }
            }
        }
    }
}

private const val SHARED_QR_DIR = "shared_qr"
private const val PNG_QUALITY = 100

/**
 * Writes [image] to the cache directory the app's FileProvider serves, and returns its content URI, or null on failure.
 */
private fun writeSharedQrPng(context: Context, image: ImageBitmap): Uri? = runCatching {
    val dir = File(context.cacheDir, SHARED_QR_DIR).apply { mkdirs() }
    // Earlier shares may hold a read grant on their file; remove them so a later share cannot be read through one.
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, "qr-${UUID.randomUUID()}.png")
    val bitmap = image.asAndroidBitmap()
    val written = file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
    if (!written) {
        file.delete()
        error("Bitmap.compress failed")
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
    .onFailure { Logger.w(it) { "Failed to prepare QR image for sharing" } }
    .getOrNull()
