package me.weishu.kernelsu.data.model

/** 一个 ksud Hook 动态库模块。 */
data class HookModule(
    val name: String,
    val enabled: Boolean,
    val size: Long = 0,
)
