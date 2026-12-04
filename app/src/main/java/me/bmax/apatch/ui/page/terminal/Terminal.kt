package me.bmax.apatch.ui.page.terminal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.bmax.apatch.ui.LocalUiMode
import me.bmax.apatch.ui.UiMode
import me.bmax.apatch.ui.navigation.MODULE_TYPE
import me.bmax.apatch.ui.navigation.TERMINAL_TASK_TYPE

@Composable
fun TerminalScreen(
    taskType: TERMINAL_TASK_TYPE,
    targetId: String,
    moduleType: MODULE_TYPE,
    targetIds: List<String> = emptyList(),
    onBack: () -> Unit,
    viewModel: TerminalViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(viewModel, taskType, targetId, moduleType, targetIds) {
        viewModel.executeTask(taskType, targetId, moduleType, targetIds)
    }
    LaunchedEffect(state.isFinished, state.isSuccess, taskType) {
        if (!viewModel.wasRestored && state.isFinished && state.isSuccess && taskType == TERMINAL_TASK_TYPE.ACTION) {
            currentOnBack()
        }
    }
    when (LocalUiMode.current) {
        UiMode.Miuix -> TerminalScreenMiuix(taskType, onBack, viewModel)
        UiMode.Material -> TerminalScreenMaterial(taskType, onBack, viewModel)
    }
    if (state.showMetaModuleWarning) {
        MetaModuleWarningDialog(onDismiss = viewModel::dismissMetaModuleWarning)
    }
}
