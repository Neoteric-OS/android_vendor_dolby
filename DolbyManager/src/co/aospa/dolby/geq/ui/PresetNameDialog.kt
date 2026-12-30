/*
 * Copyright (C) 2024 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.geq.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import co.aospa.dolby.R
import com.android.settingslib.spa.widget.dialog.getDialogWidth
import com.android.settingslib.spa.widget.editor.SettingsOutlinedTextField

@Composable
fun PresetNameDialog(
    title: String,
    presetName: String = "",
    onPresetNameSet: (String) -> PresetNameValidationError?,
    onDismissDialog: () -> Unit,
) {
    var text by remember { mutableStateOf(presetName) }
    var validationError by remember { mutableStateOf<PresetNameValidationError?>(null) }

    AlertDialog(
        onDismissRequest = onDismissDialog,
        modifier = Modifier.width(getDialogWidth()),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(title) },
        text = {
            SettingsOutlinedTextField(
                value = text,
                label = stringResource(R.string.dolby_geq_preset_name),
                errorMessage = validationError?.toErrorMessage(),
                modifier = Modifier.fillMaxWidth(),
                onTextChange = {
                    text = it
                    validationError = null
                },
            )
        },
        confirmButton = {
            Button(
                enabled = text.isNotBlank(),
                onClick = {
                    val error = onPresetNameSet(text)
                    if (error == null) {
                        onDismissDialog()
                    } else {
                        validationError = error
                    }
                },
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismissDialog) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
