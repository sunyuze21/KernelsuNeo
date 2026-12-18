package me.weishu.kernelsu.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.weishu.kernelsu.data.model.HookModule
import me.weishu.kernelsu.ui.util.installHookModule
import me.weishu.kernelsu.ui.util.listHookModules
import me.weishu.kernelsu.ui.util.removeHookModule
import me.weishu.kernelsu.ui.util.setHookModuleEnabled
import org.json.JSONArray

/** Hook 动态模块的读取与启停接口，文件移动由 ksud 完成。 */
interface HookRepository {
    suspend fun getHooks(): Result<List<HookModule>>
    suspend fun setEnabled(name: String, enabled: Boolean): Boolean
    suspend fun install(path: String): Boolean
    suspend fun remove(name: String): Boolean
}

class HookRepositoryImpl : HookRepository {
    override suspend fun getHooks(): Result<List<HookModule>> = withContext(Dispatchers.IO) {
        runCatching {
            val array = JSONArray(listHookModules())
            (0 until array.length())
                .asSequence()
                .map { array.getJSONObject(it) }
                .map { obj ->
                    HookModule(
                        name = obj.getString("name"),
                        enabled = obj.optBoolean("enabled"),
                        size = obj.optLong("size", 0),
                    )
                }
                .toList()
        }
    }

    override suspend fun setEnabled(name: String, enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        setHookModuleEnabled(name, enabled)
    }

    override suspend fun install(path: String): Boolean = withContext(Dispatchers.IO) {
        installHookModule(path)
    }

    override suspend fun remove(name: String): Boolean = withContext(Dispatchers.IO) {
        removeHookModule(name)
    }
}
