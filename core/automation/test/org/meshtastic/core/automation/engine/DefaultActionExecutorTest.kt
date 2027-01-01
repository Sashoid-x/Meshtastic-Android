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
package org.meshtastic.core.automation.engine

import kotlinx.coroutines.test.runTest
import okio.ByteString
import org.meshtastic.core.automation.model.AutomationAction
import org.meshtastic.core.repository.usecase.SendMessageOutcome
import org.meshtastic.core.repository.usecase.SendMessageUseCase
import org.meshtastic.core.testing.node.FakeNodeRepository
import org.meshtastic.core.testing.platform.FakeBuildConfigProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DefaultActionExecutorTest {

    private val sentMessages = mutableListOf<SentMessageRecord>()

    private val fakeSendMessageUseCase =
        object : SendMessageUseCase {
            override suspend fun invoke(
                text: String,
                contactKey: String,
                replyId: Int?,
                dataType: Int,
                bytes: ByteString?,
                isAutomation: Boolean,
            ): SendMessageOutcome {
                sentMessages += SentMessageRecord(text, contactKey, replyId, dataType, bytes, isAutomation)
                return SendMessageOutcome.Queued(12345)
            }

            override suspend fun resend(uuid: Long, contactKey: String): SendMessageOutcome = SendMessageOutcome.Refused
        }

    private val fakeNotificationManager = org.meshtastic.core.testing.platform.FakeMeshNotificationManager()

    private val fakeNodeRepository = FakeNodeRepository()
    private val fakeBuildConfigProvider = FakeBuildConfigProvider()

    private fun createExecutor(
        messagingController: org.meshtastic.core.repository.MessagingController = fakeMessagingController,
        audioSpeaker: AutomationAudioSpeaker = fakeAudioSpeaker,
    ): DefaultActionExecutor = DefaultActionExecutor(
        sendMessageUseCase = fakeSendMessageUseCase,
        notificationManager = fakeNotificationManager,
        messagingController = messagingController,
        audioSpeaker = audioSpeaker,
        nodeRepository = fakeNodeRepository,
        buildConfigProvider = fakeBuildConfigProvider,
    )

    private val playedAlarms = mutableListOf<Pair<String, Int>>()
    private val fakeAudioSpeaker =
        object : AutomationAudioSpeaker {
            override fun playAlarm(alarmType: String, durationSeconds: Int) {
                playedAlarms += alarmType to durationSeconds
            }

            override fun playSound(soundId: String) = Unit

            override fun speakText(text: String, speechRate: Float) = Unit

            override fun vibrate(pattern: String, durationMs: Long) = Unit

            override fun copyToClipboard(text: String) = Unit
        }

    @Test
    fun `dry-run returns descriptive strings without performing side-effects`() = runTest {
        val executor = createExecutor()
        val event = TriggerEvent(nodeId = 42, nodeName = "Repeater Alpha")

        val sendMsgPreview =
            executor.execute(
                AutomationAction.SendMessage("Status check from {node_name}", channelIndex = 0),
                event,
                dryRun = true,
            )
        assertTrue(sendMsgPreview?.contains("Would send message to channel 0") == true)
        assertTrue(sendMsgPreview?.contains("Status check from Repeater Alpha") == true)

        val alarmPreview =
            executor.execute(
                AutomationAction.PlayAlarm(alarmType = "siren", durationSeconds = 10),
                event,
                dryRun = true,
            )
        assertTrue(alarmPreview?.contains("Would play alarm (siren, 10s)") == true)

        val notifyPreview =
            executor.execute(
                AutomationAction.ShowNotification(title = "Alert", body = "Battery {battery_level}%"),
                event,
                dryRun = true,
            )
        assertTrue(notifyPreview?.contains("Would show notification") == true)

        val gpioPreview =
            executor.execute(
                AutomationAction.RemoteGpio(destNodeId = 12345, pin = 4, state = true),
                event,
                dryRun = true,
            )
        assertTrue(gpioPreview?.contains("Would set GPIO pin 4 on node 12345") == true)

        // Verify no side-effects were invoked
        assertEquals(true, sentMessages.isEmpty())
        assertEquals(true, playedAlarms.isEmpty())
    }

    @Test
    fun `executing SendMessage invokes SendMessageUseCase with resolved template`() = runTest {
        val executor = createExecutor()
        val event = TriggerEvent(nodeId = 999, nodeName = "Sensor-1", batteryLevel = 85)

        executor.execute(
            AutomationAction.SendMessage(text = "Node {node_name} battery: {battery_level}%", channelIndex = 1),
            event,
            dryRun = false,
        )

        assertEquals(1, sentMessages.size)
        val sent = sentMessages.first()
        assertEquals("Node Sensor-1 battery: 85%", sent.text)
        assertTrue("1" in sent.contactKey) // Channel 1
    }

    @Test
    fun `audio speaker failures propagate as ActionExecutionException`() = runTest {
        val failingSpeaker =
            object : AutomationAudioSpeaker {
                override fun playAlarm(alarmType: String, durationSeconds: Int): Unit =
                    throw ActionExecutionException("alarm failed")

                override fun playSound(soundId: String): Unit = throw ActionExecutionException("sound failed")

                override fun speakText(text: String, speechRate: Float): Unit =
                    throw ActionExecutionException("speech failed")

                override fun vibrate(pattern: String, durationMs: Long): Unit =
                    throw ActionExecutionException("vibrate failed")

                override fun copyToClipboard(text: String): Unit = throw ActionExecutionException("clipboard failed")
            }
        val executor = createExecutor(audioSpeaker = failingSpeaker)
        val event = TriggerEvent(nodeId = 1)

        assertFailsWith<ActionExecutionException> {
            executor.execute(AutomationAction.PlayAlarm("siren", 5), event, dryRun = false)
        }
        assertFailsWith<ActionExecutionException> {
            executor.execute(AutomationAction.PlaySound("beep"), event, dryRun = false)
        }
        assertFailsWith<ActionExecutionException> {
            executor.execute(AutomationAction.SpeakText("Hello"), event, dryRun = false)
        }
    }

    private val sentReactions = mutableListOf<SentReactionRecord>()
    private val sentPackets = mutableListOf<org.meshtastic.core.model.DataPacket>()
    private val fakeMessagingController =
        object : org.meshtastic.core.repository.MessagingController {
            override suspend fun sendMessage(packet: org.meshtastic.core.model.DataPacket) {
                sentPackets += packet
            }

            override suspend fun sendReaction(emoji: String, replyId: Int, contactKey: String, isAutomation: Boolean) {
                sentReactions += SentReactionRecord(emoji, replyId, contactKey, isAutomation)
            }

            override suspend fun importContact(contact: org.meshtastic.proto.SharedContact) = Unit

            override suspend fun sendSharedContact(nodeNum: Int): Boolean = true

            override fun newRemoteShellSessionId(): Int? = null

            override suspend fun sendRemoteShell(destNum: Int, frame: org.meshtastic.proto.RemoteShell) = Unit
        }

    @Test
    fun `audio speaker executes alarm when present`() = runTest {
        val executor = createExecutor(audioSpeaker = fakeAudioSpeaker)
        val event = TriggerEvent(nodeId = 1)

        executor.execute(AutomationAction.PlayAlarm("siren", 7), event, dryRun = false)

        assertEquals(1, playedAlarms.size)
        assertEquals(("siren" to 7), playedAlarms.first())
    }

    @Test
    fun `SendReaction fails if replyId is 0 or absent`() = runTest {
        val executor = createExecutor(messagingController = fakeMessagingController)
        val event = TriggerEvent(nodeId = 1, packetId = 0)

        assertFailsWith<ActionExecutionException> {
            executor.execute(AutomationAction.SendReaction(emoji = "👍"), event, dryRun = false)
        }
    }

    @Test
    fun `SendReaction sends to channel contactKey when replyId is present`() = runTest {
        val executor = createExecutor(messagingController = fakeMessagingController)
        val event = TriggerEvent(nodeId = 1, packetId = 42, contactKey = "0^all")

        executor.execute(AutomationAction.SendReaction(emoji = "👍"), event, dryRun = false)

        assertEquals(1, sentReactions.size)
        assertEquals(
            SentReactionRecord(emoji = "👍", replyId = 42, contactKey = "0^all", isAutomation = true),
            sentReactions.first(),
        )
    }

    @Test
    fun `SendReaction routes to destNodeId if specified in action`() = runTest {
        val executor = createExecutor(messagingController = fakeMessagingController)
        val event = TriggerEvent(nodeId = 1, packetId = 99, contactKey = "0^all")

        executor.execute(AutomationAction.SendReaction(emoji = "🔥", destNodeId = 0x1234), event, dryRun = false)

        assertEquals(1, sentReactions.size)
        assertEquals(
            SentReactionRecord(emoji = "🔥", replyId = 99, contactKey = "0!00001234", isAutomation = true),
            sentReactions.first(),
        )
    }

    @Test
    fun `SendReaction resolves template variables in emoji`() = runTest {
        val executor = createExecutor(messagingController = fakeMessagingController)
        val event = TriggerEvent(nodeId = 1, packetId = 100, contactKey = "0^all", hops = 2)

        executor.execute(AutomationAction.SendReaction(emoji = "{HOP_REACTION}"), event, dryRun = false)

        assertEquals(1, sentReactions.size)
        assertEquals(
            SentReactionRecord(emoji = "2️⃣", replyId = 100, contactKey = "0^all", isAutomation = true),
            sentReactions.first(),
        )
    }

    @Test
    fun `automation queries and position broadcasts set is_automation bitfield`() = runTest {
        val executor = createExecutor(messagingController = fakeMessagingController)
        val event = TriggerEvent(nodeId = 1, latitude = 37.7749, longitude = -122.4194)

        executor.execute(AutomationAction.RequestPosition(destNodeId = 0x1234), event, dryRun = false)
        executor.execute(AutomationAction.RequestTelemetry(destNodeId = 0x1234), event, dryRun = false)
        executor.execute(AutomationAction.SendTraceroute(destNodeId = 0x1234), event, dryRun = false)
        executor.execute(AutomationAction.BroadcastLocation(destNodeId = null), event, dryRun = false)

        assertEquals(4, sentPackets.size)
        sentPackets.forEach { packet ->
            assertEquals(org.meshtastic.core.model.DataPacket.BITFIELD_IS_AUTOMATION, packet.bitfield)
        }
    }

    private data class SentMessageRecord(
        val text: String,
        val contactKey: String,
        val replyId: Int?,
        val dataType: Int,
        val bytes: ByteString?,
        val isAutomation: Boolean = false,
    )

    private data class SentReactionRecord(
        val emoji: String,
        val replyId: Int,
        val contactKey: String,
        val isAutomation: Boolean = false,
    )
}
