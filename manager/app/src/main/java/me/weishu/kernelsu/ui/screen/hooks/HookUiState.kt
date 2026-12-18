package me.weishu.kernelsu.ui.screen.hooks

import androidx.compose.runtime.Immutable

/** Hook 模块页动作集合。 */
@Immutable
data class HookScreenActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onSetEnabled: (String, Boolean) -> Unit,
    val onImport: () -> Unit,
)
