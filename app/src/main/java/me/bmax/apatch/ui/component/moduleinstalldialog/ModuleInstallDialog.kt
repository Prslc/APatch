package me.bmax.apatch.ui.component.moduleinstalldialog

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.bmax.apatch.ui.LocalUiMode
import me.bmax.apatch.ui.component.dialog.rememberLoadingDialog
import me.bmax.apatch.ui.UiMode
import me.bmax.apatch.util.InstallPreview
import me.bmax.apatch.util.ModuleParser

@Composable
fun ModuleInstallDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (Uri) -> Unit
) {
    val context = LocalContext.current
    val loadingDialog = rememberLoadingDialog()

    var previewData by remember(uri) { mutableStateOf<InstallPreview?>(null) }
    var moduleIcon by remember(uri) { mutableStateOf<android.graphics.Bitmap?>(null) }

    LaunchedEffect(uri) {
        val preview = loadingDialog.withLoading {
            withContext(Dispatchers.IO) {
                ModuleParser.getModuleInstallPreview(context, uri)
            }
        }

        moduleIcon = withContext(Dispatchers.Default) {
            preview.icon?.let(::decodePreviewIcon)
        }
        previewData = preview
    }

    previewData?.let { data ->
        when (LocalUiMode.current) {
            UiMode.Miuix -> ModuleInstallDialogMiuix(
                data = data,
                moduleIcon = moduleIcon,
                onDismiss = onDismiss,
                onConfirm = { onConfirm(uri) }
            )
            UiMode.Material -> ModuleInstallDialogMaterial(
                data = data,
                moduleIcon = moduleIcon,
                onDismiss = onDismiss,
                onConfirm = { onConfirm(uri) }
            )
        }
    }
}

private fun decodePreviewIcon(bytes: ByteArray): android.graphics.Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    return try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        val maxDimension = maxOf(options.outWidth, options.outHeight)
        var sampleSize = 1
        while (maxDimension / sampleSize > 512) sampleSize *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sampleSize
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    } catch (_: IllegalArgumentException) {
        null
    }
}
