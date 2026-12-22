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
package org.meshtastic.core.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.meshtastic.core.model.AppUpdateCheckState
import org.meshtastic.core.ui.qr.ScannedQrCodeDialog
import org.meshtastic.core.ui.share.SharedContactImportDialog
import org.meshtastic.core.ui.viewmodel.UIViewModel
import org.meshtastic.sdk.ConnectionState

/**
 * Shared composable that renders [SharedContactImportDialog] while connected, [ScannedQrCodeDialog] whenever a request
 * is pending (setting it aside while disconnected until the radio connects rather than discarding the import), and
 * [AppUpdateDialog] when an update is available.
 *
 * This eliminates identical boilerplate from Android `MainScreen` and Desktop `DesktopMainScreen`.
 */
@Composable
fun SharedDialogs(uiViewModel: UIViewModel) {
    val connectionState by uiViewModel.connectionState.collectAsStateWithLifecycle()
    val sharedContactRequested by uiViewModel.sharedContactRequested.collectAsStateWithLifecycle()
    val requestChannelSet by uiViewModel.requestChannelSet.collectAsStateWithLifecycle()
    val requestChannelId by uiViewModel.requestChannelId.collectAsStateWithLifecycle()
    val showAppUpdateDialog by uiViewModel.showAppUpdateDialog.collectAsStateWithLifecycle()
    val appUpdateState by uiViewModel.appUpdateState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    if (showAppUpdateDialog && appUpdateState is AppUpdateCheckState.UpdateAvailable) {
        val info = (appUpdateState as AppUpdateCheckState.UpdateAvailable).info
        AppUpdateDialog(
            info = info,
            onDismiss = { uiViewModel.dismissUpdateDialog() },
            onDownload = {
                uriHandler.openUri(info.releaseUrl)
                uiViewModel.dismissUpdateDialog()
            },
            onSkip = { uiViewModel.skipUpdate(info.versionName) },
        )
    }

    val connected = connectionState == ConnectionState.Connected
    if (connected) {
        sharedContactRequested?.let {
            SharedContactImportDialog(sharedContact = it, onDismiss = { uiViewModel.clearSharedContactRequested() })
        }
    }

    requestChannelSet?.let { newChannelSet ->
        var setAside by rememberSaveable(requestChannelId) { mutableStateOf(false) }
        if (connected || !setAside) {
            ScannedQrCodeDialog(
                newChannelSet,
                onDismiss = { if (connected) uiViewModel.clearRequestChannelUrl() else setAside = true },
                connected = connected,
            )
        }
    }
}
