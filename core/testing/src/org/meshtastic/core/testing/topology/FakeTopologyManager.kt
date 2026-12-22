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
package org.meshtastic.core.testing.topology

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.meshtastic.core.database.entity.TopologyEdge
import org.meshtastic.core.model.TopologySource
import org.meshtastic.core.repository.TopologyManager
import org.meshtastic.proto.MeshPacket

/** No-op [TopologyManager] for tests that need the dependency but do not exercise topology tracking. */
@Suppress("EmptyFunctionBlock")
class FakeTopologyManager : TopologyManager {
    override val allEdgesFlow: Flow<List<TopologyEdge>> = emptyFlow()
    override val activeMqttNodesCount: Flow<Int> = emptyFlow()
    override val isMqttActive: StateFlow<Boolean> = MutableStateFlow(false)

    override fun getActiveMqttNodesCount(periodStart: Long): Flow<Int> = emptyFlow()

    override fun processPacket(packet: MeshPacket, source: TopologySource, gatewayId: String?) {}

    override suspend fun clearAllEdges() {}
}
