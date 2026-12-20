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
package org.meshtastic.feature.messaging.zxmedia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.common.util.NumberFormatter
import org.meshtastic.core.model.Message
import org.meshtastic.core.model.MessageStatus
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.play
import org.meshtastic.core.resources.stop
import org.meshtastic.core.resources.zx_voice_message
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.MusicNote
import org.meshtastic.core.ui.icon.PlayArrow
import org.meshtastic.core.ui.icon.Stop
import org.meshtastic.core.ui.sound.ZxVoiceAudioPlayer
import org.meshtastic.core.ui.sound.ZxVoiceRecorder
import org.meshtastic.core.ui.util.ZxRawImage
import org.meshtastic.proto.PortNum
import kotlin.math.roundToInt

private const val CARD_CORNER_RADIUS_DP = 12
private const val CARD_MIN_WIDTH_DP = 220
private const val CARD_MAX_WIDTH_DP = 280
private const val IMAGE_BASE_WIDTH_DP = 220
private const val IMAGE_MIN_WIDTH_DP = 140
private const val PIXEL_OVERLAP_PX = 0.5f

/** Renders a decoded MeshVoice image immediately upon receipt inside the chat bubble. */
@Composable
fun ZxImageMessageCard(picture: ZxImageCodec.ZxPicture, modifier: Modifier = Modifier) {
    val aspect = picture.width.toFloat() / picture.height.toFloat().coerceAtLeast(1f)
    val width =
        if (aspect >= 1f) {
            IMAGE_BASE_WIDTH_DP.dp
        } else {
            (IMAGE_BASE_WIDTH_DP.dp * aspect).coerceAtLeast(IMAGE_MIN_WIDTH_DP.dp)
        }
    val height = width / aspect

    Box(
        modifier = modifier.size(width = width, height = height).clip(RoundedCornerShape(8.dp)).background(Color.Black),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / picture.width
            val cellH = size.height / picture.height
            for (y in 0 until picture.height) {
                for (x in 0 until picture.width) {
                    val colorInt = picture.argb[y * picture.width + x]
                    drawRect(
                        color = Color(colorInt),
                        topLeft = Offset(x * cellW, y * cellH),
                        size = Size(cellW + PIXEL_OVERLAP_PX, cellH + PIXEL_OVERLAP_PX),
                    )
                }
            }
        }
    }
}

/** Renders a decoded MeshVoice voice message card. Playback starts ONLY when the play button is tapped. */
@Suppress("MagicNumber")
@Composable
fun ZxVoiceMessageCard(messageId: String, voice: ZxVoiceCodec.ZxVoiceMessage, modifier: Modifier = Modifier) {
    val playingId by ZxVoiceAudioPlayer.playingId.collectAsState()
    val progress by ZxVoiceAudioPlayer.progress.collectAsState()
    val isPlaying = playingId == messageId

    val durationSec = voice.pcm.size.toFloat() / voice.sampleRate.coerceAtLeast(1)
    val modeLabel = if (voice.mode == ZxVoiceCodec.MODE_1300) "Codec2 1300" else "Codec2 700C"

    Column(
        modifier =
        modifier
            .widthIn(min = CARD_MIN_WIDTH_DP.dp, max = CARD_MAX_WIDTH_DP.dp)
            .clip(RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp),
            )
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                Modifier.size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MeshtasticIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.zx_voice_message),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${NumberFormatter.format(durationSec, 1)} s · $modeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            FilledIconButton(
                onClick = {
                    if (isPlaying) {
                        ZxVoiceAudioPlayer.stop()
                    } else {
                        ZxVoiceAudioPlayer.play(messageId, voice.pcm, voice.sampleRate)
                    }
                },
                modifier = Modifier.size(36.dp),
                colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = if (isPlaying) MeshtasticIcons.Stop else MeshtasticIcons.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) Res.string.stop else Res.string.play),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (isPlaying) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            )
        }
    }
}

/**
 * Aggregated state of a multi-part MeshVoice image/voice transfer computed from the messages in the chat list.
 */
