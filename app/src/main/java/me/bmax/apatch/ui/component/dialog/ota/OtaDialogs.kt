package me.bmax.apatch.ui.component.dialog.ota

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filter
import me.bmax.apatch.R
import me.bmax.apatch.ui.LocalUiMode
import me.bmax.apatch.ui.UiMode

@Composable
internal fun OtaDialogs(
    form: OtaUrlForm,
    progress: OtaPatchProgress?,
    log: String,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    onDismissProgress: () -> Unit,
) {
    when {
        progress != null -> OtaPatchProgressDialog(progress, log, onCancel, onDismissProgress)
        form.isOpen -> OtaUrlDialog(form) { form.submit(onSubmit) }
    }
}

@Composable
private fun OtaUrlDialog(form: OtaUrlForm, onSubmit: () -> Unit) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> OtaUrlDialogMiuix(form, onSubmit)
        UiMode.Material -> OtaUrlDialogMaterial(form, onSubmit)
    }
}

@Composable
private fun OtaPatchProgressDialog(
    state: OtaPatchProgress,
    log: String,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> OtaPatchProgressDialogMiuix(state, log, onCancel, onDismiss)
        UiMode.Material -> OtaPatchProgressDialogMaterial(state, log, onCancel, onDismiss)
    }
}

@Composable
internal fun rememberOtaUrlForm(): OtaUrlForm {
    val draft = rememberSaveable { mutableStateOf<String?>(null) }
    val error = rememberSaveable { mutableStateOf(false) }
    return remember(draft, error) { OtaUrlForm(draft, error) }
}

@Stable
internal class OtaUrlForm(
    private val draft: MutableState<String?>,
    private val error: MutableState<Boolean>,
) {
    val isOpen: Boolean get() = draft.value != null
    val value: String get() = draft.value.orEmpty()
    val showError: Boolean get() = error.value

    fun open() = edit("")

    fun edit(value: String) {
        draft.value = value
        error.value = false
    }

    fun dismiss() {
        draft.value = null
        error.value = false
    }

    fun submit(onSubmit: (String) -> Unit) {
        val url = draft.value?.trim() ?: return
        val hasHttpScheme = url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
        if (!hasHttpScheme || url.length <= 10 || url.any { it.isWhitespace() }) {
            error.value = true
            return
        }
        dismiss()
        onSubmit(url)
    }
}

@Immutable
internal data class OtaPatchProgress(
    val phase: Phase,
    val progress: Float?,
    val statusText: String,
    val error: String,
) {
    enum class Phase(@param:StringRes @get:StringRes val actionLabel: Int) {
        Extracting(android.R.string.cancel),
        Patching(R.string.patch_patching),
        Finished(android.R.string.ok),
    }

    @get:StringRes
    val title: Int
        get() = when {
            error.isNotEmpty() -> R.string.patch_error_title
            phase == Phase.Finished -> R.string.patch_ota_done
            phase == Phase.Patching -> R.string.patch_patching
            else -> R.string.patch_ota_extracting
        }

    val canDismiss: Boolean get() = phase == Phase.Finished

    fun action(onCancel: () -> Unit, onDismiss: () -> Unit): (() -> Unit)? = when (phase) {
        Phase.Extracting -> onCancel
        Phase.Patching -> null
        Phase.Finished -> onDismiss
    }
}

@Composable
internal fun rememberOtaLogScrollState(): ScrollState {
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.maxValue }
            .filter { it != Int.MAX_VALUE }
            .collect { scrollState.scrollTo(it) }
    }
    return scrollState
}
