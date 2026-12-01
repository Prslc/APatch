package me.bmax.apatch.ui.component.dialog.ota

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.bmax.apatch.R
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
internal fun OtaUrlDialogMiuix(form: OtaUrlForm, onSubmit: () -> Unit) {
    WindowDialog(
        show = true,
        title = stringResource(R.string.patch_ota_dialog_title),
        onDismissRequest = form::dismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextField(
                    value = form.value,
                    onValueChange = form::edit,
                    label = stringResource(R.string.patch_ota_url_label),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (form.showError) {
                    Text(
                        text = stringResource(R.string.patch_ota_url_invalid),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = form::dismiss,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(R.string.patch_ota_extract_action),
                    onClick = onSubmit,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

@Composable
internal fun OtaPatchProgressDialogMiuix(
    state: OtaPatchProgress,
    log: String,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scrollState = rememberOtaLogScrollState()
    val title = stringResource(state.title)
    val action = state.action(onCancel, onDismiss)

    WindowDialog(
        show = true,
        title = title,
        onDismissRequest = { if (state.canDismiss) onDismiss() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!state.canDismiss) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InfiniteProgressIndicator()
                    Text(
                        text = state.statusText.ifBlank { title },
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                state.progress?.let { progress ->
                    LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
                }
            }
            if (state.error.isNotEmpty()) {
                Text(
                    text = state.error,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            if (log.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 260.dp)) {
                    SelectionContainer {
                        Text(
                            text = log,
                            modifier = Modifier.verticalScroll(scrollState).padding(10.dp).fillMaxWidth(),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }
            TextButton(
                text = stringResource(state.phase.actionLabel),
                onClick = { action?.invoke() },
                enabled = action != null,
                modifier = Modifier.fillMaxWidth(),
                colors = if (state.canDismiss) {
                    ButtonDefaults.textButtonColorsPrimary()
                } else {
                    ButtonDefaults.textButtonColors()
                },
            )
        }
    }
}