data class ZxMediaGroupSummary(
    val primaryUuid: Long,
    val msgId: Int,
    val partCount: Int,
    val uniquePartsCount: Int,
    val sentCount: Int,
    val deliveredCount: Int,
    val errorCount: Int,
    val fromLocal: Boolean,
    val assembledStream: ByteArray?,
) {
    val isComplete: Boolean get() = uniquePartsCount >= partCount && assembledStream != null

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ZxMediaGroupSummary) return false
        return primaryUuid == other.primaryUuid &&
            msgId == other.msgId &&
            partCount == other.partCount &&
            uniquePartsCount == other.uniquePartsCount &&
            sentCount == other.sentCount &&
            deliveredCount == other.deliveredCount &&
            errorCount == other.errorCount &&
            fromLocal == other.fromLocal &&
            (assembledStream?.contentEquals(other.assembledStream) ?: (other.assembledStream == null))
    }

    override fun hashCode(): Int {
        var result = primaryUuid.hashCode()
        result = 31 * result + msgId
        result = 31 * result + partCount
        result = 31 * result + uniquePartsCount
        result = 31 * result + sentCount
        result = 31 * result + deliveredCount
        result = 31 * result + errorCount
        result = 31 * result + fromLocal.hashCode()
        result = 31 * result + (assembledStream?.contentHashCode() ?: 0)
        return result
    }
}

data class ZxMediaIndex(
    val primaryGroups: Map<Long, ZxMediaGroupSummary>,
    val hiddenUuids: Set<Long>,
)

/**
 * Groups all [ZxFrame] packets in [messages] by `(fromLocal, user.id, msgId)` so each multi-part MeshVoice image or voice
 * message renders as a single chat bubble with live send/receive progress.
 */
fun buildZxMediaIndex(messages: List<Message>): ZxMediaIndex {
    data class Key(val fromLocal: Boolean, val senderNum: Int, val msgId: Int)
    data class Entry(val message: Message, val frame: ZxFrame)

    val grouped = LinkedHashMap<Key, MutableList<Entry>>()
    for (msg in messages) {
        if (msg.portNum != PortNum.PRIVATE_APP.value) continue
        val raw = msg.rawBytes ?: continue
        val frame = ZxFrameCodec.decodeFrame(raw) ?: continue
        val key = Key(msg.fromLocal, msg.node.num, frame.msgId)
        grouped.getOrPut(key) { mutableListOf() }.add(Entry(msg, frame))
    }

    val primaryGroups = HashMap<Long, ZxMediaGroupSummary>()
    val hiddenUuids = HashSet<Long>()

    for ((_, entries) in grouped) {
        val byPart = LinkedHashMap<Int, Entry>()
        for (entry in entries) {
            byPart.putIfAbsent(entry.frame.partIndex, entry)
        }
        val partCount = entries.first().frame.partCount
        val isFromLocal = entries.first().message.fromLocal
        val assembled =
            if (byPart.size >= partCount) {
                val totalSize = (0 until partCount).sumOf { byPart[it]?.frame?.payload?.size ?: 0 }
                val out = ByteArray(totalSize)
                var offset = 0
                var ok = true
                for (i in 0 until partCount) {
                    val part = byPart[i]
                    if (part == null) {
                        ok = false
                        break
                    }
                    part.frame.payload.copyInto(out, destinationOffset = offset)
                    offset += part.frame.payload.size
                }
                if (ok) out else null
            } else {
                null
            }

        // Hide incomplete incoming MeshVoice messages completely until all parts arrive.
        if (!isFromLocal && assembled == null) {
            for (entry in entries) {
                hiddenUuids.add(entry.message.uuid)
            }
            continue
        }

        val primary = byPart[0] ?: entries.minByOrNull { it.frame.partIndex } ?: entries.first()
        for (entry in entries) {
            if (entry.message.uuid != primary.message.uuid) {
                hiddenUuids.add(entry.message.uuid)
            }
        }

        val uniqueEntries = byPart.values
        val sentCount =
            uniqueEntries.count {
                it.message.status == MessageStatus.ENROUTE ||
                    it.message.status == MessageStatus.DELIVERED ||
                    it.message.status == MessageStatus.SFPP_ROUTING ||
                    it.message.status == MessageStatus.SFPP_CONFIRMED
            }
        val deliveredCount =
            uniqueEntries.count {
                it.message.status == MessageStatus.DELIVERED ||
                    it.message.status == MessageStatus.SFPP_CONFIRMED
            }
        val errorCount = uniqueEntries.count { it.message.status == MessageStatus.ERROR }

        primaryGroups[primary.message.uuid] =
            ZxMediaGroupSummary(
                primaryUuid = primary.message.uuid,
                msgId = primary.frame.msgId,
                partCount = partCount,
                uniquePartsCount = byPart.size,
                sentCount = sentCount,
                deliveredCount = deliveredCount,
                errorCount = errorCount,
                fromLocal = primary.message.fromLocal,
                assembledStream = assembled,
            )
    }

    return ZxMediaIndex(primaryGroups = primaryGroups, hiddenUuids = hiddenUuids)
}

