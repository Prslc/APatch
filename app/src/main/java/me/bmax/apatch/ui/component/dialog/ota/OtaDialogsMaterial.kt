package me.bmax.apatch.ui.component.dialog.ota

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import me.bmax.apatch.R

@Composable
internal fun OtaUrlDialogMaterial(form: OtaUrlForm, onSubmit: () -> Unit) {
    AlertDialog(
        onDismissRequest = form::dismiss,
        title = { Text(stringResource(R.string.patch_ota_dialog_title)) },
        text = {
            TextField(
                value = form.value,
                onValueChange = form::edit,
                label = { Text(stringResource(R.string.patch_ota_url_label)) },
                placeholder = { Text(stringResource(R.string.patch_ota_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                singleLine = true,
                isError = form.showError,
                supportingText = if (form.showError) {
                    { Text(stringResource(R.string.patch_ota_url_invalid)) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        dismissButton = {
            TextButton(onClick = form::dismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit) {
                Text(stringResource(R.string.patch_ota_extract_action))
            }
        },
    )
}

@Composable
internal fun OtaPatchProgressDialogMaterial(
    state: OtaPatchProgress,
    log: String,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scrollState = rememberOtaLogScrollState()
    val action = state.action(onCancel, onDismiss)

    AlertDialog(
        onDismissRequest = { if (state.canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = state.canDismiss,
            dismissOnClickOutside = state.canDismiss,
        ),
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!state.canDismiss) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                Text(
                    text = stringResource(state.title),
                    color = if (state.error.isNotEmpty()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.phase == OtaPatchProgress.Phase.Extracting) {
                    state.progress?.let { progress ->
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (state.statusText.isNotBlank()) {
                        Text(state.statusText, fontFamily = FontFamily.Monospace)
                    }
                }
                if (state.error.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(state.error, modifier = Modifier.padding(12.dp))
                    }
                }
                if (log.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 260.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        SelectionContainer {
                            Text(
                                text = log,
                                modifier = Modifier.verticalScroll(scrollState).padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { action?.invoke() }, enabled = action != null) {
                Text(stringResource(state.phase.actionLabel))
            }
        },
    )
}
