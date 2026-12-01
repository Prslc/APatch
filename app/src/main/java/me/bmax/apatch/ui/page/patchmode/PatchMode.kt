package me.bmax.apatch.ui.page.patchmode

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.bmax.apatch.R
import me.bmax.apatch.ui.LocalUiMode
import me.bmax.apatch.ui.UiMode
import me.bmax.apatch.ui.component.dialog.ota.OtaDialogs
import me.bmax.apatch.ui.component.dialog.ota.OtaPatchProgress
import me.bmax.apatch.ui.component.dialog.ota.rememberOtaUrlForm

sealed class InstallMethod {
    data class SelectFile(@param:StringRes override val label: Int = R.string.mode_select_page_select_file) :
        InstallMethod()

    data object ExtractOtaUrl : InstallMethod() {
        override val label = R.string.mode_select_page_ota_url
    }

    data object DirectInstall : InstallMethod() {
        override val label = R.string.mode_select_page_patch_and_install
    }

    data object DirectInstallToInactiveSlot : InstallMethod() {
        override val label = R.string.mode_select_page_install_inactive_slot
    }

    abstract val label: Int
}

@Composable
fun PatchMode(viewModel: PatchModeViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val otaLog by viewModel.otaLog.collectAsStateWithLifecycle()
    val otaUrlForm = rememberOtaUrlForm()
    var pendingOtaUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        pendingOtaUrl?.let { url ->
            pendingOtaUrl = null
            viewModel.startOtaDirectPatch(url)
        }
    }

    fun requestOtaPatch(url: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val missing = listOf(
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ).filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                pendingOtaUrl = url
                storagePermissionLauncher.launch(missing.toTypedArray())
                return
            }
        }
        viewModel.startOtaDirectPatch(url)
    }

    val onOpenOtaUrl = {
        if (pendingOtaUrl == null && !state.otaPatch.visible) otaUrlForm.open()
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> PatchModeMiuix(viewModel, state, onOpenOtaUrl)
        UiMode.Material -> PatchModeMaterial(viewModel, state, onOpenOtaUrl)
    }

    OtaDialogs(
        form = otaUrlForm,
        progress = state.otaPatch.toDialogProgress(),
        log = otaLog,
        onSubmit = ::requestOtaPatch,
        onCancel = viewModel::cancelOtaDirectPatch,
        onDismissProgress = viewModel::dismissOtaDirectPatch,
    )
}

private fun OtaDirectPatchState.toDialogProgress(): OtaPatchProgress? {
    if (!visible) return null
    return OtaPatchProgress(
        phase = when {
            isExtracting -> OtaPatchProgress.Phase.Extracting
            isPatching -> OtaPatchProgress.Phase.Patching
            else -> OtaPatchProgress.Phase.Finished
        },
        progress = progress,
        statusText = statusText,
        error = error,
    )
}
