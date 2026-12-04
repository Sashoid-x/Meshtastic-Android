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
@file:Suppress("MagicNumber", "LongMethod", "CyclomaticComplexMethod", "TooManyFunctions")

package org.meshtastic.feature.messaging

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.common.util.HomoglyphCharacterStringTransformer
import org.meshtastic.core.model.ContactKey
import org.meshtastic.core.model.MENTION_TOKEN_REGEX
import org.meshtastic.core.model.Message
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.NodeAddress
import org.meshtastic.core.model.PhotoHostingProvider
import org.meshtastic.core.model.QuickChatAction
import org.meshtastic.core.model.effectiveLongName
import org.meshtastic.core.model.util.getChannel
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.archived_channel_read_only
import org.meshtastic.core.resources.byte_unit_symbol
import org.meshtastic.core.resources.file_transfer
import org.meshtastic.core.resources.file_transfer_size_limit
import org.meshtastic.core.resources.message_estimated_time
import org.meshtastic.core.resources.send
import org.meshtastic.core.resources.transparent_mode_send_blocked
import org.meshtastic.core.resources.type_a_message
import org.meshtastic.core.resources.unknown_channel
import org.meshtastic.core.ui.component.InlineStyle
import org.meshtastic.core.ui.component.ShareContactDialog
import org.meshtastic.core.ui.component.smartScrollToIndex
import org.meshtastic.core.ui.icon.History
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.Send
import org.meshtastic.core.ui.icon.Warning
import org.meshtastic.core.ui.theme.AppTheme
import org.meshtastic.core.ui.util.LocalTvMode
import org.meshtastic.core.ui.util.createClipEntry
import org.meshtastic.core.ui.util.isFromSoftKeyboard
import org.meshtastic.core.ui.util.rememberGetFileInfo
import org.meshtastic.core.ui.util.rememberOpenFile
import org.meshtastic.core.ui.util.rememberOpenFileLauncher
import org.meshtastic.core.ui.util.rememberOpenMultipleDocumentsLauncher
import org.meshtastic.core.ui.util.rememberOpenMultipleFilesLauncher
import org.meshtastic.core.ui.util.rememberReadBytesFromUri
import org.meshtastic.feature.messaging.component.ActionModeTopBar
import org.meshtastic.feature.messaging.component.DeleteMessageDialog
import org.meshtastic.feature.messaging.component.FormattingToolbar
import org.meshtastic.feature.messaging.component.FullScreenImageViewer
import org.meshtastic.feature.messaging.component.MESSAGE_CHARACTER_LIMIT_BYTES
import org.meshtastic.feature.messaging.component.MessageMenuAction
import org.meshtastic.feature.messaging.component.MessageSearchBar
import org.meshtastic.feature.messaging.component.MessageTopBar
import org.meshtastic.feature.messaging.component.PinnedMessagesSheet
import org.meshtastic.feature.messaging.component.QuickChatRow
import org.meshtastic.feature.messaging.component.ReplySnippet
import org.meshtastic.feature.messaging.component.ScrollToBottomFab
import org.meshtastic.feature.messaging.component.TranslationModelDownloadDialog
import org.meshtastic.feature.messaging.filetransfer.FileTransferBanner
import org.meshtastic.feature.messaging.filetransfer.FileTransferProgressDialog
import org.meshtastic.feature.messaging.filetransfer.FileTransferWarningDialog
import org.meshtastic.feature.messaging.filetransfer.MftProtocol
import org.meshtastic.feature.messaging.filetransfer.TransferState
import org.meshtastic.feature.messaging.image.MonochromeImageEditorDialog
import org.meshtastic.sdk.ConnectionState
import kotlin.math.abs

internal const val RETIRED_CHANNEL_NOTICE_TAG = "retired_channel_notice"
internal const val TRANSPARENT_MODE_SEND_NOTICE_TAG = "transparent_mode_send_notice"

private const val ROUNDED_CORNER_PERCENT = 100
private const val MAX_LINES = 3

// Minimum draft length before the markdown formatting toolbar appears (matches the iOS client).
private const val FORMATTING_TOOLBAR_MIN_CHARS = 3

// Byte counter appears only once the draft is within this much of the limit.
private const val COUNTER_VISIBLE_WITHIN_BYTES = 20

// The field's 4dp outer padding plus half of (56dp field - 48dp button) centres the button on a one-line field.
private val SEND_BUTTON_TOP_PADDING = 8.dp

