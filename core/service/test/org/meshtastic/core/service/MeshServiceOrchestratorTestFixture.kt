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
package org.meshtastic.core.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.meshtastic.core.automation.engine.ActionExecutor
import org.meshtastic.core.automation.engine.AutomationEngine
import org.meshtastic.core.automation.engine.TriggerEvent
import org.meshtastic.core.automation.model.AutomationAction
import org.meshtastic.core.automation.model.AutomationLog
import org.meshtastic.core.automation.model.AutomationRule
import org.meshtastic.core.automation.model.AutomationTrigger
import org.meshtastic.core.automation.repository.AutomationRepository
import org.meshtastic.core.automation.trigger.TriggerSource
import org.meshtastic.core.di.CoroutineDispatchers
import org.meshtastic.core.meshbridge.MeshBridgeIntegration
import org.meshtastic.core.meshbridge.MeshBridgeServerManager
import org.meshtastic.core.repository.RadioSessionContext
import org.meshtastic.core.testing.database.FakeDatabaseManager
import org.meshtastic.core.testing.message.FakeMessagingController
import org.meshtastic.core.testing.network.FakeTakServerIntegration
import org.meshtastic.core.testing.node.FakeNodeManager
import org.meshtastic.core.testing.node.FakeNodeRepository
import org.meshtastic.core.testing.platform.FakeMeshNotificationManager
import org.meshtastic.core.testing.prefs.FakeMeshBridgePrefs
import org.meshtastic.core.testing.prefs.FakeTakPrefs
import org.meshtastic.core.testing.radio.FakeMeshConnectionManager
import org.meshtastic.core.testing.radio.FakeRadioInterfaceService
import org.meshtastic.core.testing.radio.FakeServiceRepository

abstract class MeshServiceOrchestratorTestFixture {

    internal companion object {
        const val DEFAULT_ADDRESS = "x:AA:BB:CC:DD:EE:FF"
    }

    // connect() only counts, as the stub it replaces did; sessions are driven through setActiveSession.
    internal val radioInterfaceService = FakeRadioInterfaceService().apply { connectAdmitsSession = false }
    internal val serviceRepository = FakeServiceRepository()
    internal val nodeManager = FakeNodeManager()

    internal val serviceNotifications = FakeMeshNotificationManager()
    internal val takServerIntegration = FakeTakServerIntegration()
    internal val takPrefs = FakeTakPrefs()
    internal val databaseManager = FakeDatabaseManager()
    internal val connectionManager = FakeMeshConnectionManager()
    internal val meshBridgePrefs = FakeMeshBridgePrefs()
    internal val meshBridgeManager = FakeMeshBridgeServerManager()
    internal val meshBridgeIntegration =
        MeshBridgeIntegration(
            meshBridgeServerManager = meshBridgeManager,
            messagingController = FakeMessagingController(),
            serviceRepository = serviceRepository,
            meshBridgePrefs = meshBridgePrefs,
            nodeRepository = FakeNodeRepository(),
        )

    /**
     * The device-switch serialization the tests run explicit-switch steps through; a startup that ignores it cannot
     * claim to be gated by it.
     */
    internal val deviceSwitchMutexHolder = DeviceSwitchMutex()
    internal val deviceSwitchMutex = deviceSwitchMutexHolder.mutex

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val testDispatcher = UnconfinedTestDispatcher()

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val dispatchers =
        CoroutineDispatchers(io = testDispatcher, main = testDispatcher, default = testDispatcher)

    internal val automationEngine =
        AutomationEngine(
            repository =
            object : AutomationRepository {
                override fun observeRules(): Flow<List<AutomationRule>> = emptyFlow()

                override fun observeEnabledRules(): Flow<List<AutomationRule>> = emptyFlow()

                override suspend fun getRule(id: String): AutomationRule? = null

                override suspend fun saveRule(rule: AutomationRule) = Unit

                override suspend fun deleteRule(id: String) = Unit

                override suspend fun setEnabled(id: String, enabled: Boolean) = Unit

                override suspend fun recordFire(id: String, timestamp: Long) = Unit

                override fun observeLogs(ruleId: String, limit: Int): Flow<List<AutomationLog>> = emptyFlow()

                override suspend fun addLog(log: AutomationLog) = Unit
            },
            triggerSource =
            object : TriggerSource {
                override fun flowFor(trigger: AutomationTrigger): Flow<TriggerEvent> = emptyFlow()
            },
            actionExecutor =
            object : ActionExecutor {
                override suspend fun execute(action: AutomationAction, event: TriggerEvent, dryRun: Boolean): String =
                    ""
            },
        )

    /** Stubs the shared flow dependencies used by every test and returns an orchestrator. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun createOrchestrator(
        // A valid default address lets every start() proceed through the new
        // wait-for-valid-address -> DB switch -> connect ordering without per-test boilerplate.
        // Tests that need a different initial address (or no address) override it explicitly.
        deviceAddress: String = DEFAULT_ADDRESS,
        takRunningFlow: MutableStateFlow<Boolean> = MutableStateFlow(false),
        // Granted by default so every pre-existing test keeps reaching connect(); DEFAULT_ADDRESS is BLE
        // anyway, but the cold-start ordering test deliberately uses a TCP address.
        localNetworkAccess: LocalNetworkAccess = LocalNetworkAccess { true },
    ): MeshServiceOrchestrator {
        radioInterfaceService.setDeviceAddress(deviceAddress)
        radioInterfaceService.setActiveSession(RadioSessionContext(0L, deviceAddress))
        takServerIntegration.isRunning = takRunningFlow

        return MeshServiceOrchestrator(
            radioInterfaceService = radioInterfaceService,
            serviceStateWriter = serviceRepository,
            nodeManager = nodeManager,
            serviceNotifications = serviceNotifications,
            takServerIntegration = takServerIntegration,
            takPrefs = takPrefs,
            meshBridgeManager = meshBridgeManager,
            meshBridgeIntegration = meshBridgeIntegration,
            meshBridgePrefs = meshBridgePrefs,
            databaseManager = databaseManager,
            connectionManager = connectionManager,
            dispatchers = dispatchers,
            localNetworkAccess = localNetworkAccess,
            lastBleNodeRecorder = {},
            automationEngine = automationEngine,
            deviceSwitchLock = deviceSwitchMutexHolder,
        )
    }

    internal class FakeMeshBridgeServerManager : MeshBridgeServerManager {
        override val isSupported: Boolean = true
        override val isRunning: StateFlow<Boolean> = MutableStateFlow(false)
        override val isStarting: StateFlow<Boolean> = MutableStateFlow(false)
        override val connectionCount: StateFlow<Int> = MutableStateFlow(0)
        override val hasError: StateFlow<Boolean> = MutableStateFlow(false)
        override val inboundPayloads: SharedFlow<ByteArray> = MutableSharedFlow()

        override fun start(scope: CoroutineScope) {}

        override fun stop() {}

        override suspend fun broadcastToClients(from: Int, to: Int, payload: ByteArray) {}

        override suspend fun sendRawFrameToClients(frame: ByteArray) {}

        override var onClientConnected: (() -> Unit)? = null
    }
}
