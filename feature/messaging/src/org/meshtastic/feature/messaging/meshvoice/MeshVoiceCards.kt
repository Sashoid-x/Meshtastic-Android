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
@file:Suppress("LongMethod", "LoopWithTooManyJumpStatements")

package org.meshtastic.feature.messaging.meshvoice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.common.util.NumberFormatter
import org.meshtastic.core.model.Message
import org.meshtastic.core.model.MessageStatus
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.mesh_voice_message
import org.meshtastic.core.resources.play
import org.meshtastic.core.resources.stop
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.MusicNote
import org.meshtastic.core.ui.icon.PlayArrow
import org.meshtastic.core.ui.icon.Stop
import org.meshtastic.core.ui.sound.MeshVoiceAudioPlayer
import org.meshtastic.core.ui.sound.MeshVoiceRecorder
import org.meshtastic.proto.PortNum

private const val CARD_CORNER_RADIUS_DP = 12
private const val CARD_MIN_WIDTH_DP = 220
private const val CARD_MAX_WIDTH_DP = 280

/** Renders a decoded MeshVoice voice message card. Playback starts ONLY when the play button is tapped. */
@Suppress("MagicNumber")
@Composable
fun MeshVoiceMessageCard(messageId: String, voice: MeshVoiceCodec.MeshVoiceMessage, modifier: Modifier = Modifier) {
    val playingId by MeshVoiceAudioPlayer.playingId.collectAsState()
    val progress by MeshVoiceAudioPlayer.progress.collectAsState()
    val isPlaying = playingId == messageId

    val durationSec = voice.pcm.size.toFloat() / voice.sampleRate.coerceAtLeast(1)
    val modeLabel = if (voice.mode == MeshVoiceCodec.MODE_1300) "Codec2 1300" else "Codec2 700C"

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
                    text = stringResource(Res.string.mesh_voice_message),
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
                        MeshVoiceAudioPlayer.stop()
                    } else {
                        MeshVoiceAudioPlayer.play(messageId, voice.pcm, voice.sampleRate)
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

/** Aggregated state of a multi-part MeshVoice image/voice transfer computed from the messages in the chat list. */
data class MeshVoiceGroupSummary(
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
    val isComplete: Boolean
        get() = uniquePartsCount >= partCount && assembledStream != null

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeshVoiceGroupSummary) return false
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

data class MeshVoiceIndex(val primaryGroups: Map<Long, MeshVoiceGroupSummary>, val hiddenUuids: Set<Long>)

/**
 * Groups all [MeshVoiceFrame] packets in [messages] by `(fromLocal, user.id, msgId)` so each multi-part MeshVoice voice
 * message renders as a single chat bubble with live send/receive progress.
 */
fun buildMeshVoiceIndex(messages: List<Message>): MeshVoiceIndex {
    data class Key(val fromLocal: Boolean, val senderNum: Int, val msgId: Int)
    data class Entry(val message: Message, val frame: MeshVoiceFrame)

    val grouped = LinkedHashMap<Key, MutableList<Entry>>()
    for (msg in messages) {
        if (msg.portNum != PortNum.PRIVATE_APP.value) continue
        val raw = msg.rawBytes ?: continue
        val frame = MeshVoiceFrameCodec.decodeFrame(raw) ?: continue
        val key = Key(msg.fromLocal, msg.node.num, frame.msgId)
        grouped.getOrPut(key) { mutableListOf() }.add(Entry(msg, frame))
    }

    val primaryGroups = HashMap<Long, MeshVoiceGroupSummary>()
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
        val sentCount = uniqueEntries.count {
            it.message.status == MessageStatus.ENROUTE ||
                it.message.status == MessageStatus.DELIVERED ||
                it.message.status == MessageStatus.SFPP_ROUTING ||
                it.message.status == MessageStatus.SFPP_CONFIRMED
        }
        val deliveredCount = uniqueEntries.count {
            it.message.status == MessageStatus.DELIVERED || it.message.status == MessageStatus.SFPP_CONFIRMED
        }
        val errorCount = uniqueEntries.count { it.message.status == MessageStatus.ERROR }

        primaryGroups[primary.message.uuid] =
            MeshVoiceGroupSummary(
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

    return MeshVoiceIndex(primaryGroups = primaryGroups, hiddenUuids = hiddenUuids)
}

/**
 * Renders a single consolidated chat card for a MeshVoice image or voice transfer, showing either progress (while
 * sending/receiving parts) or the decoded media with a compact part status footer.
 */
@Composable
fun MeshVoiceGroupCard(summary: MeshVoiceGroupSummary, modifier: Modifier = Modifier) {
    val stream = summary.assembledStream
    val voice by
        produceState<MeshVoiceCodec.MeshVoiceMessage?>(initialValue = null, stream) {
            value =
                withContext(Dispatchers.Default) {
                    if (stream != null && MeshVoiceType.typeOf(stream) == MeshVoiceType.VOICE) {
                        MeshVoiceCodec.decodeStream(stream)
                    } else {
                        null
                    }
                }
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
        val voiceValue = voice
        when {
            voiceValue != null -> MeshVoiceMessageCard(messageId = summary.primaryUuid.toString(), voice = voiceValue)

            else -> {
                Column(
                    modifier =
                    Modifier.widthIn(min = CARD_MIN_WIDTH_DP.dp, max = CARD_MAX_WIDTH_DP.dp)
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
 * Recorder & editor dialog for MeshVoice voice messages.
 *
 * 1. Shows a recorder control (like the player) and only starts the microphone once the record button is pressed.
 * 2. Captures 8 kHz mono PCM from the microphone (up to 15 s), with a live timer and a stop button.
 * 3. Lets the user preview the decoded audio, switch bitrate (`700C` / `1300`), trim start/end, see exact packet count,
 *    and send on confirmation.
 */
@Suppress("MagicNumber")
@Composable
fun MeshVoiceRecordDialog(onSendStream: (ByteArray) -> Unit, onDismiss: () -> Unit) {
    val isRecording by MeshVoiceRecorder.isRecording.collectAsState()
    val elapsedMs by MeshVoiceRecorder.elapsedMs.collectAsState()

    var started by remember { mutableStateOf(false) }
    var recordedPcm by remember { mutableStateOf<ShortArray?>(null) }
    var voiceMode by remember { mutableIntStateOf(MeshVoiceCodec.MODE_4K) }
    var trimStart by remember { mutableFloatStateOf(0f) }
    var trimEnd by remember { mutableFloatStateOf(1f) }

    DisposableEffect(Unit) {
        onDispose {
            MeshVoiceAudioPlayer.stop()
            if (MeshVoiceRecorder.isRecording.value) {
                MeshVoiceRecorder.cancel()
            }
        }
    }

    fun cancelRecording() {
        MeshVoiceRecorder.cancel()
        onDismiss()
    }

    val pcm = recordedPcm
    when {
        pcm == null && !started -> {
            // Idle: show a recorder control first, start only on the record button.
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Запись MeshVoice") },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    ) {
                        FilledIconButton(
                            onClick = {
                                val ok = MeshVoiceRecorder.start()
                                if (ok) started = true else onDismiss()
                            },
                            modifier = Modifier.size(72.dp),
                        ) {
                            Icon(
                                imageVector = MeshtasticIcons.MusicNote,
                                contentDescription = "Запись",
                                modifier = Modifier.size(36.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Нажмите, чтобы начать запись",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                },
            )
        }

        pcm == null -> {
            val seconds = (elapsedMs / 1000L).toInt()
            val tenths = ((elapsedMs % 1000L) / 100L).toInt()
            AlertDialog(
                onDismissRequest = ::cancelRecording,
                title = { Text("Запись MeshVoice") },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (isRecording) "Запись… $seconds.$tenths с / 15 с" else "Подготовка микрофона…",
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
                            val captured = MeshVoiceRecorder.stop()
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
                    TextButton(onClick = ::cancelRecording) { Text("Отмена") }
                },
            )
        }

        else -> {
            val startIdx = (trimStart * pcm.size).toInt().coerceIn(0, (pcm.size - 1).coerceAtLeast(0))
            val endIdx = (trimEnd * pcm.size).toInt().coerceIn(startIdx + 1, pcm.size)
            val trimmedPcm = remember(pcm, startIdx, endIdx) { pcm.copyOfRange(startIdx, endIdx) }
            val encoded = remember(trimmedPcm, voiceMode) { MeshVoiceCodec.encodeStream(trimmedPcm, voiceMode) }
            val previewVoice = remember(encoded) { MeshVoiceCodec.decodeStream(encoded) }
            val partCount =
                ((encoded.size + MeshVoiceFrameCodec.MAX_PAYLOAD_BYTES - 1) / MeshVoiceFrameCodec.MAX_PAYLOAD_BYTES)
                    .coerceAtLeast(1)
            val trimDurationSec = trimmedPcm.size.toFloat() / MeshVoiceCodec.SAMPLE_RATE_8K
            val totalDurationSec = pcm.size.toFloat() / MeshVoiceCodec.SAMPLE_RATE_8K

            AlertDialog(
                onDismissRequest = {
                    MeshVoiceAudioPlayer.stop()
                    onDismiss()
                },
                title = { Text("Редактор MeshVoice") },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (previewVoice != null) {
                            MeshVoiceMessageCard(messageId = "mesh-voice-preview", voice = previewVoice)
                        }

                        Text(
                            text =
                            "${NumberFormatter.format(
                                trimDurationSec,
                                1,
                            )} с · ${encoded.size} байт · $partCount сообщ.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = voiceMode == MeshVoiceCodec.MODE_700C,
                                onClick = { voiceMode = MeshVoiceCodec.MODE_700C },
                                label = { Text("700C (700 bps)") },
                            )
                            FilterChip(
                                selected = voiceMode == MeshVoiceCodec.MODE_1300,
                                onClick = { voiceMode = MeshVoiceCodec.MODE_1300 },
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
                            MeshVoiceAudioPlayer.stop()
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
                            MeshVoiceAudioPlayer.stop()
                            onDismiss()
                        },
                    ) {
                        Text("Отмена")
                    }
                },
            )
        }
    }
}
