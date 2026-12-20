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
@file:Suppress("MagicNumber", "LongMethod", "CyclomaticComplexMethod")

package org.meshtastic.feature.messaging.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.common.util.DateFormatter
import org.meshtastic.core.common.util.HopReactionFormatter
import org.meshtastic.core.common.util.RtttlParser
import org.meshtastic.core.model.LinkPreview
import org.meshtastic.core.model.Message
import org.meshtastic.core.model.MessageStatus
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.Reaction
import org.meshtastic.core.model.effectiveLongName
import org.meshtastic.core.model.isAckProofForged
import org.meshtastic.core.network.service.ImageUrlResolver
import org.meshtastic.core.network.service.LinkPreviewService
import org.meshtastic.core.network.service.ResolvedMedia
import org.meshtastic.core.network.service.ResolvedMediaType
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.a11y_message_from
import org.meshtastic.core.resources.action_react_with_emoji
import org.meshtastic.core.resources.action_select_message
import org.meshtastic.core.resources.action_show_message_status
import org.meshtastic.core.resources.action_view_original_message
import org.meshtastic.core.resources.filter_message_label
import org.meshtastic.core.resources.forward
import org.meshtastic.core.resources.forwarded_from
import org.meshtastic.core.resources.image_loading_error
import org.meshtastic.core.resources.message_translated_label
import org.meshtastic.core.resources.pinned_messages
import org.meshtastic.core.resources.pixel_art_saved
import org.meshtastic.core.resources.reply
import org.meshtastic.core.resources.security_channel_key_message
import org.meshtastic.core.resources.security_signed_verified
import org.meshtastic.core.ui.component.AutoLinkText
import org.meshtastic.core.ui.component.HighlightedText
import org.meshtastic.core.ui.component.NODE_TINT_EMPHASIZED
import org.meshtastic.core.ui.component.NODE_TINT_MUTED
import org.meshtastic.core.ui.component.NODE_TINT_NORMAL
import org.meshtastic.core.ui.component.NodeChip
import org.meshtastic.core.ui.component.PlatformAudioPlayer
import org.meshtastic.core.ui.component.PlatformVideoPlayerCard
import org.meshtastic.core.ui.component.Rssi
import org.meshtastic.core.ui.component.Snr
import org.meshtastic.core.ui.component.TransportIcon
import org.meshtastic.core.ui.component.nodeBorderStroke
import org.meshtastic.core.ui.component.nodeTintedContainer
import org.meshtastic.core.ui.emoji.EmojiPickerDialog
import org.meshtastic.core.ui.icon.Add
import org.meshtastic.core.ui.icon.FormatQuote
import org.meshtastic.core.ui.icon.HopCount
import org.meshtastic.core.ui.icon.Image
import org.meshtastic.core.ui.icon.Keep
import org.meshtastic.core.ui.icon.LockOpen
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.Remove
import org.meshtastic.core.ui.icon.Reply
import org.meshtastic.core.ui.icon.ShieldCheck
import org.meshtastic.core.ui.sound.PendingRingtoneHolder
import org.meshtastic.core.ui.theme.LocalMessageBubbleStyle
import org.meshtastic.core.ui.theme.MessageItemColors
import org.meshtastic.core.ui.theme.StatusColors.StatusGreen
import org.meshtastic.core.ui.theme.StatusColors.StatusYellow
import org.meshtastic.core.ui.util.createClipEntry
import org.meshtastic.core.ui.util.rememberGetLocalImageFile
import org.meshtastic.core.ui.util.rememberSaveImageLocally
import org.meshtastic.core.ui.util.saveFileToDownloads
import org.meshtastic.feature.messaging.compress.MeshTextCompressor
import org.meshtastic.feature.messaging.image.MonochromeImageCodec
import org.meshtastic.feature.messaging.receivedRelayNode

internal const val MESSAGE_STATUS_LABEL_TEST_TAG = "message_status_label"

private val FORWARD_REGEX =
    Regex(
        """^\[f:\s*(@?![0-9a-fA-F]{8})\]\s*\n?""",
        RegexOption.IGNORE_CASE,
    )

