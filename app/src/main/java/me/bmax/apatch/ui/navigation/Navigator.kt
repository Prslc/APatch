package me.bmax.apatch.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavHostController
import kotlinx.coroutines.flow.MutableSharedFlow
import me.bmax.apatch.ui.page.patch.PatchMode

val LocalNavigator = staticCompositionLocalOf<Navigator> {
    error("NavController not provided")
}

@Stable
class Navigator(val navController: NavHostController) {
    private val intentEvents = MutableSharedFlow<Intent>(extraBufferCapacity = 64)

    fun onNewIntent(intent: Intent) {
        intentEvents.tryEmit(intent)
    }

    @Composable
    fun HandleGlobalIntents() {
        LaunchedEffect(Unit) {
            intentEvents.collect { intent ->
                performNavigation(intent)
            }
        }
    }

    private fun performNavigation(intent: Intent) {
        val type = intent.getStringExtra("shortcut_type")

        val uri: Uri? = intent.data
            ?: if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra("uris", Uri::class.java)?.firstOrNull()
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>("uris")?.firstOrNull()
            }

        when {
            type == "module_action" -> {
                val moduleId = intent.getStringExtra("module_id") ?: return
                navigateToExecuteAction(moduleId)
            }

            uri != null -> {
                navController.navigate(InstallPreviewRoute(uri.toString()))
            }

            else -> {}
        }

        // clean
        intent.data = null
        intent.removeExtra("shortcut_type")
        intent.removeExtra("uris")
    }

    private var _switchToTabHandler: ((Int) -> Unit)? = null

    fun bindPager(handler: (Int) -> Unit) {
        this._switchToTabHandler = handler
    }

    fun switchToTab(index: Int) {
        _switchToTabHandler?.invoke(index)
    }

    fun navigateToModeSelect() = navController.navigate(ModeSelectRoute)
    fun navigateToAbout() = navController.navigate(AboutRoute)
    fun navigateToTheme() = navController.navigate(ThemeRoute)

    fun navigateToOnline(kpmOnly: Boolean) {
        navController.navigate(OnlineRoute(kpmOnly)) {
            launchSingleTop = true
        }
    }

    fun navigateToPatches(mode: PatchMode, uri: Uri? = null) {
        navController.navigate(PatchesRoute(mode, uri?.toString()))
    }

    fun navigateToExecuteAction(moduleId: String) {
        navController.navigate(
            TerminalRoute(
                taskType = TERMINAL_TASK_TYPE.ACTION,
                targetId = moduleId,
                moduleType = MODULE_TYPE.APM
            )
        ) {
            launchSingleTop = true
        }
    }

    fun navigateToInstall(uri: Uri, type: MODULE_TYPE = MODULE_TYPE.APM) {
        navController.navigate(
            TerminalRoute(
                taskType = TERMINAL_TASK_TYPE.INSTALL,
                targetId = uri.toString(),
                moduleType = type
            )
        ) {
            launchSingleTop = true
        }
    }

    fun navigateToInstall(uris: List<Uri>, type: MODULE_TYPE = MODULE_TYPE.APM) {
        val firstUri = uris.firstOrNull() ?: return
        if (uris.size == 1) {
            navigateToInstall(firstUri, type)
            return
        }
        navController.navigate(
            TerminalRoute(
                taskType = TERMINAL_TASK_TYPE.INSTALL,
                targetId = firstUri.toString(),
                moduleType = type,
                targetIds = uris.map(Uri::toString)
            )
        ) { launchSingleTop = true }
    }

    fun popBackStack() = navController.popBackStack()
}