/**
 * The main screen for displaying and sending messages to a contact or channel.
 *
 * @param contactKey A unique key identifying the contact or channel.
 * @param message An optional message to pre-fill in the input field.
 * @param viewModel The [MessageViewModel] instance for handling business logic and state.
 * @param navigateToNodeDetails Callback to navigate to a node's detail screen.
 * @param navigateToQuickChatOptions Callback to navigate to the quick chat options screen.
 * @param navigateToFilterSettings Callback to navigate to the message filter settings screen.
 * @param onNavigateBack Callback to navigate back from this screen.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun MessageScreen(
    contactKey: String,
    message: String,
    viewModel: MessageViewModel,
    navigateToNodeDetails: (Int) -> Unit,
    navigateToQuickChatOptions: () -> Unit,
    navigateToFilterSettings: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onForwardMessage: (String) -> Unit = {},
    navigateToExtNotification: () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboard.current
    val focusManager = LocalFocusManager.current

    val nodes by viewModel.nodeList.collectAsStateWithLifecycle()
    val mentionCandidates by remember {
        derivedStateOf {
            nodes
                .associate { it.user.id to MentionCandidate(it.user.id, it.effectiveLongName, it.user.short_name) }
                .toPersistentMap()
        }
    }
    val ourNode by viewModel.ourNodeInfo.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val sendBlockedByTransparentMode by viewModel.sendBlockedByTransparentMode.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val quickChatActions by viewModel.quickChatActions.collectAsStateWithLifecycle(initialValue = emptyList())
    val pagedMessages = viewModel.getMessagesFromPaged(contactKey).collectAsLazyPagingItems()
    val contactSettings by viewModel.contactSettings.collectAsStateWithLifecycle(initialValue = emptyMap())
    val homoglyphEncodingEnabled by viewModel.homoglyphEncodingEnabled.collectAsStateWithLifecycle(initialValue = false)

    // UI State managed within this Composable
    var replyingToPacketId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showImageEditor by rememberSaveable { mutableStateOf(false) }
    var imageImportTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var selectedImageUri by remember { mutableStateOf<org.meshtastic.core.common.util.CommonUri?>(null) }
    val readImageGrayValues = org.meshtastic.core.ui.util.rememberReadImageGrayValuesFromUri()
    var rawImageGrayValues by remember { mutableStateOf<FloatArray?>(null) }

    LaunchedEffect(selectedImageUri, imageImportTrigger) {
        val uri = selectedImageUri
        if (uri != null) {
            rawImageGrayValues = readImageGrayValues(uri, 500, 500)
            // Stay in showImageEditor — the editor will auto-switch to PHOTO_CROP mode
        }
    }

    val openImageLauncher = rememberOpenFileLauncher { uri ->
        if (uri != null) {
            selectedImageUri = uri
            imageImportTrigger++
        } else if (rawImageGrayValues == null) {
            // User cancelled the picker without having imported anything
            showImageEditor = false
        }
    }

    val isDirectMessageConversation =
        remember(contactKey) { ContactKey(contactKey).addressString != NodeAddress.ID_BROADCAST }
    val isRetiredChannel = remember(contactKey) { ContactKey(contactKey).isRetired }
    var showFileTransferWarning by rememberSaveable { mutableStateOf(false) }
    var fileTransferSizeError by rememberSaveable { mutableStateOf<String?>(null) }
    val outgoingTransferState by viewModel.fileTransferOutgoingState.collectAsStateWithLifecycle()
    val incomingTransferState by viewModel.fileTransferIncomingState.collectAsStateWithLifecycle()
    val readFileBytes = rememberReadBytesFromUri()
    val getFileInfo = rememberGetFileInfo()

    val openFileLauncher = rememberOpenFileLauncher { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val info = getFileInfo(uri)
                val bytes = readFileBytes(uri)
                val fileName = info?.name ?: "file.bin"
                val fileSize = bytes?.size?.toLong() ?: info?.size ?: 0L
                if (fileSize > MftProtocol.MAX_FILE_SIZE || (bytes != null && bytes.size > MftProtocol.MAX_FILE_SIZE)) {
                    fileTransferSizeError = fileName
                } else if (bytes != null) {
                    val destAddress = ContactKey(contactKey).addressString
                    viewModel.startFileTransfer(destAddress = destAddress, fileName = fileName, fileBytes = bytes)
                }
            }
        }
    }

    val handleSelectedMediaUris: (List<org.meshtastic.core.common.util.CommonUri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            val validUris = uris.take(6) // Limit to 6
            coroutineScope.launch {
                val files = mutableListOf<Pair<ByteArray, String>>()
                for (uri in validUris) {
                    val bytes = readFileBytes(uri)
                    val info = getFileInfo(uri)
                    val fileName = info?.name ?: "photo.jpg"
                    if (bytes != null && bytes.isNotEmpty()) {
                        files.add(Pair(bytes, fileName))
                    }
                }
                if (files.isNotEmpty()) {
                    viewModel.uploadAndSendPhotos(images = files, contactKey = contactKey)
                }
            }
        }
    }

    val openPhotoHostingLauncher = rememberOpenMultipleFilesLauncher(handleSelectedMediaUris)
    val openJunkDataMediaLauncher = rememberOpenMultipleDocumentsLauncher(handleSelectedMediaUris)

    var sharedContact by rememberSaveable { mutableStateOf<Node?>(null) }
    val selectedMessageIds = rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val messageInputState = rememberTextFieldState(message)
    val showQuickChat by viewModel.showQuickChat.collectAsStateWithLifecycle()
    val showFullMessageTimestamps by viewModel.showFullMessageTimestamps.collectAsStateWithLifecycle()
    val textCompressionEnabled by viewModel.textCompressionEnabled.collectAsStateWithLifecycle()
    val pixelArtEnabled by viewModel.pixelArtEnabled.collectAsStateWithLifecycle()
    val fileTransferEnabled by viewModel.fileTransferEnabled.collectAsStateWithLifecycle()
    val photoHostingEnabled by viewModel.photoHostingEnabled.collectAsStateWithLifecycle()
    val photoHostingProvider by viewModel.photoHostingProvider.collectAsStateWithLifecycle()
    val linkPreviewEnabled by viewModel.linkPreviewEnabled.collectAsStateWithLifecycle()
    val showBellButton by viewModel.showBellButton.collectAsStateWithLifecycle()
    val insertPhotoLinkEnabled by viewModel.insertPhotoLinkEnabled.collectAsStateWithLifecycle()
    val pinnedMessagesEnabled by viewModel.pinnedMessagesEnabled.collectAsStateWithLifecycle()
    val pinnedMessages by viewModel.getPinnedMessages(contactKey).collectAsStateWithLifecycle(emptyList())
    var showPinnedSheet by rememberSaveable { mutableStateOf(false) }
    var fullScreenImage by remember { mutableStateOf<Pair<List<Triple<String, String?, String?>>, Int>?>(null) }
    val okToMqtt by viewModel.okToMqtt.collectAsStateWithLifecycle()
    val filteredCount by viewModel.filteredCount.collectAsStateWithLifecycle()
    val showFiltered by viewModel.showFiltered.collectAsStateWithLifecycle()
    val filteringDisabled = contactSettings[contactKey]?.filteringDisabled ?: false
    val messageFilterEnabled by viewModel.messageFilterEnabled.collectAsStateWithLifecycle()
    val isSearchActive by viewModel.isSearchActive.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searchResultIndex by viewModel.searchResultIndex.collectAsStateWithLifecycle()
    val currentSearchResult by viewModel.currentSearchResult.collectAsStateWithLifecycle()
    val translationAvailable by viewModel.translationAvailable.collectAsStateWithLifecycle()
    val translationDialogState by viewModel.translationDialogState.collectAsStateWithLifecycle()

    // Read the stored draft before wiring the composer up, so its initial empty value cannot erase one.
    LaunchedEffect(contactKey) { viewModel.loadDraft(contactKey) }

    val storedDraft by viewModel.draftMessage.collectAsStateWithLifecycle()

    // Seed the composer once the draft arrives, unless the screen was opened with a message to prefill.
    LaunchedEffect(storedDraft) {
        val draft = storedDraft
        if (!draft.isNullOrEmpty() && messageInputState.text.isEmpty()) {
            messageInputState.setTextAndPlaceCursorAtEnd(draft)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.photoLinkReady.collect { link ->
            val currentText = messageInputState.text.toString()
            val newText =
                if (currentText.isEmpty()) {
                    "$link "
                } else if (currentText.endsWith(" ")) {
                    "$currentText$link "
                } else {
                    "$currentText $link "
                }
            messageInputState.setTextAndPlaceCursorAtEnd(newText)
        }
    }

    // Sync text field changes back to ViewModel draft
    LaunchedEffect(messageInputState) {
        snapshotFlow { messageInputState.text.toString() }.collect { text -> viewModel.setDraftMessage(text) }
    }

    // Prevent the message TextField from stealing focus when the screen opens
    SideEffect(contactKey) { focusManager.clearFocus() }

    // Tell the notification path this conversation is on screen, so an arriving message for it is not announced twice.
    LifecycleResumeEffect(contactKey) {
        viewModel.onConversationVisible(contactKey)
        onPauseOrDispose { viewModel.onConversationHidden(contactKey) }
    }

    // Derived state, memoized for performance
    val channelInfo =
        remember(contactKey, channels) {
            val parsedKey = ContactKey(contactKey)
            val index = parsedKey.channelOrNull
            val id = parsedKey.addressString
            val name = index?.let { channels.getChannel(it)?.name } // channels can be null initially
            Triple(index, id, name)
        }
    val (channelIndex, nodeId, rawChannelName) = channelInfo
    val unknownChannelText = stringResource(Res.string.unknown_channel)
    val channelName = rawChannelName ?: unknownChannelText

    val title =
        remember(nodeId, channelName, viewModel, nodes) {
            when (nodeId) {
                NodeAddress.ID_BROADCAST -> channelName
                else -> viewModel.getLongName(nodeId)
            }
        }

    val isMismatchKey =
        remember(channelIndex, nodeId, viewModel) {
            channelIndex == NodeAddress.PKC_CHANNEL_INDEX && viewModel.getNode(nodeId).mismatchKey
        }

    val inSelectionMode by remember { derivedStateOf { selectedMessageIds.value.isNotEmpty() } }

    // No cache window here: this pane renders inside ThreePaneScaffold's LookaheadScope, where a
    // prefetched item can reach the main placement pass before the lookahead pass has measured it.
    val listState = rememberLazyListState()

    // Track unread messages using lightweight metadata queries
    val hasUnreadMessages by viewModel.hasUnreadMessages.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadCount.collectAsStateWithLifecycle()
    val firstUnreadMessageUuid by viewModel.firstUnreadMessageUuid.collectAsStateWithLifecycle()

    var hasPerformedInitialScroll by rememberSaveable(contactKey) { mutableStateOf(false) }

    // Find the index of the first unread message in the paged list
    val firstUnreadIndex by
        remember(pagedMessages.itemCount, firstUnreadMessageUuid) {
            derivedStateOf {
                firstUnreadMessageUuid?.let { uuid ->
                    pagedMessages.itemSnapshotList.indexOfFirst { it?.uuid == uuid }.takeIf { it != -1 }
                }
            }
        }

    // Scroll to first unread message on initial load
    LaunchedEffect(
        hasPerformedInitialScroll,
        firstUnreadIndex,
        pagedMessages.itemCount,
        hasUnreadMessages,
        firstUnreadMessageUuid,
    ) {
        if (hasPerformedInitialScroll || pagedMessages.itemCount == 0) return@LaunchedEffect
        if (hasUnreadMessages == null) return@LaunchedEffect // Wait for DB state to initialize

        if (hasUnreadMessages == true) {
            if (firstUnreadMessageUuid == null) return@LaunchedEffect // Wait for UUID query

            val index = firstUnreadIndex
            if (index != null) {
                val targetIndex = (index - (UnreadUiDefaults.VISIBLE_CONTEXT_COUNT - 1)).coerceAtLeast(0)
                listState.smartScrollToIndex(coroutineScope = coroutineScope, targetIndex = targetIndex)
                hasPerformedInitialScroll = true
            } else {
                // The first unread message is deeper than the currently loaded pages.
                // Scroll to the end of the loaded items to trigger the next page load.
                // This will re-trigger this LaunchedEffect until we find the message.
                listState.scrollToItem(pagedMessages.itemCount - 1)
            }
        } else {
            // If no unread messages, just scroll to bottom (most recent)
            listState.scrollToItem(0)
            hasPerformedInitialScroll = true
        }
    }

    // Scroll to the current search result when navigating prev/next
    LaunchedEffect(currentSearchResult) {
        val targetUuid = currentSearchResult?.uuid ?: return@LaunchedEffect
        scrollToMessage(targetUuid, pagedMessages, listState)
    }

    // Who sent the newest unread message, for the jump-to-latest pill. Own messages are never unread, so this is
    // simply the newest loaded message that did not come from this device.
    val newestUnreadSender by
        remember(pagedMessages.itemCount, unreadCount) {
            derivedStateOf {
                if (unreadCount == 0) {
                    null
                } else {
                    pagedMessages.itemSnapshotList
                        .firstOrNull { it != null && !it.fromLocal && !it.read }
                        ?.node
                        // Blank, not just empty: a name of only spaces would render an empty pill.
                        ?.let { node ->
                            node.effectiveLongName.takeIf { it.isNotBlank() }
                                ?: node.user.short_name.takeIf { it.isNotBlank() }
                        }
                }
            }
        }

    val onEvent: (MessageScreenEvent) -> Unit =
        remember(viewModel, contactKey, messageInputState, ourNode) {
            fun handle(event: MessageScreenEvent) {
                when (event) {
                    is MessageScreenEvent.SendMessage -> {
                        viewModel.sendMessage(
                            event.text,
                            contactKey,
                            event.replyingToPacketId,
                            compress = event.compress,
                        )
                        if (event.replyingToPacketId != null) replyingToPacketId = null
                        messageInputState.clearText()
                        viewModel.clearDraftMessage()
                    }

                    is MessageScreenEvent.SendReaction ->
                        viewModel.sendReaction(event.emoji, event.messageId, contactKey)

                    is MessageScreenEvent.DeleteMessages -> {
                        viewModel.deleteMessages(event.ids)
                        selectedMessageIds.value = emptySet()
                        showDeleteDialog = false
                    }

                    is MessageScreenEvent.ClearUnreadCount ->
                        viewModel.clearUnreadCount(contactKey, event.messageUuid, event.lastReadTimestamp)

                    is MessageScreenEvent.NodeDetails -> navigateToNodeDetails(event.node.num)

                    is MessageScreenEvent.SetTitle -> viewModel.setTitle(event.title)

                    is MessageScreenEvent.NavigateToNodeDetails -> navigateToNodeDetails(event.nodeNum)

                    MessageScreenEvent.NavigateBack -> onNavigateBack()

                    is MessageScreenEvent.CopyToClipboard -> {
                        coroutineScope.launch { clipboardManager.setClipEntry(createClipEntry(event.text, event.text)) }
                        selectedMessageIds.value = emptySet()
                    }

                    is MessageScreenEvent.TranslateMessage -> viewModel.translateMessage(event.message)

                    is MessageScreenEvent.ToggleShowTranslated -> viewModel.toggleShowTranslated(event.message)
                }
            }

            ::handle
        }

    if (showDeleteDialog) {
        DeleteMessageDialog(
            count = selectedMessageIds.value.size,
            onConfirm = { onEvent(MessageScreenEvent.DeleteMessages(selectedMessageIds.value.toList())) },
            onDismiss = { showDeleteDialog = false },
        )
    }

    TranslationModelDownloadDialog(
        state = translationDialogState,
        onConfirm = viewModel::confirmTranslationModelDownload,
        onDismiss = viewModel::dismissTranslationDialog,
    )

    sharedContact?.let { contact -> ShareContactDialog(contact = contact, onDismiss = { sharedContact = null }) }

    val originalMessage by
        remember(replyingToPacketId, pagedMessages.itemCount) {
            derivedStateOf {
                replyingToPacketId?.let { id -> pagedMessages.itemSnapshotList.firstOrNull { it?.packetId == id } }
            }
        }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            if (inSelectionMode) {
                ActionModeTopBar(
                    selectedCount = selectedMessageIds.value.size,
                    onAction = { action ->
                        when (action) {
                            MessageMenuAction.ClipboardCopy -> {
                                val copiedText =
                                    (0 until pagedMessages.itemCount)
                                        .mapNotNull { pagedMessages[it] }
                                        .filter { it.uuid in selectedMessageIds.value }
                                        .joinToString("\n") {
                                            // Copy what the bubble displays (matches the sheet's Copy action)
                                            it.displayedText(searching = isSearchActive && searchQuery.isNotEmpty())
                                        }
                                onEvent(MessageScreenEvent.CopyToClipboard(copiedText))
                            }

                            MessageMenuAction.Delete -> showDeleteDialog = true

                            MessageMenuAction.Dismiss -> selectedMessageIds.value = emptySet()

                            MessageMenuAction.SelectAll -> {
                                // Note: Select All is disabled with pagination since we don't have
                                // access to the full message list. This would need to be reworked
                                // to select all currently loaded items instead.
                                selectedMessageIds.value =
                                    if (selectedMessageIds.value.size == pagedMessages.itemCount) {
                                        emptySet()
                                    } else {
                                        (0 until pagedMessages.itemCount).mapNotNull { pagedMessages[it]?.uuid }.toSet()
                                    }
                            }
                        }
                    },
                )
            } else if (isSearchActive) {
                MessageSearchBar(
                    query = searchQuery,
                    onQueryChange = viewModel::setSearchQuery,
                    onClose = viewModel::closeSearch,
                    resultCount = searchResults.size,
                    currentIndex = searchResultIndex,
                    onNavigateUp = viewModel::navigateToOlderResult,
                    onNavigateDown = viewModel::navigateToNewerResult,
                )
            } else {
                MessageTopBar(
                    title = title,
                    channelIndex = channelIndex,
                    mismatchKey = isMismatchKey,
                    onNavigateBack = { onEvent(MessageScreenEvent.NavigateBack) },
                    channels = channels,
                    channelIndexParam = channelIndex,
                    showQuickChat = showQuickChat,
                    onToggleQuickChat = viewModel::toggleShowQuickChat,
                    onNavigateToQuickChatOptions = navigateToQuickChatOptions,
                    showFilterToggle = messageFilterEnabled,
                    filteringDisabled = filteringDisabled,
                    onToggleFilteringDisabled = {
                        viewModel.setContactFilteringDisabled(contactKey, !filteringDisabled)
                    },
                    filteredCount = filteredCount,
                    showFiltered = showFiltered,
                    onToggleShowFiltered = viewModel::toggleShowFiltered,
                    onNavigateToFilterSettings = navigateToFilterSettings,
                    onSearchClick = viewModel::toggleSearch,
                    isDirectMessage = isDirectMessageConversation,
                    fileTransferEnabled = fileTransferEnabled,
                    pixelArtEnabled = pixelArtEnabled,
                    photoHostingEnabled = photoHostingEnabled,
                    pinnedMessagesCount = if (pinnedMessagesEnabled) pinnedMessages.size else 0,
                    onPinnedMessagesClick =
                    if (pinnedMessagesEnabled) {
                        { showPinnedSheet = true }
                    } else {
                        null
                    },
                    onFileTransferClick = { showFileTransferWarning = true },
                    onPixelArtClick = {
                        rawImageGrayValues = null
                        selectedImageUri = null
                        showImageEditor = true
                    },
                    onPhotoHostingClick = {
                        if (photoHostingProvider == PhotoHostingProvider.JUNKDATA) {
                            openJunkDataMediaLauncher(listOf("image/*", "video/*", "audio/*"))
                        } else {
                            openPhotoHostingLauncher("image/*")
                        }
                    },
                )
            }
        },
        bottomBar = {
            ComposerOrNotice(
                isRetiredChannel = isRetiredChannel,
                sendBlockedByTransparentMode = sendBlockedByTransparentMode,
            ) {
                Column {
                    AnimatedVisibility(visible = showQuickChat) {
                        QuickChatRow(
                            enabled = connectionState is ConnectionState.Connected,
                            actions = quickChatActions,
                            showBellButton = showBellButton,
                            onClick = { action ->
                                handleQuickChatAction(
                                    action = action,
                                    messageInputState = messageInputState,
                                    onSendMessage = { text -> onEvent(MessageScreenEvent.SendMessage(text)) },
                                )
                            },
                        )
                    }
                    ReplySnippet(
                        originalMessage = originalMessage,
                        onClearReply = { replyingToPacketId = null },
                        ourNode = ourNode,
                    )
                    MessageInput(
                        isEnabled = connectionState is ConnectionState.Connected,
                        isHomoglyphEncodingEnabled = homoglyphEncodingEnabled,
                        onToggleHomoglyph = viewModel::toggleHomoglyphEncoding,
                        textFieldState = messageInputState,
                        mentionCandidates = mentionCandidates,
                        textCompressionEnabled = textCompressionEnabled,
                        isOkToMqtt = okToMqtt,
                        onToggleOkToMqtt = viewModel::toggleOkToMqtt,
                        onSendMessage = { compress ->
                            val messageText = messageInputState.text.toString().trim { it.isWhitespace() }
                            if (messageText.isNotEmpty()) {
                                onEvent(
                                    MessageScreenEvent.SendMessage(
                                        messageText,
                                        replyingToPacketId,
                                        compress = compress,
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        },
    ) { paddingValues ->
        if (showImageEditor) {
            MonochromeImageEditorDialog(
                onDismiss = {
                    showImageEditor = false
                    selectedImageUri = null
                    rawImageGrayValues = null
                },
                onSendImage = { encodedBytes ->
                    viewModel.sendImageMessage(encodedBytes, contactKey = contactKey, replyId = replyingToPacketId)
                    replyingToPacketId = null
                    showImageEditor = false
                    selectedImageUri = null
                    rawImageGrayValues = null
                },
                onImportPhoto = { openImageLauncher("image/*") },
                importedGrayValues = rawImageGrayValues,
                importedWidth = 500,
                importedHeight = 500,
            )
        }
        if (showFileTransferWarning) {
            FileTransferWarningDialog(
                estimatedTime = stringResource(Res.string.message_estimated_time),
                onSelectFile = {
                    showFileTransferWarning = false
                    openFileLauncher("*/*")
                },
                onDismiss = { showFileTransferWarning = false },
            )
        }

        fileTransferSizeError?.let { _ ->
            AlertDialog(
                onDismissRequest = { fileTransferSizeError = null },
                title = { Text(stringResource(Res.string.file_transfer)) },
                text = { Text(stringResource(Res.string.file_transfer_size_limit)) },
                confirmButton = { TextButton(onClick = { fileTransferSizeError = null }) { Text("OK") } },
            )
        }

        val showOutgoingDialog =
            when (val state = outgoingTransferState) {
                is TransferState.Sending -> !state.isMinimized

                is TransferState.Completed,
                is TransferState.Failed,
                -> true

                else -> false
            }
        val showIncomingDialog =
            when (val state = incomingTransferState) {
                is TransferState.Receiving -> !state.isMinimized

                is TransferState.Completed,
                is TransferState.Failed,
                -> true

                else -> false
            }
        if (showOutgoingDialog) {
            FileTransferProgressDialog(
                state = outgoingTransferState,
                onMinimize = viewModel::toggleOutgoingFileTransferMinimized,
                onCancel = viewModel::cancelOutgoingFileTransfer,
                onDismiss = viewModel::dismissFileTransferResult,
                onRetry = viewModel::retryOutgoingFileTransfer,
            )
        } else if (showIncomingDialog) {
            val openFile = rememberOpenFile()
            FileTransferProgressDialog(
                state = incomingTransferState,
                onMinimize = viewModel::toggleIncomingFileTransferMinimized,
                onCancel = viewModel::cancelIncomingFileTransfer,
                onDismiss = viewModel::dismissFileTransferResult,
                onOpenFile = openFile,
            )
        }

        if (showPinnedSheet) {
            PinnedMessagesSheet(
                pinnedMessages = pinnedMessages,
                onDismiss = { showPinnedSheet = false },
                onUnpinMessage = { message -> viewModel.togglePinMessage(message.uuid, true) },
                onJumpToMessage = { message ->
                    showPinnedSheet = false
                    coroutineScope.launch {
                        scrollToMessage(message.uuid, pagedMessages, listState)
                    }
                },
            )
        }

        fullScreenImage?.let { (images, initialIndex) ->
            FullScreenImageViewer(images = images, initialIndex = initialIndex, onDismiss = { fullScreenImage = null })
        }

        // On a TV this catch-all focus target would swallow the D-pad before it reaches a message.
        val listFocus = if (LocalTvMode.current) Modifier else Modifier.focusable()
        Box(Modifier.fillMaxSize().padding(paddingValues).then(listFocus)) {
            Column(Modifier.fillMaxSize()) {
                val activeMinimizedState =
                    when {
                        outgoingTransferState is TransferState.Sending &&
                            (outgoingTransferState as TransferState.Sending).isMinimized -> outgoingTransferState

                        incomingTransferState is TransferState.Receiving &&
                            (incomingTransferState as TransferState.Receiving).isMinimized -> incomingTransferState

                        else -> TransferState.Idle
                    }
                FileTransferBanner(
                    state = activeMinimizedState,
                    onExpand = {
                        if (outgoingTransferState is TransferState.Sending) {
                            viewModel.toggleOutgoingFileTransferMinimized()
                        } else if (incomingTransferState is TransferState.Receiving) {
                            viewModel.toggleIncomingFileTransferMinimized()
                        }
                    },
                    onCancel = {
                        if (outgoingTransferState is TransferState.Sending) {
                            viewModel.cancelOutgoingFileTransfer()
                        } else if (incomingTransferState is TransferState.Receiving) {
                            viewModel.cancelIncomingFileTransfer()
                        }
                    },
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    MessageListPaged(
                        modifier = Modifier.fillMaxSize(),
                        listState = listState,
                        state =
                        MessageListPagedState(
                            nodes = nodes,
                            ourNode = ourNode,
                            messages = pagedMessages,
                            selectedIds = selectedMessageIds,
                            contactKey = contactKey,
                            firstUnreadMessageUuid = firstUnreadMessageUuid,
                            hasUnreadMessages = hasUnreadMessages == true,
                            filteredCount = filteredCount,
                            showFiltered = showFiltered,
                            filteringDisabled = filteringDisabled,
                            searchQuery = if (isSearchActive) searchQuery else "",
                            translationAvailable = translationAvailable,
                            showFullMessageTimestamps = showFullMessageTimestamps,
                            canReact = !isRetiredChannel && !sendBlockedByTransparentMode,
                            canSend = !isRetiredChannel && !sendBlockedByTransparentMode,
                            textCompressionEnabled = textCompressionEnabled,
                            pixelArtEnabled = pixelArtEnabled,
                            photoHostingEnabled = photoHostingEnabled,
                            linkPreviewEnabled = linkPreviewEnabled,
                            pinnedMessagesEnabled = pinnedMessagesEnabled,
                        ),
                        handlers =
                        MessageListHandlers(
                            onUnreadChanged = { messageUuid, timestamp ->
                                onEvent(MessageScreenEvent.ClearUnreadCount(messageUuid, timestamp))
                            },
                            // A retired conversation is read-only; the send path refuses these anyway, so do not
                            // offer
                            // them.
                            onSendReaction =
                            if (isRetiredChannel) {
                                { _, _ -> }
                            } else {
                                { emoji, id -> onEvent(MessageScreenEvent.SendReaction(emoji, id)) }
                            },
                            onClickChip = { onEvent(MessageScreenEvent.NodeDetails(it)) },
                            onDeleteMessages = { viewModel.deleteMessages(it) },
                            onSendMessage = { text, key -> viewModel.sendMessage(text, key) },
                            onResendImage = { uuid, bytes, key -> viewModel.resendImageMessage(uuid, bytes, key) },
                            onResendMessage = { message ->
                                viewModel.resendMessage(message.uuid, contactKey)
                            },
                            onReply = { message -> if (!isRetiredChannel) replyingToPacketId = message?.packetId },
                            onTranslate = { onEvent(MessageScreenEvent.TranslateMessage(it)) },
                            onToggleTranslation = { onEvent(MessageScreenEvent.ToggleShowTranslated(it)) },
                            onOpenImageViewer = { images, initialIndex ->
                                fullScreenImage = Pair(images, initialIndex)
                            },
                            onTogglePin = { message ->
                                viewModel.togglePinMessage(message.uuid, message.pinnedMessage)
                            },
                            onForwardMessage = onForwardMessage,
                            navigateToExtNotification = navigateToExtNotification,
                            linkPreviewService = viewModel.linkPreviewService,
                            onShowSnackbar = { viewModel.showSnackbar(it) },
                        ),
                        quickEmojis = viewModel.frequentEmojis,
                    )
                    // Show FAB if we can scroll towards the newest messages (index 0).
                    if (listState.canScrollBackward) {
                        ScrollToBottomFab(
                            coroutineScope = coroutineScope,
                            listState = listState,
                            unreadCount = unreadCount,
                            newestUnreadSender = newestUnreadSender,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Handles a quick chat action, either appending its message to the input field or sending it directly.
 *
 * @param action The [QuickChatAction] to handle.
 * @param messageInputState The [TextFieldState] of the message input field.
 * @param onSendMessage Lambda to call when a message needs to be sent.
 */
private fun handleQuickChatAction(
    action: QuickChatAction,
    messageInputState: TextFieldState,
    onSendMessage: (String) -> Unit,
) {
    org.meshtastic.feature.messaging.component.handleQuickChatAction(
        action = action,
        currentText = messageInputState.text.toString(),
        onUpdateText = { newText -> messageInputState.setTextAndPlaceCursorAtEnd(newText) },
        onSendMessage = onSendMessage,
    )
}

private const val MENTION_SUGGESTION_LIMIT = 5

/** An in-progress `@name` the user is typing (before selection completes it into a `@!<hex>` token). */
internal data class MentionQuery(val start: Int, val end: Int, val query: String)

/**
 * Detects an active @mention query: an `@` at the caret that starts a word and is followed only by non-whitespace.
 * Returns null when there is nothing to autocomplete (already-completed tokens include a trailing space, so they fail
 * the no-whitespace check).
 */
@Suppress("ReturnCount") // Guard clauses read more clearly than a single nested expression here.
internal fun currentMentionQuery(text: String, selection: TextRange): MentionQuery? {
    if (!selection.collapsed) return null
    val cursor = selection.start
    if (cursor == 0) return null
    val at = text.lastIndexOf('@', cursor - 1)
    if (at < 0) return null
    if (at > 0 && !text[at - 1].isWhitespace()) return null
    val query = text.substring(at + 1, cursor)
    if (query.any { it.isWhitespace() }) return null
    return MentionQuery(at, cursor, query)
}

/**
 * Lightweight mention target — contains only fields that affect composer presentation. A telemetry-only [Node] change
 * leaves a [MentionCandidate] unchanged so the composable's recomposition scope stays narrow. Normalized fields are
 * cached once so matching does not allocate three lowercase strings per candidate on every keystroke.
 */
internal data class MentionCandidate(val id: String, val longName: String, val shortName: String) {
    private val normalizedId = id.lowercase()
    private val normalizedLongName = longName.lowercase()
    private val normalizedShortName = shortName.lowercase()

    fun matchesNormalizedQuery(query: String): Boolean =
        normalizedLongName.contains(query) || normalizedShortName.contains(query) || normalizedId.contains(query)
}

internal fun matchingMentionCandidates(
    candidates: Collection<MentionCandidate>,
    query: String,
    limit: Int = MENTION_SUGGESTION_LIMIT,
): List<MentionCandidate> = when {
    limit <= 0 -> emptyList()

    query.isEmpty() -> candidates.take(limit)

    else -> {
        val normalizedQuery = query.lowercase()
        candidates.asSequence().filter { it.matchesNormalizedQuery(normalizedQuery) }.take(limit).toList()
    }
}

/** Regex-backed inline-markdown style ranges for the live TextField path — avoids the IntelliJ GFM parser. */
private val LIVE_BOLD = Regex("\\*\\*([^*]+)\\*\\*")
private val LIVE_ITALIC = Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)") // single *, not part of **
private val LIVE_STRIKE = Regex("~~([^~]+)~~")
private val LIVE_CODE = Regex("`([^`]+)`")

internal data class LiveStyleSpan(val range: IntRange, val style: InlineStyle)

// Common Kotlin has no MatchGroup.range; every LIVE_* match is its group wrapped in fixed-width delimiters.
private fun MatchResult.innerRange(delimiterWidth: Int) = (range.first + delimiterWidth)..(range.last - delimiterWidth)

/**
 * Detects live-markdown spans in [source] using simple regex patterns instead of a full GFM AST parser.
 *
 * The live composer intentionally previews only asterisk emphasis, strikethrough, and inline code. Underscore emphasis
 * remains raw while editing, but the sent message still uses the full Markdown renderer.
 */
internal fun liveInlineMarkdownStyleRanges(source: String): List<LiveStyleSpan> {
    if (!source.any { it in LIVE_STYLE_DELIMITER_SET }) return emptyList()
    val codeMatches = LIVE_CODE.findAll(source).toList()
    // Returns true when either delimiter boundary of this match falls inside a code span. Markdown entirely inside
    // code, or malformed markdown crossing a code boundary, must not add styling. A code span nested inside outer
    // emphasis is still allowed, so outer bold text can retain both its bold span and an inner code span.
    val isBlockedByCodeSpan: (MatchResult) -> Boolean = { match ->
        codeMatches.any { codeMatch -> match.range.first in codeMatch.range || match.range.last in codeMatch.range }
    }
    return buildList {
        LIVE_BOLD.findAll(source).filterNot(isBlockedByCodeSpan).forEach {
            add(LiveStyleSpan(it.innerRange(2), InlineStyle.Bold))
        }
        LIVE_ITALIC.findAll(source).filterNot(isBlockedByCodeSpan).forEach {
            add(LiveStyleSpan(it.innerRange(1), InlineStyle.Italic))
        }
        LIVE_STRIKE.findAll(source).filterNot(isBlockedByCodeSpan).forEach {
            add(LiveStyleSpan(it.innerRange(2), InlineStyle.Strikethrough))
        }
        codeMatches.forEach { add(LiveStyleSpan(it.innerRange(1), InlineStyle.Code)) }
    }
        .sortedWith(compareBy<LiveStyleSpan>({ it.range.first }, { it.range.last }, { it.style.ordinal }))
}

private val LIVE_STYLE_DELIMITER_SET = setOf('*', '~', '`')

internal data class MentionReplacement(val range: IntRange, val text: String)

internal data class MentionOutputPlan(val replacements: List<MentionReplacement>, val styleSpans: List<LiveStyleSpan>)

/**
 * Builds presentation edits from the immutable source buffer. Markdown is parsed before friendly-name replacement so
 * display names containing `*`, `~`, or backticks cannot introduce formatting that was not present in the stored text.
 */
internal fun mentionOutputPlan(source: String, candidatesById: Map<String, MentionCandidate>): MentionOutputPlan {
    val replacements =
        MENTION_TOKEN_REGEX.findAll(source)
            .mapNotNull { match ->
                val candidate = candidatesById[match.groupValues[1]] ?: return@mapNotNull null
                MentionReplacement(match.range, "@" + candidate.longName.ifEmpty { candidate.shortName })
            }
            .toList()
    val styleSpans = remapStyleSpans(liveInlineMarkdownStyleRanges(source), replacements)
    return MentionOutputPlan(replacements, styleSpans)
}

/** Remaps source-buffer style ranges through non-overlapping mention replacements. */
internal fun remapStyleSpans(spans: List<LiveStyleSpan>, replacements: List<MentionReplacement>): List<LiveStyleSpan> {
    if (spans.isEmpty() || replacements.isEmpty()) return spans
    val sortedReplacements = replacements.sortedBy { it.range.first }
    return spans.mapNotNull { span ->
        val start = remapBoundary(span.range.first, sortedReplacements, preferReplacementEnd = false)
        val endExclusive = remapBoundary(span.range.last + 1, sortedReplacements, preferReplacementEnd = true)
        if (start >= endExclusive) null else span.copy(range = start until endExclusive)
    }
}

private fun remapBoundary(
    sourceOffset: Int,
    replacements: List<MentionReplacement>,
    preferReplacementEnd: Boolean,
): Int {
    var delta = 0
    var mappedOffset: Int? = null
    val iterator = replacements.iterator()
    while (iterator.hasNext() && mappedOffset == null) {
        val replacement = iterator.next()
        val sourceStart = replacement.range.first
        val sourceEndExclusive = replacement.range.last + 1
        mappedOffset =
            when {
                sourceOffset <= sourceStart -> sourceOffset + delta

                sourceOffset < sourceEndExclusive ->
                    sourceStart + delta + if (preferReplacementEnd) replacement.text.length else 0

                else -> {
                    delta += replacement.text.length - (sourceEndExclusive - sourceStart)
                    null
                }
            }
    }
    return mappedOffset ?: sourceOffset + delta
}

/**
 * Displays `@!<hex>` tokens as `@FriendlyName` and applies live inline-markdown styling (bold/italic/strikethrough/
 * code) while typing. Both are presentation-only via [OutputTransformation]: the stored buffer keeps the hex wire form
 * and the raw markdown delimiters, so the bytes sent are unchanged.
 *
 * [candidatesById] is read on every transform, so the caller can hand the field one long-lived instance and still feed
 * it the latest node names. A fresh instance while the field is focused restarts the IME session, which on Android
 * hides and re-shows the keyboard.
 */
private fun mentionOutputTransformation(candidatesById: () -> Map<String, MentionCandidate>) = OutputTransformation {
    val source = toString()
    // Fast path: plain text with no mention tokens or markdown delimiters — skip all scanning.
    val hasMention = source.indexOf('@') >= 0
    val needsStyle = hasMention || source.any { it in LIVE_STYLE_DELIMITER_SET }
    if (!needsStyle) return@OutputTransformation

    val plan = mentionOutputPlan(source, candidatesById())
    for (replacement in plan.replacements.asReversed()) {
        replace(replacement.range.first, replacement.range.last + 1, replacement.text)
    }
    for (span in plan.styleSpans) {
        val spanStyle =
            when (span.style) {
                InlineStyle.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
                InlineStyle.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
                InlineStyle.Strikethrough -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                InlineStyle.Code -> SpanStyle(fontFamily = FontFamily.Monospace)
                InlineStyle.Link -> continue
            }
        addStyle(spanStyle, span.range.first, span.range.last + 1)
    }
}

/**
 * Replaces the composer for a conversation whose channel has left the radio's channel set.
 *
 * The history is kept and still searchable, but there is no slot left to send on, so the affordance is removed rather
 * than disabled — a greyed-out composer reads as "not connected yet", which this is not.
 */
@Composable
internal fun RetiredChannelNotice(modifier: Modifier = Modifier) {
    ComposerNotice(
        icon = MeshtasticIcons.History,
        text = stringResource(Res.string.archived_channel_read_only),
        modifier = modifier.testTag(RETIRED_CHANNEL_NOTICE_TAG),
    )
}

/**
 * The composer, or the notice that replaces it outright where nothing can be sent. A retired channel wins over
 * transparent mode: it stays read-only once the mode is off.
 */
@Composable
internal fun ComposerOrNotice(
    isRetiredChannel: Boolean,
    sendBlockedByTransparentMode: Boolean,
    composer: @Composable () -> Unit,
) {
    when {
        isRetiredChannel -> RetiredChannelNotice()
        sendBlockedByTransparentMode -> TransparentModeSendNotice()
        else -> composer()
    }
}

/**
 * Replaces the composer while the connected node is in transparent mode: the node drops whatever the app sends, so the
 * affordance is removed and the reason takes its place.
 */
@Composable
internal fun TransparentModeSendNotice(modifier: Modifier = Modifier) {
    ComposerNotice(
        icon = MeshtasticIcons.Warning,
        text = stringResource(Res.string.transparent_mode_send_blocked),
        modifier = modifier.testTag(TRANSPARENT_MODE_SEND_NOTICE_TAG),
    )
}

@Composable
private fun ComposerNotice(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The text input field for composing messages.
 *
 * @param isEnabled Whether the input field should be enabled.
 * @param textFieldState The [TextFieldState] managing the input's text.
 * @param mentionCandidates Identity-stable node-id → mention entry. Only changes when a node's id or display name
 *   changes — telemetry-only updates leave this map structurally identical, preventing recomposition churn. A change is
 *   fed to the field's [OutputTransformation] through a state holder, never by replacing the transformation.
 * @param modifier The modifier for this composable.
 * @param maxByteSize The maximum allowed size of the message in bytes.
 * @param onSendMessage Callback invoked when the send button is pressed or send IME action is triggered.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod") // Due to multiple parts of the OutlinedTextField
@Composable
internal fun MessageInput(
    isEnabled: Boolean,
    isHomoglyphEncodingEnabled: Boolean,
    textFieldState: TextFieldState,
    mentionCandidates: ImmutableMap<String, MentionCandidate>,
    modifier: Modifier = Modifier,
    maxByteSize: Int = MESSAGE_CHARACTER_LIMIT_BYTES,
    textCompressionEnabled: Boolean = false,
    isOkToMqtt: Boolean = false,
    onToggleOkToMqtt: () -> Unit = {},
    onToggleHomoglyph: () -> Unit = {},
    onSendMessage: (compress: Boolean) -> Unit = {},
) {
    val currentTextRaw = textFieldState.text.toString()

    val currentText =
        if (isHomoglyphEncodingEnabled) {
            HomoglyphCharacterStringTransformer.optimizeUtf8StringWithHomoglyphs(currentTextRaw)
        } else {
            currentTextRaw
        }

    var isCompressionActive by rememberSaveable { mutableStateOf(false) }

    val currentByteLength =
        remember(currentText) {
            // Recalculate only when text changes
            currentText.encodeToByteArray().size
        }

    val compressedByteLength by
        produceState(initialValue = currentByteLength, currentText, textCompressionEnabled, isCompressionActive) {
            if (textCompressionEnabled && isCompressionActive && currentText.isNotEmpty()) {
                try {
                    val compressed = org.meshtastic.feature.messaging.compress.MeshTextCompressor.compress(currentText)
                    value = compressed.encodeToByteArray().size
                } catch (_: Throwable) {
                    value = currentText.encodeToByteArray().size
                }
            } else {
                value = currentText.encodeToByteArray().size
            }
        }

    val effectiveByteLength =
        if (textCompressionEnabled && isCompressionActive) compressedByteLength else currentByteLength
    val isOverLimit = effectiveByteLength > maxByteSize
    val canSend = !isOverLimit && currentText.isNotEmpty() && isEnabled

    // One transformation for the field's whole life: a new instance replaces the transformed state and restarts the
    // IME session, so the latest candidates are read through this holder instead.
    val candidates = rememberUpdatedState(mentionCandidates)
    val mentionOutput = remember { mentionOutputTransformation { candidates.value } }
    val mentionQuery by
        remember(textFieldState) {
            derivedStateOf { currentMentionQuery(textFieldState.text.toString(), textFieldState.selection) }
        }
    val suggestions =
        remember(mentionQuery, mentionCandidates) {
            val query = mentionQuery?.query ?: return@remember emptyList<MentionCandidate>()
            matchingMentionCandidates(mentionCandidates.values, query)
        }

    // While the mention popup is open, Enter / send completes the top suggestion instead of sending a raw @query.
    val mentionActive = mentionQuery != null && suggestions.isNotEmpty()
    fun insertMention(candidate: MentionCandidate) {
        val q = mentionQuery ?: return
        textFieldState.edit {
            val insert = "@${candidate.id} "
            replace(q.start, q.end, insert)
            selection = TextRange(q.start + insert.length)
        }
    }
    val onSendAction: () -> Unit = {
        if (mentionActive) {
            insertMention(suggestions.first())
        } else if (canSend) {
            val compress = textCompressionEnabled && isCompressionActive
            onSendMessage(compress)
            isCompressionActive = false
        }
    }

    var isFocused by remember { mutableStateOf(false) }

    val sendButton: @Composable () -> Unit = {
        // Colour, not just enablement, carries "this will send" — a greyed-out icon reads as broken rather
        // than as waiting for input.
        val sendEnabled = isEnabled && (canSend || mentionActive)
        IconButton(onClick = onSendAction, enabled = sendEnabled) {
            Icon(
                imageVector = MeshtasticIcons.Send,
                contentDescription = stringResource(Res.string.send),
                tint =
                if (sendEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
    // D-pad focus search looks beyond the focused field's edge, so a trailing icon inside the field is unreachable.
    val tvMode = LocalTvMode.current

    Column(modifier = modifier.fillMaxWidth()) {
        if (mentionActive) {
            MentionSuggestions(suggestions = suggestions, onPick = ::insertMention)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            OutlinedTextField(
                modifier =
                Modifier.weight(1f)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .onFocusChanged { isFocused = it.isFocused }
                    // Tunnel phase, not bubble: a multi-line field consumes Enter to insert its newline, so an
                    // Enter-to-send shortcut has to claim the event before the field ever sees it.
                    .onPreviewKeyEvent { keyEvent ->
                        // Enter-to-send is a physical-keyboard shortcut, reached past with Shift. An on-screen
                        // keyboard
                        // has no Shift, so its Enter is left alone to insert the newline it is labelled with.
                        val isEnterNoShift =
                            keyEvent.key == Key.Enter && !keyEvent.isShiftPressed && !keyEvent.isFromSoftKeyboard()
                        if (isEnterNoShift) {
                            if (keyEvent.type == KeyEventType.KeyUp) onSendAction()
                            true // consume both KeyDown and KeyUp to prevent newline insertion
                        } else {
                            false
                        }
                    },
                state = textFieldState,
                outputTransformation = mentionOutput,
                lineLimits = TextFieldLineLimits.MultiLine(1, MAX_LINES),
                enabled = isEnabled,
                shape = RoundedCornerShape(ROUNDED_CORNER_PERCENT.toFloat()),
                isError = isOverLimit,
                placeholder = { Text(stringResource(Res.string.type_a_message)) },
                // A multi-line field must keep its Enter key: Compose only sets IME_FLAG_NO_ENTER_ACTION for
                // ImeAction.Default, and without it an IME may swap Enter for the action, leaving no way to type a
                // newline.
                keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
                supportingText = {
                    // The counter is only useful as the limit approaches or when compression is active and saving space
                    val isCompressedEffective =
                        textCompressionEnabled &&
                            isCompressionActive &&
                            currentText.isNotEmpty() &&
                            compressedByteLength < currentByteLength
                    if (
                        isEnabled &&
                        (
                            isCompressedEffective ||
                                isCompressionActive ||
                                effectiveByteLength >= maxByteSize - COUNTER_VISIBLE_WITHIN_BYTES
                            )
                    ) {
                        val counterText =
                            if (isCompressedEffective) {
                                val bUnit = stringResource(Res.string.byte_unit_symbol)
                                "\uD83D\uDDDC\uFE0F $compressedByteLength/$maxByteSize ($currentByteLength $bUnit)"
                            } else if (isCompressionActive && textCompressionEnabled && currentText.isNotEmpty()) {
                                "\uD83D\uDDDC\uFE0F $effectiveByteLength/$maxByteSize"
                            } else {
                                "$effectiveByteLength/$maxByteSize"
                            }
                        Text(
                            text = counterText,
                            style = MaterialTheme.typography.bodySmall,
                            color =
                            if (isOverLimit) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.End,
                        )
                    }
                },
                // Direct byte limiting via inputTransformation in TextFieldState is complex.
                // The current approach (show error, disable send) is generally preferred for UX.
                // If strict real-time byte trimming is required, it needs careful handling of
                // cursor position and multi-byte characters, likely outside simple inputTransformation.
                trailingIcon = sendButton.takeUnless { tvMode },
            )
            if (tvMode) {
                // Level with the field's single line, not the field plus its byte counter.
                Box(modifier = Modifier.padding(top = SEND_BUTTON_TOP_PADDING, end = 8.dp)) { sendButton() }
            }
        }
        // Markdown formatting toolbar — shown once the field is focused and holds enough text to format (iOS parity).
        if (isEnabled && isFocused && currentText.length >= FORMATTING_TOOLBAR_MIN_CHARS) {
            FormattingToolbar(
                state = textFieldState,
                modifier = Modifier.padding(horizontal = 8.dp),
                isOkToMqtt = isOkToMqtt,
                onToggleOkToMqtt = onToggleOkToMqtt,
                isCompressionAvailable = textCompressionEnabled,
                isCompressionActive = isCompressionActive,
                onToggleCompression = { isCompressionActive = !isCompressionActive },
                isHomoglyphAvailable = true,
                isHomoglyphEnabled = isHomoglyphEncodingEnabled,
                onToggleHomoglyph = onToggleHomoglyph,
            )
        }
    }
}

@Composable
private fun MentionSuggestions(suggestions: List<MentionCandidate>, onPick: (MentionCandidate) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        tonalElevation = 3.dp,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column {
            suggestions.forEach { candidate ->
                Row(
                    modifier =
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { onPick(candidate) }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = candidate.shortName,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                    Text(
                        text = candidate.longName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
fun MessageInputPreview() {
    val mentionCandidates = persistentMapOf<String, MentionCandidate>()
    AppTheme {
        Surface {
            Column(modifier = Modifier.padding(8.dp)) {
                MessageInput(
                    isEnabled = true,
                    isHomoglyphEncodingEnabled = false,
                    mentionCandidates = mentionCandidates,
                    textFieldState = rememberTextFieldState("Hello"),
                    onSendMessage = {},
                )
                Spacer(Modifier.size(16.dp))
                MessageInput(
                    isEnabled = false,
                    isHomoglyphEncodingEnabled = false,
                    mentionCandidates = mentionCandidates,
                    textFieldState = rememberTextFieldState("Disabled"),
                    onSendMessage = {},
                )
                Spacer(Modifier.size(16.dp))
                MessageInput(
                    isEnabled = true,
                    isHomoglyphEncodingEnabled = false,
                    mentionCandidates = mentionCandidates,
                    textFieldState =
                    rememberTextFieldState(
                        "A very long message that might exceed the byte limit " +
                            "and cause an error state display for the user to see clearly.",
                    ),
                    onSendMessage = {},
                    maxByteSize = 50, // Test with a smaller limit
                )
                Spacer(Modifier.size(16.dp))
                // Test Japanese characters (multi-byte)
                MessageInput(
                    isEnabled = true,
                    isHomoglyphEncodingEnabled = false,
                    mentionCandidates = mentionCandidates,
                    textFieldState = rememberTextFieldState("こんにちは世界"), // Hello World in Japanese
                    onSendMessage = {},
                    maxByteSize = 10,
                    // Each char is 3 bytes, so "こん" (6 bytes) is ok, "こんに" (9 bytes) is ok, "こんにち"
                    // (12 bytes) is over
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
fun RetiredChannelNoticePreview() {
    AppTheme {
        Surface {
            Column(modifier = Modifier.padding(8.dp)) {
                MessageInput(
                    isEnabled = true,
                    isHomoglyphEncodingEnabled = false,
                    mentionCandidates = persistentMapOf(),
                    textFieldState = rememberTextFieldState("Still on the air"),
                    onSendMessage = {},
                )
                Spacer(Modifier.size(16.dp))
                RetiredChannelNotice()
            }
        }
    }
}

private const val FAST_SCROLL_CHUNK_SIZE = 30
private const val SCROLL_JUMP_OFFSET = 10
private const val LOAD_TIMEOUT_MS = 5000L

private suspend fun scrollToMessage(
    targetUuid: Long,
    pagedMessages: LazyPagingItems<Message>,
    listState: LazyListState,
) {
    var index = pagedMessages.itemSnapshotList.indexOfFirst { it?.uuid == targetUuid }
    if (index != -1) {
        val diff = listState.firstVisibleItemIndex - index
        if (abs(diff) > FAST_SCROLL_CHUNK_SIZE) {
            val jumpIndex = if (diff > 0) index + SCROLL_JUMP_OFFSET else index - SCROLL_JUMP_OFFSET
            listState.scrollToItem(jumpIndex.coerceIn(0, pagedMessages.itemCount - 1))
        }
        listState.animateScrollToItem(index)
        return
    }

    // The target message is not in the currently loaded pages of pagedMessages.
    // Progressively request subsequent pages by accessing the last loaded item until
    // the target appears in the snapshot or end of pagination is reached.
    while (
        index == -1 &&
        !pagedMessages.loadState.append.endOfPaginationReached &&
        pagedMessages.loadState.append !is LoadState.Error
    ) {
        val lastIndex = pagedMessages.itemCount - 1
        if (lastIndex >= 0) {
            // Accessing the last item in LazyPagingItems sends a hint to PageFetcher to load the next page
            pagedMessages[lastIndex]
        }

        val currentCount = pagedMessages.itemCount
        val loaded =
            withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                snapshotFlow {
                    val found = pagedMessages.itemSnapshotList.indexOfFirst { it?.uuid == targetUuid }
                    val countChanged = pagedMessages.itemCount > currentCount
                    val endReached = pagedMessages.loadState.append.endOfPaginationReached
                    val isError = pagedMessages.loadState.append is LoadState.Error
                    found != -1 || countChanged || endReached || isError
                }
                    .filter { it }
                    .first()
            }

        if (loaded == null) {
            break
        }

        index = pagedMessages.itemSnapshotList.indexOfFirst { it?.uuid == targetUuid }
    }

    if (index != -1) {
        val diff = listState.firstVisibleItemIndex - index
        if (abs(diff) > FAST_SCROLL_CHUNK_SIZE) {
            val jumpIndex = if (diff > 0) index + SCROLL_JUMP_OFFSET else index - SCROLL_JUMP_OFFSET
            listState.scrollToItem(jumpIndex.coerceIn(0, pagedMessages.itemCount - 1))
        }
        listState.animateScrollToItem(index)
    }
}
