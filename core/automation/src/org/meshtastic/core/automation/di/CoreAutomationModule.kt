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
package org.meshtastic.core.automation.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import org.meshtastic.core.automation.engine.ActionExecutor
import org.meshtastic.core.automation.engine.AutomationEngine
import org.meshtastic.core.automation.repository.AutomationRepository
import org.meshtastic.core.automation.repository.AutomationRepositoryImpl
import org.meshtastic.core.automation.trigger.TriggerSource
import org.meshtastic.core.database.dao.AutomationDao
import org.meshtastic.core.repository.NodeRepository
import org.meshtastic.core.repository.ServiceRepository

@ContributesTo(AppScope::class)
@BindingContainer
object CoreAutomationModule {

    /** Repository backed by [AutomationDao]. */
    @Provides
    @SingleIn(AppScope::class)
    fun provideAutomationRepository(dao: AutomationDao): AutomationRepository = AutomationRepositoryImpl(dao)

    /** The engine singleton. */
    @Provides
    @SingleIn(AppScope::class)
    fun provideAutomationEngine(
        repository: AutomationRepository,
        triggerSource: TriggerSource,
        actionExecutor: ActionExecutor,
        nodeRepository: NodeRepository,
        serviceRepository: ServiceRepository,
    ): AutomationEngine = AutomationEngine(
        repository = repository,
        triggerSource = triggerSource,
        actionExecutor = actionExecutor,
        nodeRepository = nodeRepository,
        serviceRepository = serviceRepository,
    )
}
