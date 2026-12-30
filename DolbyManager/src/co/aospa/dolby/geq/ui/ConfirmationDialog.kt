/*
 * Copyright (C) 2024 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.geq.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.settingslib.spa.widget.dialog.AlertDialogButton
import com.android.settingslib.spa.widget.dialog.SettingsAlertDialogContent

@Composable
fun ConfirmationDialog(
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SettingsAlertDialogContent(
            title = null,
            icon = null,
            text = { Text(text) },
            confirmButton = AlertDialogButton(
                text = stringResource(android.R.string.ok),
                onClick = {
                    onConfirm()
                    onDismiss()
                },
            ),
            dismissButton = AlertDialogButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
            ),
        )
    }
}
