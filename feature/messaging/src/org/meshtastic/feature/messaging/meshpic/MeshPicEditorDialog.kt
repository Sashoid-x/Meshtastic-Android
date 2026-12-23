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

package org.meshtastic.feature.messaging.meshpic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.meshtastic.core.model.Message
import org.meshtastic.core.model.MessageStatus
import org.meshtastic.core.ui.util.MeshPicRawImage
import org.meshtastic.proto.PortNum
import kotlin.math.roundToInt

private const val CARD_CORNER_RADIUS_DP = 12
private const val CARD_MIN_WIDTH_DP = 220
private const val CARD_MAX_WIDTH_DP = 280
private const val IMAGE_BASE_WIDTH_DP = 220
private const val IMAGE_MIN_WIDTH_DP = 140
private const val PIXEL_OVERLAP_PX = 0.5f

/** Renders a decoded MeshPic v3 image. */
@Composable
fun MeshPicImageCard(image: MeshPicCodec.MeshPicImage, modifier: Modifier = Modifier) {
    val aspect = image.width.toFloat() / image.height.toFloat().coerceAtLeast(1f)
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
            val cellW = size.width / image.width
            val cellH = size.height / image.height
            for (y in 0 until image.height) {
                for (x in 0 until image.width) {
                    val colorInt = image.argb[y * image.width + x]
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

/**
 * Interactive mini-editor for **MeshPic v3**:
 * - Live preview of how the recipient will see the image.
 * - Palette selector (`AUTO`, `AUTO16`, `AUTO8`, `MONO1`, `GRAY16`, `VGA16`, `PICO16`, `SEPIA16`, `GRAY8`, `RGB8`,
 *   `RETRO8`, `SEPIA8`).
 * - Mode selector (`Авто` / `Чётко` / `Фото`).
 * - Max packets slider (`1..8` packets, <= 200 bytes each).
 */
@Suppress("MagicNumber")
@Composable
fun MeshPicEditorDialog(rawImage: MeshPicRawImage, onSendPackets: (List<ByteArray>) -> Unit, onDismiss: () -> Unit) {
    var maxPackets by remember { mutableIntStateOf(4) }
    var paletteName by remember { mutableStateOf("AUTO") }
    var mode by remember { mutableStateOf(MeshPicCodec.Mode.AUTO) }

    val encoded by
        produceState<MeshPicCodec.EncodedResult?>(initialValue = null, rawImage, maxPackets, paletteName, mode) {
            value =
                withContext(Dispatchers.Default) {
                    MeshPicCodec.encode(
                        argb = rawImage.argb,
                        width = rawImage.width,
                        height = rawImage.height,
                        paletteName = paletteName,
                        maxPackets = maxPackets,
                        mode = mode,
                    )
                }
        }
    val preview by
        produceState<MeshPicCodec.MeshPicImage?>(initialValue = null, encoded) {
            value = withContext(Dispatchers.Default) { encoded?.let { MeshPicCodec.decodeStream(it.stream) } }
        }
    val totalBytes = remember(encoded) { encoded?.packets?.sumOf { it.size } ?: 0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("MeshPic") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (preview != null && encoded != null) {
                    val previewImage = preview
                    val enc = encoded
                    if (previewImage != null && enc != null) {
                        MeshPicImageCard(image = previewImage)
                        Text(
                            text =
                            "${enc.encW}×${enc.encH} · ${enc.modeName} · ${enc.paletteName} · " +
                                "$totalBytes байт · ${enc.packets.size}/$maxPackets пак.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Пакеты: до $maxPackets (≤ ${maxPackets * MeshPicPackets.PAYLOAD_CAP} байт)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = maxPackets.toFloat(),
                        onValueChange = { maxPackets = it.roundToInt().coerceIn(1, MeshPicPackets.MAX_PACKETS) },
                        valueRange = 1f..MeshPicPackets.MAX_PACKETS.toFloat(),
                        steps = MeshPicPackets.MAX_PACKETS - 2,
                    )
                }

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = "Режим", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MeshPicCodec.Mode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                label = { Text(m.label) },
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = "Палитра", style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MeshPicPalettes.ALL_NAMES.forEach { pal ->
                            FilterChip(
                                selected = paletteName == pal,
                                onClick = { paletteName = pal },
                                label = { Text(pal) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = encoded != null,
                onClick = {
                    encoded?.let { onSendPackets(it.packets) }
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

/** Aggregated state of a MeshPic v3 transfer grouped across chat messages. */
data class MeshPicGroupSummary(
    val primaryUuid: Long,
    val streamId: Int,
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
        if (other !is MeshPicGroupSummary) return false
        return primaryUuid == other.primaryUuid &&
            streamId == other.streamId &&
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
        result = 31 * result + streamId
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

data class MeshPicIndex(val primaryGroups: Map<Long, MeshPicGroupSummary>, val hiddenUuids: Set<Long>)

/**
 * Groups MeshPic v3 packets in [messages]. Incoming (`!fromLocal`) groups are hidden completely until ALL packets
 * arrive. Outgoing (`fromLocal`) groups show ONE bubble with live send/delivery progress.
 */
fun buildMeshPicIndex(messages: List<Message>): MeshPicIndex {
    data class Key(val fromLocal: Boolean, val senderNum: Int, val streamId: Int)
    data class Entry(val message: Message, val header: MeshPicPackets.PacketHeader, val bytes: ByteArray)

    val grouped = LinkedHashMap<Key, MutableList<Entry>>()
    for (msg in messages) {
        if (msg.portNum != PortNum.PRIVATE_APP.value) continue
        val raw = msg.rawBytes ?: continue
        val hdr = MeshPicPackets.parseHeader(raw) ?: continue
        val key = Key(msg.fromLocal, msg.node.num, hdr.streamId)
        grouped.getOrPut(key) { mutableListOf() }.add(Entry(msg, hdr, raw))
    }

    val primaryGroups = HashMap<Long, MeshPicGroupSummary>()
    val hiddenUuids = HashSet<Long>()

    for ((_, entries) in grouped) {
        val byPart = LinkedHashMap<Int, Entry>()
        for (entry in entries) {
            byPart.putIfAbsent(entry.header.index, entry)
        }
        val partCount = entries.first().header.total
        val isFromLocal = entries.first().message.fromLocal

        val assembled =
            if (byPart.size >= partCount) {
                MeshPicPackets.reassemblePackets(entries.map { it.bytes })
            } else {
                null
            }

        // Hide incomplete incoming MeshPic messages completely.
        if (!isFromLocal && assembled == null) {
            for (entry in entries) {
                hiddenUuids.add(entry.message.uuid)
            }
            continue
        }

        val primary = byPart[0] ?: entries.minByOrNull { it.header.index } ?: entries.first()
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
            MeshPicGroupSummary(
                primaryUuid = primary.message.uuid,
                streamId = primary.header.streamId,
                partCount = partCount,
                uniquePartsCount = byPart.size,
                sentCount = sentCount,
                deliveredCount = deliveredCount,
                errorCount = errorCount,
                fromLocal = isFromLocal,
                assembledStream = assembled,
            )
    }

    return MeshPicIndex(primaryGroups = primaryGroups, hiddenUuids = hiddenUuids)
}

/** Single chat bubble card for a MeshPic v3 image with optional sender delivery status footer. */
@Composable
fun MeshPicGroupCard(summary: MeshPicGroupSummary, modifier: Modifier = Modifier) {
    val image by
        produceState<MeshPicCodec.MeshPicImage?>(initialValue = null, summary.assembledStream) {
            value = withContext(Dispatchers.Default) { summary.assembledStream?.let { MeshPicCodec.decodeStream(it) } }
        }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val imageValue = image
        if (imageValue != null) {
            MeshPicImageCard(image = imageValue)
        } else {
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
                    text = "MeshPic",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                LinearProgressIndicator(
                    progress = { (summary.sentCount.toFloat() / summary.partCount.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                )
            }
        }
        if (summary.fromLocal) {
            val base = "Отправлено: ${summary.sentCount}/${summary.partCount}"
            val ack = " · Доставлено: ${summary.deliveredCount}/${summary.partCount}"
            val err = if (summary.errorCount > 0) " · Ошибок: ${summary.errorCount}" else ""
            Text(
                text = base + ack + err,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
