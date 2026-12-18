package me.weishu.kernelsu.ui.viewmodel

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.weishu.kernelsu.data.model.HookModule
import me.weishu.kernelsu.data.repository.HookRepository
import me.weishu.kernelsu.data.repository.HookRepositoryImpl
import me.weishu.kernelsu.ksuApp
import me.weishu.kernelsu.ui.util.getFileName
import java.io.File

@Immutable
data class HookUiState(
    val hooks: List<HookModule> = emptyList(),
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: Boolean = false,
)

/** 管理 Hook 动态库模块列表与启停/导入动作。 */
class HookViewModel(
    private val repo: HookRepository = HookRepositoryImpl(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(HookUiState())
    val uiState: StateFlow<HookUiState> = _uiState.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = false) }
            val result = repo.getHooks()
            result.onSuccess { hooks ->
                _uiState.update { it.copy(hooks = hooks, loading = false, error = false) }
            }.onFailure {
                _uiState.update { it.copy(loading = false, error = true) }
            }
        }
    }

    fun setEnabled(name: String, enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val ok = repo.setEnabled(name, enabled)
            if (ok) {
                val result = repo.getHooks()
                result.onSuccess { hooks ->
                    _uiState.update { it.copy(hooks = hooks, busy = false, error = false) }
                }.onFailure {
                    _uiState.update { it.copy(busy = false, error = true) }
                }
            } else {
                _uiState.update { it.copy(busy = false, error = true) }
            }
        }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val name = uri.getFileName(ksuApp)?.takeIf { it.endsWith(".so") }
                        ?: "hook-${System.currentTimeMillis()}.so"
                    val temp = File(ksuApp.cacheDir, name)
                    ksuApp.contentResolver.openInputStream(uri)?.use { input ->
                        temp.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("cannot open input stream")
                    try {
                        repo.install(temp.absolutePath)
                    } finally {
                        temp.delete()
                    }
                }.getOrDefault(false)
            }
            if (ok) {
                val result = repo.getHooks()
                result.onSuccess { hooks ->
                    _uiState.update { it.copy(hooks = hooks, busy = false, error = false) }
                }.onFailure {
                    _uiState.update { it.copy(busy = false, error = true) }
                }
            } else {
                _uiState.update { it.copy(busy = false, error = true) }
            }
        }
    }
}
