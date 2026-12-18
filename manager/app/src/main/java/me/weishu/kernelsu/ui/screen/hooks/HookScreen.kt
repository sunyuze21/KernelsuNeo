package me.weishu.kernelsu.ui.screen.hooks

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.weishu.kernelsu.ui.LocalUiMode
import me.weishu.kernelsu.ui.UiMode
import me.weishu.kernelsu.ui.navigation3.LocalNavigator
import me.weishu.kernelsu.ui.viewmodel.HookViewModel

/** Hook 模块管理页入口，按当前 UI 模式分发实现。 */
@Composable
fun HookScreen() {
    val navigator = LocalNavigator.current
    val viewModel = viewModel<HookViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.import(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    val actions = HookScreenActions(
        onBack = { navigator.pop() },
        onRefresh = viewModel::refresh,
        onSetEnabled = viewModel::setEnabled,
        onImport = { importLauncher.launch(arrayOf("*/*")) },
    )

    when (LocalUiMode.current) {
        UiMode.Miuix -> HookScreenMiuix(uiState, actions)
        UiMode.Material -> HookScreenMaterial(uiState, actions)
    }
}