/**
 * Renders a single consolidated chat card for a MeshVoice image or voice transfer, showing either progress (while
 * sending/receiving parts) or the decoded media with a compact part status footer.
 */
@Composable
fun ZxMediaGroupCard(summary: ZxMediaGroupSummary, modifier: Modifier = Modifier) {
    val stream = summary.assembledStream
    val mediaType = stream?.let { ZxMediaType.typeOf(it) }
    val picture =
        remember(stream) {
            if (stream != null && mediaType == ZxMediaType.IMAGE) ZxImageCodec.decodeStream(stream) else null
        }
    val voice =
        remember(stream) {
            if (stream != null && mediaType == ZxMediaType.VOICE) ZxVoiceCodec.decodeStream(stream) else null
        }

    val statusText =
        if (summary.fromLocal) {
            val base = "Отправлено: ${summary.sentCount}/${summary.partCount}"
            val ack = " · Доставлено: ${summary.deliveredCount}/${summary.partCount}"
            val err = if (summary.errorCount > 0) " · Ошибок: ${summary.errorCount}" else ""
            base + ack + err
        } else {
            "Получено: ${summary.uniquePartsCount}/${summary.partCount}"
        }

    val progress =
        if (summary.fromLocal) {
            summary.sentCount.toFloat() / summary.partCount.coerceAtLeast(1)
        } else {
            summary.uniquePartsCount.toFloat() / summary.partCount.coerceAtLeast(1)
        }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            picture != null -> ZxImageMessageCard(picture = picture)
            voice != null -> ZxVoiceMessageCard(messageId = summary.primaryUuid.toString(), voice = voice)
            else -> {
                Column(
                    modifier =
                    Modifier
                        .widthIn(min = CARD_MIN_WIDTH_DP.dp, max = CARD_MAX_WIDTH_DP.dp)
                        .clip(RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp),
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (summary.fromLocal) "MeshVoice" else "Загрузка MeshVoice…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    )
                }
            }
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Interactive editor dialog for MeshVoice images: lets the user choose packet budget (number of 200-byte messages) and
 * color/grayscale mode, shows a live preview of how the recipient will see the image, and sends only on confirmation.
 */
@Suppress("MagicNumber")
@Composable
fun ZxImageEditorDialog(
    rawImage: ZxRawImage,
    onSendStream: (ByteArray) -> Unit,
    onDismiss: () -> Unit,
) {
    var packetBudget by remember { mutableIntStateOf(4) }
    var useColor by remember { mutableStateOf(true) }

    val maxBytes = packetBudget * ZxFrameCodec.MAX_PAYLOAD_BYTES
    val encoded =
        remember(rawImage, packetBudget, useColor) {
            ZxImageCodec.fitToBudget(
                argb = rawImage.argb,
                width = rawImage.width,
                height = rawImage.height,
                maxBytes = maxBytes,
                color = useColor,
            )
        }
    val preview = remember(encoded) { ZxImageCodec.decodeStream(encoded) }
    val actualParts =
        ((encoded.size + ZxFrameCodec.MAX_PAYLOAD_BYTES - 1) / ZxFrameCodec.MAX_PAYLOAD_BYTES).coerceAtLeast(1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Редактор MeshPic") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (preview != null) {
                    ZxImageMessageCard(picture = preview)
                    Text(
                        text =
                        "${preview.width}×${preview.height} · q=${preview.quality} · " +
                            "${encoded.size} / $maxBytes байт · $actualParts/$packetBudget сообщ.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Пакетов: $packetBudget (до $maxBytes байт)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = packetBudget.toFloat(),
                        onValueChange = { packetBudget = it.roundToInt().coerceIn(1, 12) },
                        valueRange = 1f..12f,
                        steps = 10,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = "Цветное изображение", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useColor, onCheckedChange = { useColor = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSendStream(encoded)
                    onDismiss()
                },
            ) {
                Text("Отправить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

/**
 * Two-step recorder & editor dialog for MeshVoice voice messages:
 * 1. Captures 8 kHz mono PCM from the microphone (up to 15 s).
 * 2. Lets the user preview the decoded audio, switch bitrate (`4 kHz` / `8 kHz`), trim start/end, see exact packet
 *    count, and send on confirmation.
 */
@Suppress("MagicNumber")
@Composable
fun ZxVoiceRecordDialog(onSendStream: (ByteArray) -> Unit, onDismiss: () -> Unit) {
    val isRecording by ZxVoiceRecorder.isRecording.collectAsState()
    val elapsedMs by ZxVoiceRecorder.elapsedMs.collectAsState()

    var recordedPcm by remember { mutableStateOf<ShortArray?>(null) }
    var voiceMode by remember { mutableIntStateOf(ZxVoiceCodec.MODE_4K) }
    var trimStart by remember { mutableFloatStateOf(0f) }
    var trimEnd by remember { mutableFloatStateOf(1f) }

    DisposableEffect(Unit) {
        val started = ZxVoiceRecorder.start()
        if (!started) {
            onDismiss()
        }
        onDispose {
            ZxVoiceAudioPlayer.stop()
            if (ZxVoiceRecorder.isRecording.value) {
                ZxVoiceRecorder.cancel()
            }
        }
    }

    val pcm = recordedPcm
    if (pcm == null) {
        val seconds = (elapsedMs / 1000L).toInt()
        val tenths = ((elapsedMs % 1000L) / 100L).toInt()
        AlertDialog(
            onDismissRequest = {
                ZxVoiceRecorder.cancel()
                onDismiss()
            },
            title = { Text("Запись MeshVoice") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isRecording) "Запись… $seconds.${tenths} с / 15 с" else "Подготовка микрофона…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (elapsedMs / 15_000f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = isRecording,
                    onClick = {
                        val captured = ZxVoiceRecorder.stop()
                        if (captured != null && captured.isNotEmpty()) {
                            recordedPcm = captured
                        } else {
                            onDismiss()
                        }
                    },
                ) {
                    Text("Стоп")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        ZxVoiceRecorder.cancel()
                        onDismiss()
                    },
                ) {
                    Text("Отмена")
                }
            },
        )
    } else {
        val startIdx = (trimStart * pcm.size).toInt().coerceIn(0, (pcm.size - 1).coerceAtLeast(0))
        val endIdx = (trimEnd * pcm.size).toInt().coerceIn(startIdx + 1, pcm.size)
        val trimmedPcm = remember(pcm, startIdx, endIdx) { pcm.copyOfRange(startIdx, endIdx) }
        val encoded = remember(trimmedPcm, voiceMode) { ZxVoiceCodec.encodeStream(trimmedPcm, voiceMode) }
        val previewVoice = remember(encoded) { ZxVoiceCodec.decodeStream(encoded) }
        val partCount =
            ((encoded.size + ZxFrameCodec.MAX_PAYLOAD_BYTES - 1) / ZxFrameCodec.MAX_PAYLOAD_BYTES).coerceAtLeast(1)
        val trimDurationSec = trimmedPcm.size.toFloat() / ZxVoiceCodec.SAMPLE_RATE_8K
        val totalDurationSec = pcm.size.toFloat() / ZxVoiceCodec.SAMPLE_RATE_8K

        AlertDialog(
            onDismissRequest = {
                ZxVoiceAudioPlayer.stop()
                onDismiss()
            },
            title = { Text("Редактор MeshVoice") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (previewVoice != null) {
                        ZxVoiceMessageCard(messageId = "zx-voice-preview", voice = previewVoice)
                    }

                    Text(
                        text =
                        "${NumberFormatter.format(trimDurationSec, 1)} с · ${encoded.size} байт · $partCount сообщ.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = voiceMode == ZxVoiceCodec.MODE_700C,
                            onClick = { voiceMode = ZxVoiceCodec.MODE_700C },
                            label = { Text("700C (700 bps)") },
                        )
                        FilterChip(
                            selected = voiceMode == ZxVoiceCodec.MODE_1300,
                            onClick = { voiceMode = ZxVoiceCodec.MODE_1300 },
                            label = { Text("1300 (1300 bps)") },
                        )
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text =
                            "Обрезка: ${NumberFormatter.format(trimStart * totalDurationSec, 1)}–" +
                                "${NumberFormatter.format(trimEnd * totalDurationSec, 1)} с",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        RangeSlider(
                            value = trimStart..trimEnd,
                            onValueChange = { range ->
                                trimStart = range.start.coerceIn(0f, 0.95f)
                                trimEnd = range.endInclusive.coerceIn((trimStart + 0.05f).coerceAtMost(1f), 1f)
                            },
                            valueRange = 0f..1f,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        ZxVoiceAudioPlayer.stop()
                        onSendStream(encoded)
                        onDismiss()
                    },
                ) {
                    Text("Отправить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        ZxVoiceAudioPlayer.stop()
                        onDismiss()
                    },
                ) {
                    Text("Отмена")
                }
            },
        )
    }
}
