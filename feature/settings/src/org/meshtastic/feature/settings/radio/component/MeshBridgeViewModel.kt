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
package org.meshtastic.feature.settings.radio.component

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.meshtastic.core.meshbridge.MeshBridgeServerManager
import org.meshtastic.core.repository.MeshBridgePrefs
import org.meshtastic.core.repository.RadioConfigRepository
import org.meshtastic.proto.ChannelSet

@ViewModelKey(MeshBridgeViewModel::class)
@ContributesIntoMap(AppScope::class)
@Inject
class MeshBridgeViewModel(
    private val meshBridgePrefs: MeshBridgePrefs,
    private val meshBridgeManager: MeshBridgeServerManager,
    radioConfigRepository: RadioConfigRepository,
) : ViewModel() {
    val isMeshBridgeEnabled: StateFlow<Boolean> = meshBridgePrefs.isMeshBridgeEnabled
    val meshBridgeChannel: StateFlow<Int> = meshBridgePrefs.meshBridgeChannel
    val isSupported: Boolean
        get() = meshBridgeManager.isSupported

    val isRunning: StateFlow<Boolean> = meshBridgeManager.isRunning
    val isStarting: StateFlow<Boolean> = meshBridgeManager.isStarting
    val connectionCount: StateFlow<Int> = meshBridgeManager.connectionCount
    val hasError: StateFlow<Boolean> = meshBridgeManager.hasError
    val channelSetFlow: Flow<ChannelSet> = radioConfigRepository.channelSetFlow

    fun setMeshBridgeEnabled(enabled: Boolean) {
        meshBridgePrefs.setMeshBridgeEnabled(enabled)
    }

    fun setMeshBridgeChannel(channel: Int) {
        meshBridgePrefs.setMeshBridgeChannel(channel)
    }
}
