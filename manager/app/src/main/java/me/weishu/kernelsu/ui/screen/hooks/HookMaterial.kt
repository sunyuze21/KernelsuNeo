package me.weishu.kernelsu.ui.screen.hooks

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.weishu.kernelsu.R
import me.weishu.kernelsu.ui.component.material.ExpressiveScaffold
import me.weishu.kernelsu.ui.component.material.SegmentedColumn
import me.weishu.kernelsu.ui.component.material.SegmentedListItem
import me.weishu.kernelsu.ui.component.material.SegmentedSwitchItem
import me.weishu.kernelsu.ui.component.material.TopBarBackButton
import me.weishu.kernelsu.ui.component.material.expressiveTopAppBarColors
import me.weishu.kernelsu.ui.viewmodel.HookUiState

@Composable
fun HookScreenMaterial(
    uiState: HookUiState,
    actions: HookScreenActions,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    ExpressiveScaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.hook_modules_title)) },
                navigationIcon = { TopBarBackButton(onClick = actions.onBack) },
                actions = {
                    IconButton(onClick = actions.onImport, enabled = !uiState.busy) {
                        Icon(Icons.Filled.Add, stringResource(R.string.hook_modules_import))
                    }
                    IconButton(onClick = actions.onRefresh, enabled = !uiState.loading) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.hook_modules_refresh))
                    }
                },
                colors = expressiveTopAppBarColors(),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            item {
                SegmentedColumn(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    content = buildList {
                        if (uiState.error) {
                            add {
                                SegmentedListItem(
                                    headlineContent = {
                                        Text(stringResource(R.string.hook_modules_load_failed))
                                    },
                                )
                            }
                        }
                        if (uiState.hooks.isEmpty()) {
                            add {
                                SegmentedListItem(
                                    headlineContent = {
                                        Text(
                                            stringResource(
                                                if (uiState.loading) R.string.hook_modules_loading else R.string.hook_modules_empty
                                            )
                                        )
                                    },
                                )
                            }
                        } else {
                            uiState.hooks.forEach { hook ->
                                add {
                                    val status = stringResource(
                                        if (hook.enabled) R.string.hook_modules_enabled else R.string.hook_modules_disabled
                                    )
                                    SegmentedSwitchItem(
                                        title = hook.name,
                                        summary = "$status · ${hook.size} B",
                                        checked = hook.enabled,
                                        enabled = !uiState.busy,
                                        onCheckedChange = { actions.onSetEnabled(hook.name, it) },
                                    )
                                }
                            }
                        }
                    }
                )
            }
            item {
                SegmentedColumn(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    content = listOf {
                        SegmentedListItem(
                            onClick = actions.onImport,
                            headlineContent = { Text(stringResource(R.string.hook_modules_import)) },
                            supportingContent = { Text(stringResource(R.string.hook_modules_import_summary)) },
                            leadingContent = {
                                Icon(
                                    Icons.Filled.Add,
                                    stringResource(R.string.hook_modules_import),
                                )
                            },
                        )
                    },
                )
            }
            item {
                Text(
                    text = stringResource(R.string.hook_modules_directory_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
        }
    }
}