/** Selects the persisted compact label or formats the raw display instant with platform date/time conventions. */
internal fun formatMessageTimestamp(
    message: Message,
    showFullMessageTimestamp: Boolean,
    fullDateTimeFormatter: (Long) -> String = DateFormatter::formatDateTimeShort,
): String = if (showFullMessageTimestamp) {
    fullDateTimeFormatter(message.displayTime)
} else {
    message.time
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun MessageItem(
    modifier: Modifier = Modifier,
    node: Node,
    ourNode: Node,
    message: Message,
    selected: Boolean,
    inSelectionMode: Boolean = false,
    onReply: () -> Unit = {},
    sendReaction: (String) -> Unit = {},
    onShowReactions: () -> Unit = {},
    showUserName: Boolean = true,
    showFullMessageTimestamp: Boolean = false,
    emojis: List<Reaction> = emptyList(),
    quickEmojis: List<String> = listOf("👍", "👎", "😂", "🔥", "❤️", "😮"),
    /** False for an archived conversation: existing reactions still render, but none can be added. */
    canReact: Boolean = true,
    /** False for an archived conversation: its channel is gone, so there is nothing to reply into. */
    canReply: Boolean = true,
    /**
     * Hoisted so the list can keep at most one bar open and close it on a tap anywhere else; owning it here would leave
     * every row's bar independent, and none of them able to see a tap outside their own bubble.
     */
    quickReactionsOpen: Boolean = false,
    onQuickReactionsOpenChange: (Boolean) -> Unit = {},
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onDoubleClick: () -> Unit = {},
    onSelect: () -> Unit = {},
    onDelete: () -> Unit = {},
    onClickChip: (Node) -> Unit = {},
    resolveMention: (String) -> Node? = { null },
    onNavigateToOriginalMessage: (Int) -> Unit = {},
    onStatusClick: () -> Unit = {},
    hasSamePrev: Boolean = false,
    hasSameNext: Boolean = false,
    searchQuery: String = "",
    translationAvailable: Boolean = false,
    textCompressionEnabled: Boolean = false,
    pixelArtEnabled: Boolean = true,
    photoHostingEnabled: Boolean = true,
    builtInImageViewerEnabled: Boolean = true,
    linkPreviewEnabled: Boolean = true,
    pinnedMessagesEnabled: Boolean = true,
    isDirectMessage: Boolean = false,
    /** Names the node behind a relay byte; called only when the actions sheet opens. */
    resolveRelay: (Int?) -> String? = { null },
    onTranslate: () -> Unit = {},
    onToggleTranslation: () -> Unit = {},
    onOpenImageViewer: (List<Triple<String, String?, String?>>, Int) -> Unit = { _, _ -> },
    onTogglePin: () -> Unit = {},
    linkPreviewService: LinkPreviewService? = null,
    onShowSnackbar: suspend (String) -> Unit = {},
    onForwardMessage: (String) -> Unit = {},
    navigateToExtNotification: () -> Unit = {},
    zxMediaSummary: org.meshtastic.feature.messaging.zxmedia.ZxMediaGroupSummary? = null,
    meshPicSummary: org.meshtastic.feature.messaging.meshpic.MeshPicGroupSummary? = null,
) = Column(
    modifier =
    modifier
        .fillMaxWidth()
        // Wider gap between sender groups, tight spacing within a group, so runs read as one unit.
        .padding(
            top =
            if (hasSamePrev) {
                (LocalMessageBubbleStyle.current.bubbleSpacing / 4).coerceAtLeast(1.dp)
            } else {
                LocalMessageBubbleStyle.current.bubbleSpacing
            },
        ),
) {
    val bubbleStyle = LocalMessageBubbleStyle.current
    var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }
    val clipboardManager = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val isLocal = node.num == ourNode.num
    val computedHopReaction =
        remember(canReact, message.fromLocal, isLocal, message.hopsAway, message.snr, message.rssi) {
            if (canReact && !message.fromLocal && !isLocal) {
                HopReactionFormatter.format(message.hopsAway, message.snr, message.rssi)
            } else {
                null
            }
        }
    val timestamp = formatMessageTimestamp(message, showFullMessageTimestamp)
    val statusString = message.getStatusStringRes(isDirectMessage)
    val isDirectImplicitAck = message.status == MessageStatus.DELIVERED && isDirectMessage
    val isRetryableFailure = message.status == MessageStatus.ERROR && message.isStatusRetryable(isDirectMessage)
    val isForgedAck = isAckProofForged(message.ackProofStatus)
    // While searching, always show the original text — FTS matches and highlights apply to it, not the translation.
    val showsTranslation = message.showTranslated && message.translatedText != null && searchQuery.isEmpty()
    val forwardMatch = remember(message.text) { FORWARD_REGEX.find(message.text) }
    val forwardedAuthor = forwardMatch?.groupValues?.getOrNull(1)?.trim()
    val cleanText = if (forwardMatch != null) message.text.substring(forwardMatch.range.last + 1) else message.text
    val isCompressedMessage = remember(cleanText) { MeshTextCompressor.isCompressed(cleanText) }
    val rawBodyText =
        if (forwardMatch != null) cleanText else message.displayedText(searching = searchQuery.isNotEmpty())
    val decompressedText by
        produceState(initialValue = rawBodyText, rawBodyText, textCompressionEnabled) {
            if (textCompressionEnabled && isCompressedMessage) {
                try {
                    value = MeshTextCompressor.decompress(rawBodyText)
                } catch (_: Throwable) {
                    value = rawBodyText
                }
            } else {
                value = rawBodyText
            }
        }
    val bodyText = decompressedText
    val monoImage =
        remember(message.rawBytes, message.portNum, pixelArtEnabled) {
            val rawBytes = message.rawBytes
            if (
                pixelArtEnabled &&
                message.portNum == org.meshtastic.proto.PortNum.PRIVATE_APP.value &&
                rawBytes != null
            ) {
                MonochromeImageCodec.decode(rawBytes)
            } else {
                null
            }
        }
    val rtttlSong = remember(bodyText) { RtttlParser.parse(bodyText) }
    val zxImage =
        remember(message.rawBytes, message.portNum) {
            val rawBytes = message.rawBytes
            if (
                message.portNum == org.meshtastic.proto.PortNum.PRIVATE_APP.value &&
                rawBytes != null &&
                org.meshtastic.feature.messaging.zxmedia.ZxMediaType.typeOf(rawBytes) ==
                org.meshtastic.feature.messaging.zxmedia.ZxMediaType.IMAGE
            ) {
                org.meshtastic.feature.messaging.zxmedia.ZxImageCodec.decodeStream(rawBytes)
            } else {
                null
            }
        }
    val zxVoice =
        remember(message.rawBytes, message.portNum) {
            val rawBytes = message.rawBytes
            if (
                message.portNum == org.meshtastic.proto.PortNum.PRIVATE_APP.value &&
                rawBytes != null &&
                org.meshtastic.feature.messaging.zxmedia.ZxMediaType.typeOf(rawBytes) ==
                org.meshtastic.feature.messaging.zxmedia.ZxMediaType.VOICE
            ) {
                org.meshtastic.feature.messaging.zxmedia.ZxVoiceCodec.decodeStream(rawBytes)
            } else {
                null
            }
        }
    val resolvedForwardNode =
        remember(forwardedAuthor, resolveMention) {
            if (forwardedAuthor != null) {
                val cleanId = forwardedAuthor.removePrefix("@")
                resolveMention(cleanId)
            } else {
                null
            }
        }
    val displayForwardedAuthor =
        remember(resolvedForwardNode, forwardedAuthor) {
            resolvedForwardNode?.effectiveLongName?.ifEmpty { resolvedForwardNode.user.short_name }
                ?: forwardedAuthor?.removePrefix("@")
        }
    val pixelArtSavedText = stringResource(Res.string.pixel_art_saved)
    val forwardText =
        remember(message.fromLocal, ourNode, node, cleanText, forwardMatch, bodyText) {
            val authorNode = if (message.fromLocal) ourNode else node
            val authorId =
                authorNode.user.id.ifEmpty {
                    "!" + authorNode.num.toUInt().toString(16).padStart(8, '0')
                }
            val normalizedId = if (authorId.startsWith("!")) authorId else "!$authorId"
            val textToForward = if (forwardMatch != null) cleanText else bodyText
            "[f:@$normalizedId]\n$textToForward"
        }

    if (activeSheet != null) {
        ModalBottomSheet(onDismissRequest = { activeSheet = null }, sheetState = sheetState) {
            when (activeSheet) {
                ActiveSheet.Actions -> {
                    MessageActionsContent(
                        quickEmojis = if (canReact) quickEmojis else emptyList(),
                        onReply = {
                            activeSheet = null
                            onReply()
                        },
                        onReact = { emoji ->
                            activeSheet = null
                            sendReaction(emoji)
                        },
                        onMoreReactions = { activeSheet = ActiveSheet.Emoji },
                        onCopy = {
                            activeSheet = null
                            coroutineScope.launch {
                                clipboardManager.setClipEntry(createClipEntry(bodyText, "message"))
                            }
                        },
                        onSelect = {
                            activeSheet = null
                            onSelect()
                        },
                        onDelete = {
                            activeSheet = null
                            onDelete()
                        },
                        statusString = statusString,
                        status =
                        if (isLocal) {
                            message.status
                        } else {
                            null
                        },
                        // Mesh time (rx_time), matching the bubble header. receivedTime is when this phone
                        // pulled the packet off the node, which is misleading after an offline backlog sync.
                        timestamp = timestamp,
                        // A sent message's relay is the ack's, shown in its status dialog instead.
                        relay =
                        if (message.fromLocal) {
                            null
                        } else {
                            resolveRelay(
                                receivedRelayNode(
                                    message.relayNode,
                                    message.hopsAway,
                                    message.viaMqtt,
                                    message.transportMechanism,
                                ),
                            )
                        },
                        xeddsaSigned = message.xeddsaSigned,
                        channelKeyEncrypted = message.channelKeyEncrypted,
                        ackProofStatus = message.ackProofStatus,
                        onStatus = onStatusClick,
                        translationRowState = translationRowStateFor(message, translationAvailable),
                        onTranslate = {
                            activeSheet = null
                            onTranslate()
                        },
                        onToggleTranslation = {
                            activeSheet = null
                            onToggleTranslation()
                        },
                        pinnedMessagesEnabled = pinnedMessagesEnabled,
                        isPinned = message.pinnedMessage,
                        onTogglePin = {
                            activeSheet = null
                            onTogglePin()
                        },
                        hopReaction = computedHopReaction,
                        onForward =
                        if (monoImage != null) {
                            null
                        } else {
                            {
                                activeSheet = null
                                onForwardMessage(forwardText)
                            }
                        },
                        isRtttl = rtttlSong != null,
                        onSetRingtone = {
                            activeSheet = null
                            PendingRingtoneHolder.pendingRingtone = bodyText
                            navigateToExtNotification()
                        },
                        isPixelArt = monoImage != null,
                        onSavePixelArt = {
                            activeSheet = null
                            if (monoImage != null) {
                                val pngBytes = MonochromeImageCodec.toPng(monoImage)
                                val fileName = "pixel_art_${message.uuid}.png"
                                saveFileToDownloads(fileName, pngBytes)
                                coroutineScope.launch { onShowSnackbar(pixelArtSavedText) }
                            }
                        },
                    )
                }

                ActiveSheet.Emoji -> {
                    EmojiPickerDialog(
                        onDismiss = { activeSheet = null },
                        onConfirm = { emoji ->
                            activeSheet = null
                            sendReaction(emoji)
                        },
                    )
                }

                null -> {}
            }
        }
    }

    val containsBel = message.text.contains('\u0007')

    val nodeColor = Color(if (message.fromLocal) ourNode.colors.second else node.colors.second)
    // Match the node card: a faint node wash over the neutral surface + a node outline (more AA than a saturated
    // fill).
    val tintFraction =
        when {
            inSelectionMode && selected -> NODE_TINT_EMPHASIZED
            message.filtered || (inSelectionMode && !selected) -> NODE_TINT_MUTED
            else -> NODE_TINT_NORMAL
        }
    val containerColor = nodeTintedContainer(nodeColor, fraction = tintFraction)
    val cardBorder = nodeBorderStroke(nodeColor, active = selected)
    val contentColor = MaterialTheme.colorScheme.onSurface
    val metadataStyle = MaterialTheme.typography.labelSmall
    val messageShape =
        getMessageBubbleShape(
            cornerRadius = bubbleStyle.bubbleCornerRadius,
            isSender = message.fromLocal,
            hasSamePrev = hasSamePrev,
            hasSameNext = hasSameNext,
        )
    val messageModifier =
        Modifier.padding(horizontal = 12.dp)
            .then(
                if (containsBel) {
                    Modifier.border(2.dp, color = MessageItemColors.Red, shape = messageShape)
                } else {
                    Modifier
                },
            )
    val senderName = if (message.fromLocal) ourNode.effectiveLongName else node.effectiveLongName
    val messageA11yText = stringResource(Res.string.a11y_message_from, senderName, bodyText)
    val selectLabel = stringResource(Res.string.action_select_message)
    val reactLabel = stringResource(Res.string.action_react_with_emoji)
    // Timestamp lives in the group header (Google Chat pattern) rather than inside every bubble; grouping is
    // time-windowed upstream, so the header time is always close to every message in the run.
    if (showUserName) {
        if (message.fromLocal) {
            Text(
                text = timestamp,
                modifier = Modifier.align(Alignment.End).padding(end = 12.dp, bottom = 2.dp),
                style = metadataStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                NodeChip(node = node, onClick = onClickChip)
                Text(
                    text = node.effectiveLongName,
                    modifier = Modifier.weight(1f, fill = false),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(text = timestamp, style = metadataStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    // Reactions live on the bubble, where the eye already is, instead of behind a modal that covers the
    // conversation.
    // Reached by long press or double tap; neither sends anything on its own, because a reaction is a real packet
    // on a
    // duty-cycled radio. The overflow button keeps the full actions sheet one tap away.
    AnimatedVisibility(
        // Stays available on an archived conversation even though its emoji are gone: this bar carries the only
        // route to the actions sheet, and copy, select, delete and status all still apply to archived messages.
        visible = quickReactionsOpen && !inSelectionMode,
        modifier = Modifier.align(if (message.fromLocal) Alignment.End else Alignment.Start),
    ) {
        Surface(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            shape = MaterialTheme.shapes.largeIncreased,
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
        ) {
            QuickEmojiRow(
                quickEmojis = quickEmojis,
                onReact = { emoji ->
                    onQuickReactionsOpenChange(false)
                    sendReaction(emoji)
                },
                onMoreReactions = {
                    onQuickReactionsOpenChange(false)
                    activeSheet = ActiveSheet.Emoji
                },
                onMoreActions = {
                    onQuickReactionsOpenChange(false)
                    activeSheet = ActiveSheet.Actions
                },
                hopReaction = computedHopReaction,
            )
        }
    }

    val haptics = LocalHapticFeedback.current
    val swipeThresholdPx = with(LocalDensity.current) { REPLY_SWIPE_THRESHOLD.toPx() }
    // Drag toward the reading direction, so the gesture reads the same way under RTL.
    val swipeSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val swipeOffset = remember(message.uuid) { Animatable(0f) }
    val settleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    var swipeArmed by remember(message.uuid) { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        // An archived conversation cannot send, so the swipe neither renders nor arms. Left in place it would buzz
        // at the threshold and then drop the reply silently.
        if (canReply) {
            ReplySwipeAffordance(
                progress = (swipeOffset.value * swipeSign / swipeThresholdPx).coerceIn(0f, 1f),
                modifier = Modifier.align(if (message.fromLocal) Alignment.CenterEnd else Alignment.CenterStart),
            )
        }
        Surface(
            modifier =
            Modifier.align(if (message.fromLocal) Alignment.CenterEnd else Alignment.CenterStart)
                .graphicsLayer { translationX = swipeOffset.value }
                .pointerInput(message.uuid, inSelectionMode, canReply) {
                    if (inSelectionMode || !canReply) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val reached = swipeOffset.value * swipeSign >= swipeThresholdPx
                            swipeArmed = false
                            // Fire before animating home: Animatable serializes mutations, so a fresh drag
                            // would
                            // cancel the settle coroutine and take the reply with it.
                            if (reached) onReply()
                            coroutineScope.launch { swipeOffset.animateTo(0f, settleSpec) }
                        },
                        onDragCancel = {
                            swipeArmed = false
                            coroutineScope.launch { swipeOffset.animateTo(0f, settleSpec) }
                        },
                    ) { change, dragAmount ->
                        // detectHorizontalDragGestures already applies horizontal touch slop, so this tests
                        // direction, not axis: claim the gesture only while dragging toward reply, so a
                        // back-swipe still reaches whatever is behind.
                        val next = (swipeOffset.value + dragAmount) * swipeSign
                        if (next > 0f) change.consume()
                        val clamped = next.coerceIn(0f, swipeThresholdPx * REPLY_SWIPE_OVERDRAG) * swipeSign
                        coroutineScope.launch { swipeOffset.snapTo(clamped) }
                        val reached = clamped * swipeSign >= swipeThresholdPx
                        if (reached != swipeArmed) {
                            swipeArmed = reached
                            if (reached) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }
                // Reserve space on the opposite side and cap the width so bubbles never span the
                // whole screen (keeps sender sides scannable on phones and wide layouts alike).
                .padding(
                    start = if (!message.fromLocal) 0.dp else 36.dp,
                    end = if (message.fromLocal) 0.dp else 36.dp,
                )
                .widthIn(max = 480.dp)
                .then(messageModifier)
                .clip(messageShape)
                .combinedClickable(
                    onClickLabel = if (inSelectionMode) selectLabel else null,
                    onClick = { if (quickReactionsOpen) onQuickReactionsOpenChange(false) else onClick() },
                    onLongClickLabel = if (inSelectionMode) selectLabel else reactLabel,
                    onLongClick = {
                        onLongClick()
                        if (!inSelectionMode) {
                            onQuickReactionsOpenChange(true)
                        }
                    },
                    onDoubleClick = {
                        onDoubleClick()
                        if (!inSelectionMode) onQuickReactionsOpenChange(!quickReactionsOpen)
                    },
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = messageA11yText
                    role = Role.Button
                    isSensitiveData = true
                },
            color = containerColor,
            contentColor = contentColor,
            // Bubble corners follow the sender side and grouping with neighboring messages.
            shape = messageShape,
            border = cardBorder,
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                val originalMessage = message.originalMessage
                if (originalMessage != null && originalMessage.packetId != 0) {
                    OriginalMessageSnippet(
                        modifier = Modifier.fillMaxWidth(),
                        message = message,
                        ourNode = ourNode,
                        onNavigateToOriginalMessage = onNavigateToOriginalMessage,
                    )
                } else if (!displayForwardedAuthor.isNullOrEmpty()) {
                    ForwardedMessageSnippet(
                        author = displayForwardedAuthor,
                        onClickAuthor = resolvedForwardNode?.let { fn -> { onClickChip(fn) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Column(
                    modifier =
                    Modifier.padding(
                        horizontal = bubbleStyle.bubblePadding,
                        vertical = (bubbleStyle.bubblePadding * 0.67f).coerceAtLeast(4.dp),
                    ),
                ) {
                    var pixelScale by remember(message.uuid) { mutableFloatStateOf(1f) }
                    val allUrls = remember(bodyText) { ImageUrlResolver.extractAllUrls(bodyText) }
                    val photoUrls =
                        remember(allUrls, photoHostingEnabled) {
                            if (photoHostingEnabled) {
                                allUrls.filter { ImageUrlResolver.isPhotoHostingOrDirectImageUrl(it) }
                            } else {
                                emptyList()
                            }
                        }
                    val webUrls = remember(allUrls, photoUrls) { allUrls.filterNot { it in photoUrls } }
                    val fastMedia =
                        remember(photoUrls) {
                            photoUrls.mapNotNull { url -> ImageUrlResolver.getFastPathMedia(url) }
                        }
                    val resolvedMediaList by
                        produceState(initialValue = fastMedia, photoUrls) {
                            val resolvedList = mutableListOf<ResolvedMedia>()
                            for (url in photoUrls) {
                                val fast = ImageUrlResolver.getFastPathMedia(url)
                                if (fast != null) {
                                    resolvedList.add(fast)
                                } else {
                                    val resolved = ImageUrlResolver.resolveMedia(url)
                                    if (resolved != null) {
                                        resolvedList.add(resolved)
                                    } else {
                                        val fallbackImg = ImageUrlResolver.getFastPathImageUrl(url)
                                        if (fallbackImg != null) {
                                            resolvedList.add(
                                                ResolvedMedia(
                                                    originalUrl = url,
                                                    mediaUrl = fallbackImg,
                                                    type = ResolvedMediaType.IMAGE,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                            value = resolvedList
                        }
                    val imageUrls =
                        remember(resolvedMediaList) {
                            resolvedMediaList
                                .filter { it.type == ResolvedMediaType.IMAGE }
                                .map { it.originalUrl to it.mediaUrl }
                        }
                    val audioMedia =
                        remember(resolvedMediaList) {
                            resolvedMediaList.filter { it.type == ResolvedMediaType.AUDIO }
                        }
                    val videoMedia =
                        remember(resolvedMediaList) {
                            resolvedMediaList.filter { it.type == ResolvedMediaType.VIDEO }
                        }
                    val resolvedLinkPreviewService = linkPreviewService
                    val linkPreview by
                        produceState<LinkPreview?>(initialValue = null, webUrls, linkPreviewEnabled) {
                            if (
                                linkPreviewEnabled &&
                                webUrls.isNotEmpty() &&
                                searchQuery.isEmpty() &&
                                resolvedLinkPreviewService != null
                            ) {
                                value = resolvedLinkPreviewService.getLinkPreview(webUrls.first())
                            } else {
                                value = null
                            }
                        }
                    val hasPhotoImages = photoUrls.isNotEmpty()

                    if (monoImage != null) {
                        val imageAspect = monoImage.width.toFloat() / monoImage.height.toFloat()
                        val baseWidth =
                            if (imageAspect >= 1f) 220.dp else (220.dp * imageAspect).coerceAtLeast(140.dp)
                        val targetWidth = baseWidth * pixelScale
                        val targetHeight = targetWidth / imageAspect
                        val theme = MonochromeImageCodec.getTheme(monoImage.themeIndex)
                        val bgColor = Color(theme.backgroundColor)
                        val fgColor = Color(theme.foregroundColor)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (message.fromLocal) {
                                PixelArtScaleControls(
                                    canZoomIn = pixelScale < 0.99f,
                                    canZoomOut = pixelScale > 0.41f,
                                    onZoomIn = { pixelScale = (pixelScale + 0.2f).coerceAtMost(1f) },
                                    onZoomOut = { pixelScale = (pixelScale - 0.2f).coerceAtLeast(0.4f) },
                                )
                            }
                            Box(
                                modifier =
                                Modifier.size(width = targetWidth, height = targetHeight)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bgColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cellW = size.width / monoImage.width
                                    val cellH = size.height / monoImage.height
                                    for (y in 0 until monoImage.height) {
                                        for (x in 0 until monoImage.width) {
                                            val idx = y * monoImage.width + x
                                            if (
                                                idx < monoImage.pixels.size &&
                                                monoImage.pixels[idx] == theme.foregroundColor.toInt()
                                            ) {
                                                drawRect(
                                                    color = fgColor,
                                                    topLeft = Offset(x * cellW, y * cellH),
                                                    size = Size(cellW + 0.5f, cellH + 0.5f),
                                                )
                                            }
                                        }
                                    }
                                    if (monoImage.showGrid) {
                                        val fgLum =
                                            0.299f * fgColor.red + 0.587f * fgColor.green + 0.114f * fgColor.blue
                                        val bgLum =
                                            0.299f * bgColor.red + 0.587f * bgColor.green + 0.114f * bgColor.blue
                                        val fgGridColor =
                                            if (fgLum < 0.45f) {
                                                Color.White.copy(alpha = 0.35f)
                                            } else {
                                                Color.Black.copy(alpha = 0.35f)
                                            }
                                        val bgGridColor =
                                            if (bgLum < 0.45f) {
                                                Color.White.copy(alpha = 0.35f)
                                            } else {
                                                Color.Black.copy(alpha = 0.35f)
                                            }
                                        for (y in 0 until monoImage.height) {
                                            for (x in 0 until monoImage.width) {
                                                val idx = y * monoImage.width + x
                                                val isFg =
                                                    idx < monoImage.pixels.size &&
                                                        monoImage.pixels[idx] == theme.foregroundColor.toInt()
                                                drawRect(
                                                    color = if (isFg) fgGridColor else bgGridColor,
                                                    topLeft = Offset(x * cellW, y * cellH),
                                                    size = Size(cellW, cellH),
                                                    style = Stroke(width = 1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (!message.fromLocal) {
                                PixelArtScaleControls(
                                    canZoomIn = pixelScale < 0.99f,
                                    canZoomOut = pixelScale > 0.41f,
                                    onZoomIn = { pixelScale = (pixelScale + 0.2f).coerceAtMost(1f) },
                                    onZoomOut = { pixelScale = (pixelScale - 0.2f).coerceAtLeast(0.4f) },
                                )
                            }
                        }
                    } else if (hasPhotoImages && searchQuery.isEmpty()) {
                        Column {
                            if (imageUrls.isNotEmpty()) {
                                ImageCollage(
                                    imageUrls = imageUrls,
                                    builtInImageViewerEnabled = builtInImageViewerEnabled,
                                    onOpenImageViewer = onOpenImageViewer,
                                )
                            }
                            audioMedia.forEach { audio ->
                                if (imageUrls.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                PlatformAudioPlayer(
                                    url = audio.mediaUrl,
                                    title = audio.title,
                                    originalUrl = audio.originalUrl,
                                )
                            }
                            videoMedia.forEach { video ->
                                if (imageUrls.isNotEmpty() || audioMedia.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                PlatformVideoPlayerCard(
                                    url = video.mediaUrl,
                                    title = video.title,
                                    originalUrl = video.originalUrl,
                                    previewUrl = video.previewUrl,
                                )
                            }
                            val remainingText =
                                remember(bodyText, photoUrls) {
                                    var text = bodyText
                                    for (url in photoUrls) {
                                        text = text.replace(url, "")
                                    }
                                    text.trim()
                                }
                            val bodyStyle =
                                MaterialTheme.typography.bodyLarge.let { base ->
                                    if (bubbleStyle.fontScale != 1.0f) {
                                        base.copy(fontSize = base.fontSize * bubbleStyle.fontScale)
                                    } else {
                                        base
                                    }
                                }
                            if (remainingText.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                val mentionDisplayName =
                                    remember(resolveMention) {
                                        { id: String ->
                                            resolveMention(id)?.let {
                                                it.user.long_name.ifEmpty { it.user.short_name }
                                            }
                                        }
                                    }
                                AutoLinkText(
                                    text = remainingText,
                                    style = bodyStyle,
                                    color = contentColor,
                                    mentionName = mentionDisplayName,
                                    onMentionClick = { id -> resolveMention(id)?.let(onClickChip) },
                                )
                            }
                            if (linkPreview != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                LinkPreviewCard(preview = linkPreview!!)
                            }
                        }
                    } else if (searchQuery.isNotEmpty()) {
                        val bodyStyle =
                            MaterialTheme.typography.bodyLarge.let { base ->
                                if (bubbleStyle.fontScale != 1.0f) {
                                    base.copy(fontSize = base.fontSize * bubbleStyle.fontScale)
                                } else {
                                    base
                                }
                            }
                        HighlightedText(
                            text = message.text,
                            query = searchQuery,
                            style = bodyStyle,
                            color = contentColor,
                        )
                    } else if (meshPicSummary != null) {
                        org.meshtastic.feature.messaging.meshpic.MeshPicGroupCard(summary = meshPicSummary)
                    } else if (zxMediaSummary != null) {
                        org.meshtastic.feature.messaging.zxmedia.ZxMediaGroupCard(summary = zxMediaSummary)
                    } else if (zxImage != null) {
                        org.meshtastic.feature.messaging.zxmedia.ZxImageMessageCard(picture = zxImage)
                    } else if (zxVoice != null) {
                        org.meshtastic.feature.messaging.zxmedia.ZxVoiceMessageCard(
                            messageId = message.uuid.toString(),
                            voice = zxVoice,
                        )
                    } else if (rtttlSong != null) {
                        RtttlPlayerCard(
                            messageId = message.uuid.toString(),
                            song = rtttlSong,
                        )
                    } else {
                        Column {
                            val bodyStyle =
                                MaterialTheme.typography.bodyLarge.let { base ->
                                    if (bubbleStyle.fontScale != 1.0f) {
                                        base.copy(fontSize = base.fontSize * bubbleStyle.fontScale)
                                    } else {
                                        base
                                    }
                                }
                            val mentionDisplayName =
                                remember(resolveMention) {
                                    { id: String ->
                                        resolveMention(id)?.let {
                                            it.effectiveLongName.ifEmpty { it.user.short_name }
                                        }
                                    }
                                }
                            AutoLinkText(
                                text = bodyText,
                                style = bodyStyle,
                                color = contentColor,
                                mentionName = mentionDisplayName,
                                onMentionClick = { id -> resolveMention(id)?.let(onClickChip) },
                            )
                            if (linkPreview != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                LinkPreviewCard(preview = linkPreview!!)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!message.fromLocal) {
                            // All mesh diagnostics (signature, signal or hops, transport) grouped in one compact
                            // run.
                            DiagnosticsRow {
                                // XEdDSA is only set on verified broadcasts, never DMs — so this never shows on a
                                // DM.
                                if (message.xeddsaSigned) {
                                    Icon(
                                        imageVector = MeshtasticIcons.ShieldCheck,
                                        contentDescription = stringResource(Res.string.security_signed_verified),
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.StatusGreen,
                                    )
                                }
                                // The conversation's lock claims public-key encryption; this reply did not have it.
                                if (message.channelKeyEncrypted) {
                                    Icon(
                                        imageVector = MeshtasticIcons.LockOpen,
                                        contentDescription =
                                        stringResource(Res.string.security_channel_key_message),
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.StatusYellow,
                                    )
                                }
                                TransportIcon(
                                    transport = message.transportMechanism,
                                    viaMqtt = message.viaMqtt,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (message.hopsAway == 0 && !message.viaMqtt) {
                                    Snr(message.snr)
                                    Rssi(message.rssi)
                                } else {
                                    Icon(
                                        imageVector = MeshtasticIcons.HopCount,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (message.hopsAway >= 0) message.hopsAway.toString() else "?",
                                        style = metadataStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (containsBel) {
                            Text(text = "\uD83D\uDD14")
                        }
                        if (message.pinnedMessage && pinnedMessagesEnabled) {
                            Icon(
                                imageVector = MeshtasticIcons.Keep,
                                contentDescription = stringResource(Res.string.pinned_messages),
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isCompressedMessage && textCompressionEnabled) {
                            Text(text = "\uD83D\uDDDC\uFE0F", style = metadataStyle)
                        }
                        if (message.filtered) {
                            Text(
                                text = stringResource(Res.string.filter_message_label),
                                style = metadataStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (showsTranslation) {
                            Text(
                                text = stringResource(Res.string.message_translated_label),
                                style = metadataStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (message.fromLocal) {
                            MessageStatusLabel(
                                status = message.status ?: MessageStatus.UNKNOWN,
                                text = stringResource(statusString.second),
                                metadataStyle = metadataStyle,
                                isWarning = isDirectImplicitAck || isRetryableFailure || isForgedAck,
                                onStatusClick = onStatusClick,
                            )
                        }
                    }
                }
            }
        }
    }

    ReactionRow(
        modifier =
        Modifier.align(if (message.fromLocal) Alignment.End else Alignment.Start)
            .padding(
                top = 2.dp,
                start = if (!message.fromLocal) 12.dp else 48.dp,
                end = if (message.fromLocal) 12.dp else 48.dp,
            ),
        reactions = if (message.fromLocal) emojis.reversed() else emojis,
        myId = ourNode.user.id,
        canReact = canReact,
        onSendReaction = sendReaction,
        onShowReactions = onShowReactions,
    )
}

/** Drag distance at which a horizontal swipe on a bubble commits to a reply. */
private val REPLY_SWIPE_THRESHOLD = 64.dp

/** How far past the threshold the bubble may still be dragged, so the gesture has some give. */
private const val REPLY_SWIPE_OVERDRAG = 1.5f

/** Reply arrow revealed behind a bubble as it is dragged; [progress] runs 0..1 up to the commit threshold. */
@Composable
private fun ReplySwipeAffordance(progress: Float, modifier: Modifier = Modifier) {
    if (progress <= 0f) return
    Icon(
        imageVector = MeshtasticIcons.Reply,
        contentDescription = null,
        modifier = modifier.padding(horizontal = 14.dp).size(20.dp).alpha(progress),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private enum class ActiveSheet {
    Actions,
    Emoji,
}

internal val MessageStatusColorKey = SemanticsPropertyKey<Color>("MessageStatusColor")

/** Row grouping a received message's mesh diagnostics (signature, signal or hops, transport). */
@Composable
private fun DiagnosticsRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun MessageStatusLabel(
    status: MessageStatus,
    text: String,
    metadataStyle: TextStyle,
    isWarning: Boolean,
    onStatusClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusColor = messageStatusColor(status, isWarning = isWarning)
    Row(
        modifier =
        modifier
            .fillMaxWidth()
            .testTag(MESSAGE_STATUS_LABEL_TEST_TAG)
            .semantics { this[MessageStatusColorKey] = statusColor }
            .clickable(
                onClickLabel = stringResource(Res.string.action_show_message_status),
                role = Role.Button,
                onClick = onStatusClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        MessageStatusIcon(
            status = status,
            modifier = Modifier.size(14.dp),
            tint = statusColor,
            includeContentDescription = false,
        )
        Text(
            text = text,
            modifier = Modifier.weight(1f, fill = false),
            style = metadataStyle,
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun translationRowStateFor(message: Message, translationAvailable: Boolean): TranslationRowState? = when {
    // Toggling a persisted translation is just a DB flag flip — offer it even when
    // the translation engine is no longer available for the current locale.
    message.translatedText != null ->
        if (message.showTranslated) TranslationRowState.ShowOriginal else TranslationRowState.ShowTranslation

    !translationAvailable || message.text.isBlank() -> null

    else -> TranslationRowState.Translate
}

@Composable
private fun OriginalMessageSnippet(
    message: Message,
    ourNode: Node,
    onNavigateToOriginalMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val originalMessage = message.originalMessage
    if (originalMessage != null && originalMessage.packetId != 0) {
        val originalMessageNode = if (originalMessage.fromLocal) ourNode else originalMessage.node
        // Same node-tinted treatment as the bubble (keeps onSurface text AA), but at the emphasized tint so the quoted
        // header still reads as distinct from the bubble body below it.
        val replyContainerColor =
            nodeTintedContainer(Color(originalMessageNode.colors.second), fraction = NODE_TINT_EMPHASIZED)
        val replyContentColor = MaterialTheme.colorScheme.onSurface
        // Rectangle shape — the outer message bubble's Surface clips to its
        // rounded corners, so the reply header inherits the correct top radii
        // automatically and stays square on the bottom where body text follows.
        val viewOriginalLabel = stringResource(Res.string.action_view_original_message)
        Surface(
            modifier =
            modifier
                .fillMaxWidth()
                // clickable makes this its own a11y node, so the bubble's isSensitiveData doesn't reach it
                .clickable(onClickLabel = viewOriginalLabel, role = Role.Button) {
                    onNavigateToOriginalMessage(originalMessage.packetId)
                }
                .semantics { isSensitiveData = true },
            contentColor = replyContentColor,
            color = replyContainerColor,
            shape = RectangleShape,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    MeshtasticIcons.FormatQuote,
                    contentDescription = stringResource(Res.string.reply),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = originalMessageNode.user.short_name,
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = originalMessage.text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal fun findImageUrl(text: String): String? {
    val url = ImageUrlResolver.extractFirstUrl(text) ?: return null
    return ImageUrlResolver.getFastPathImageUrl(url)
}

private data class CollageRow(val images: List<Pair<String, String?>>, val height: Dp)

@Composable
private fun ImageCollage(
    imageUrls: List<Pair<String, String?>>,
    builtInImageViewerEnabled: Boolean,
    onOpenImageViewer: (List<Triple<String, String?, String?>>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val getLocalImageFile = rememberGetLocalImageFile()
    val saveImageLocally = rememberSaveImageLocally()

    val totalCount = imageUrls.size
    val rows: List<CollageRow> =
        remember(imageUrls) {
            when (totalCount) {
                0 -> emptyList()
                1 -> listOf(CollageRow(imageUrls, 220.dp))
                2 -> listOf(CollageRow(imageUrls, 140.dp))
                3 -> listOf(CollageRow(imageUrls.take(1), 130.dp), CollageRow(imageUrls.drop(1), 95.dp))
                4 -> listOf(CollageRow(imageUrls.take(2), 110.dp), CollageRow(imageUrls.drop(2), 110.dp))
                5 -> listOf(CollageRow(imageUrls.take(2), 110.dp), CollageRow(imageUrls.drop(2), 85.dp))
                6 -> listOf(CollageRow(imageUrls.take(3), 95.dp), CollageRow(imageUrls.drop(3), 95.dp))
                else -> imageUrls.chunked(3).map { CollageRow(it, 90.dp) }
            }
        }

    Column(
        modifier = modifier.width(248.dp).clip(RoundedCornerShape(8.dp)),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth().height(row.height),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                for ((raw, resolved) in row.images) {
                    val nonNullResolved = resolved
                    if (nonNullResolved != null) {
                        var localFilePath by
                            remember(nonNullResolved) { mutableStateOf(getLocalImageFile(nonNullResolved)) }
                        SubcomposeAsyncImage(
                            model = localFilePath ?: nonNullResolved,
                            contentDescription = null,
                            modifier =
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).clickable {
                                if (builtInImageViewerEnabled) {
                                    val imageList = imageUrls.mapNotNull { (rawUrl, resUrl) ->
                                        if (resUrl != null) {
                                            Triple(resUrl, getLocalImageFile(resUrl), rawUrl)
                                        } else {
                                            null
                                        }
                                    }
                                    val initialIndex =
                                        imageList.indexOfFirst { it.first == nonNullResolved }.takeIf { it >= 0 }
                                            ?: 0
                                    onOpenImageViewer(imageList, initialIndex)
                                } else {
                                    uriHandler.openUri(raw)
                                }
                            },
                            contentScale = ContentScale.Crop,
                            onSuccess = { state ->
                                localFilePath = saveImageLocally(nonNullResolved, state.result.image)
                            },
                            loading = {
                                Box(
                                    modifier =
                                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            },
                            error = {
                                Column(
                                    modifier =
                                    Modifier.fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { uriHandler.openUri(raw) }
                                        .padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = MeshtasticIcons.Image,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(Res.string.image_loading_error),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            },
                        )
                    } else {
                        Box(
                            modifier =
                            Modifier.weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { uriHandler.openUri(raw) },
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelArtScaleControls(
    canZoomIn: Boolean,
    canZoomOut: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FilledTonalIconButton(
            onClick = onZoomIn,
            enabled = canZoomIn,
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = MeshtasticIcons.Add,
                contentDescription = "+",
                modifier = Modifier.size(16.dp),
            )
        }
        FilledTonalIconButton(
            onClick = onZoomOut,
            enabled = canZoomOut,
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = MeshtasticIcons.Remove,
                contentDescription = "-",
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ForwardedMessageSnippet(
    author: String,
    modifier: Modifier = Modifier,
    onClickAuthor: (() -> Unit)? = null,
) {
    val containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val contentColor = MaterialTheme.colorScheme.onSurface
    Surface(
        modifier =
        modifier
            .fillMaxWidth()
            .then(
                if (onClickAuthor != null) {
                    Modifier.clickable { onClickAuthor() }
                } else {
                    Modifier
                },
            ),
        contentColor = contentColor,
        color = containerColor,
        shape = RectangleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                MeshtasticIcons.Reply,
                contentDescription = stringResource(Res.string.forward),
                modifier = Modifier.size(16.dp).graphicsLayer(scaleX = -1f),
            )
            Text(
                text = stringResource(Res.string.forwarded_from, author),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
