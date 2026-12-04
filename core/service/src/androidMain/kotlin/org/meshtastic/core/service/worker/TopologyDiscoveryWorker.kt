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
package org.meshtastic.core.service.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CancellationException
import org.meshtastic.core.common.util.nowMillis
import org.meshtastic.core.repository.NodeRepository
import org.meshtastic.core.repository.RadioController
import org.meshtastic.core.repository.TopologyManager
import org.meshtastic.core.repository.UiPrefs
import org.meshtastic.sdk.ConnectionState

/**
 * Background worker that performs periodic topology discovery when the app is in "Local Radio" mode.
 *
 * If Auto-Topology Discovery is enabled and MQTT is inactive, this worker selects the top active nodes that have not
 * recently been tracerouted and initiates a quiet [RouteDiscovery] request to each.
 */
@AssistedInject
class TopologyDiscoveryWorker(
    appContext: Context,
    @Assisted params: WorkerParameters,
    private val uiPrefs: UiPrefs,
    private val topologyManager: TopologyManager,
    private val nodeRepository: NodeRepository,
    private val radioController: RadioController,
) : CoroutineWorker(appContext, params) {

    @WorkerKey(TopologyDiscoveryWorker::class)
    @ContributesIntoMap(AppScope::class, binding = binding<MetroWorkerFactory.WorkerInstanceFactory<*>>())
    @AssistedFactory
    interface Factory : MetroWorkerFactory.WorkerInstanceFactory<TopologyDiscoveryWorker>

    private val logger = Logger.withTag(WORK_NAME)

    @Suppress("TooGenericExceptionCaught", "MagicNumber")
    override suspend fun doWork(): Result = try {
        // 1. Check user preference (must be explicitly enabled)
        if (!uiPrefs.autoTopologyDiscoveryEnabled.value) {
            logger.d { "Auto-topology discovery is disabled; skipping." }
            Result.success()
        } else if (topologyManager.isMqttActive.value) {
            // 2. Automatically pause if MQTT is active
            logger.i { "MQTT is active; pausing auto-topology discovery over LoRa airtime." }
            Result.success()
        } else if (radioController.connectionState.value !is ConnectionState.Connected) {
            // 3. Radio not currently connected
            logger.d { "Radio is not connected; will retry." }
            Result.retry()
        } else {
            // 4. Select top active candidate nodes not recently tracerouted
            val now = nowMillis
            val ourNodeNum = nodeRepository.ourNodeInfo.value?.num ?: 0
            val candidates =
                nodeRepository.nodeDBbyNum.value.values
                    .filter {
                        it.num != 0 &&
                            it.num != ourNodeNum &&
                            !it.isIgnored &&
                            it.lastHeard > 0 &&
                            !isRecentlyTraced(it.num, now)
                    }
                    .sortedByDescending { it.lastHeard }
                    .take(DISCOVERY_CANDIDATE_LIMIT)

            if (candidates.isEmpty()) {
                logger.d { "No eligible candidate nodes for topology discovery (or all recently traced)." }
            } else {
                logger.i { "Starting auto-topology discovery for ${candidates.size} nodes." }
                for (node in candidates) {
                    logger.d { "Sending RouteDiscovery request to node 0x${node.num.toString(16)}" }
                    radioController.requestTraceroute(destNum = node.num)
                    recordTraced(node.num, nowMillis)
                }
            }

            val intervalMinutes = uiPrefs.autoTopologyDiscoveryIntervalMinutes.value
            if (intervalMinutes < 15 && uiPrefs.autoTopologyDiscoveryEnabled.value) {
                val nextRequest =
                    androidx.work
                        .OneTimeWorkRequestBuilder<TopologyDiscoveryWorker>()
                        .setInitialDelay(intervalMinutes.toLong(), java.util.concurrent.TimeUnit.MINUTES)
                        .build()
                androidx.work.WorkManager.getInstance(applicationContext)
                    .enqueueUniqueWork(
                        WORK_NAME,
                        androidx.work.ExistingWorkPolicy.REPLACE,
                        nextRequest,
                    )
            }
            Result.success()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(e) { "Failed to run TopologyDiscoveryWorker" }
        Result.failure()
    }

    @Suppress("MagicNumber")
    companion object {
        const val WORK_NAME = "topology_discovery_worker"
        const val DISCOVERY_CANDIDATE_LIMIT = 1
        const val RECENT_TRACE_COOLDOWN_MS = 24 * 60 * 60 * 1000L // 24 hours

        private val lastTracedTimestamps = mutableMapOf<Int, Long>()

        fun recordTraced(nodeNum: Int, timestamp: Long) {
            lastTracedTimestamps[nodeNum] = timestamp
        }

        fun isRecentlyTraced(nodeNum: Int, now: Long, cooldownMs: Long = RECENT_TRACE_COOLDOWN_MS): Boolean {
            val last = lastTracedTimestamps[nodeNum] ?: return false
            return (now - last) < cooldownMs
        }

        fun clearTraceHistory() {
            lastTracedTimestamps.clear()
        }

        fun schedule(context: Context, enabled: Boolean, intervalMinutes: Int) {
            val workManager = androidx.work.WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val minutes = intervalMinutes.coerceIn(10, 60)
            if (minutes < 15) {
                val request =
                    androidx.work
                        .OneTimeWorkRequestBuilder<TopologyDiscoveryWorker>()
                        .setInitialDelay(minutes.toLong(), java.util.concurrent.TimeUnit.MINUTES)
                        .build()
                workManager.enqueueUniqueWork(
                    WORK_NAME,
                    androidx.work.ExistingWorkPolicy.REPLACE,
                    request,
                )
            } else {
                val request =
                    androidx.work
                        .PeriodicWorkRequestBuilder<TopologyDiscoveryWorker>(
                            minutes.toLong(),
                            java.util.concurrent.TimeUnit.MINUTES,
                        )
                        .build()
                workManager.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    androidx.work.ExistingPeriodicWorkPolicy.UPDATE,
                    request,
                )
            }
        }
    }
}
