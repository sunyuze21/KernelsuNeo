# Hook 模块

KernelSU Neo 支持通过动态库（`.so`）在 `ksud` 的模块管理流程中挂载 Hook。Hook 模块只允许参与**模块相关**操作，不能修改内核或绕过安全校验。

> 当前阶段的 Hook 仅覆盖模块安装、卸载、启用、禁用、运行 action 和更新处理流程。

## 目录与启用/禁用规则

所有 Hook 模块均为 root 专属，目录权限为 `0700`。

| 状态 | 目录 |
| --- | --- |
| 启用 | `/data/adb/ksu/hooks/` |
| 禁用 | `/data/adb/ksu/hooks_disabled/` |

启用与禁用采用**移动文件**的方式实现：

- 启用 Hook 模块：将 `.so` 文件移动到 `/data/adb/ksu/hooks/`
- 禁用 Hook 模块：将 `.so` 文件移动到 `/data/adb/ksu/hooks_disabled/`

`ksud` 在进程内首次需要调用 Hook 时，会注册所有支持的 Hook 位置，然后扫描 `/data/adb/ksu/hooks/` 加载启用的模块。禁用目录中的模块不会被扫描或加载。

### 目录创建

执行 `ksud hook list`、管理器的 Hook 页面或 `ksud install` 时会确保两个目录存在。手动创建时请使用：

```sh
mkdir -p /data/adb/ksu/hooks /data/adb/ksu/hooks_disabled
chmod 700 /data/adb/ksu/hooks /data/adb/ksu/hooks_disabled
restorecon -RF /data/adb/ksu/hooks /data/adb/ksu/hooks_disabled
```

## 安全与加载策略

- 启用目录使用 `dynamic_module` 的**严格许可证模式**（`StrictGpl`）：非 GPL 兼容许可证的模块会被跳过。
- 模块加载失败、缺少必需符号、Hook 调用异常时：记录日志并**放行**当前操作，不阻塞设备正常使用。
- Hook 明确返回非 0（`Rejected`）时：拒绝当前 `before_*` 操作并向调用方返回错误。
- `after_*` Hook 属于通知类型，即使返回非 0 也只会记录日志，不会回滚已完成的操作。
- 未安装任何 Hook 模块时，所有 Hook 位置默认放行。
- Hook 模块必须是当前平台对应的动态库（Android arm64 上为 `*.so`）。

## Hook 模块元数据与导出符号

Hook 模块遵循 `dynamic_module` 约定，必须导出以下 C 符号（返回 NUL 结尾静态字符串）：

```c
const char *moudles_id(void);         // 模块 id
const char *moudles_author(void);     // 作者
const char *moudles_version(void);    // 版本
const char *moudles_license(void);    // 许可证，例如 GPL-2.0-only 或 GPL-3.0-or-later
const char *moudles_description(void); // 可选描述
```

同时必须导出 Hook 声明函数：

```c
struct HookDecl {
    const char *position;
    const char *function;
};

const struct HookDecl *get_all_hook(size_t *count);
```

返回的 Hook 函数签名为：

```c
int hook_fn(const char *position, void *data);
```

- 返回 `0`：通过
- 返回非 `0`：拒绝当前操作（`before_*` 会中止操作）

Hook 同一位置有多个模块时按加载顺序执行；任一模块返回非 0 即短路拒绝。

## 参数 ABI

所有字符串字段都是 UTF-8、NUL 结尾的只读 C 字符串。插件不应修改结构体内容；需要修改状态时请使用 `ksud` 命令或模块文件系统。

### 安装相关 Hook

`before_install_module`：

```c
struct ModuleInstallHookData {
    const char *zip; /* 待安装模块 zip 路径 */
};
```

`after_install_module`：

```c
struct ModuleInstallResultHookData {
    const char *zip;       /* 模块 zip 路径 */
    const char *module_id; /* 安装后的模块 id */
};
```

### 模块 id 相关 Hook

以下位置使用统一结构体：

```c
struct ModuleHookData {
    const char *module_id; /* 目标模块 id */
};
```

适用位置：

- `before_uninstall_module`
- `after_uninstall_module`
- `before_undo_uninstall_module`
- `after_undo_uninstall_module`
- `before_enable_module`
- `after_enable_module`
- `before_disable_module`
- `after_disable_module`
- `before_run_module_action`
- `after_run_module_action`

### 无参数 Hook

`before_handle_updated_modules` 和 `after_handle_updated_modules` 不携带业务参数，传入一个空的 `u8` 占位数据即可；插件应忽略 `data` 内容。

## Hook 位置列表

| 位置 | 时机 | 返回值处理 |
| --- | --- | --- |
| `before_install_module` | 安全模式检查后、签名校验与写入模块前 | 非 0 拒绝安装 |
| `after_install_module` | 模块安装完成后 | 仅记录日志 |
| `before_uninstall_module` | 写入 `remove` 标记前 | 非 0 拒绝卸载 |
| `after_uninstall_module` | 写入 `remove` 标记后 | 仅记录日志 |
| `before_undo_uninstall_module` | 撤销卸载标记前 | 非 0 拒绝撤销 |
| `after_undo_uninstall_module` | 撤销卸载标记后 | 仅记录日志 |
| `before_enable_module` | 移除 `disable` 标记前 | 非 0 拒绝启用 |
| `after_enable_module` | 启用模块后 | 仅记录日志 |
| `before_disable_module` | 创建 `disable` 标记前 | 非 0 拒绝禁用 |
| `after_disable_module` | 禁用模块后 | 仅记录日志 |
| `before_run_module_action` | 执行模块 `action.sh` 前 | 非 0 拒绝执行 |
| `after_run_module_action` | 执行动作脚本后 | 仅记录日志 |
| `before_handle_updated_modules` | 提交模块更新前 | 非 0 拒绝提交 |
| `after_handle_updated_modules` | 提交模块更新后 | 仅记录日志 |

## 最小示例

以下示例仅展示 Hook 模块基本结构，实际构建为 `.so` 并放入 `/data/adb/ksu/hooks/`：

```c
#include <stddef.h>

struct HookDecl {
    const char *position;
    const char *function;
};

struct ModuleInstallHookData {
    const char *zip;
};

const char *moudles_id(void) { return "demo_hook"; }
const char *moudles_author(void) { return "example"; }
const char *moudles_version(void) { return "1.0"; }
const char *moudles_license(void) { return "GPL-3.0-or-later"; }
const char *moudles_description(void) { return "Demo hook module"; }

int block_install(const char *position, void *data) {
    (void)position;
    struct ModuleInstallHookData *info = data;
    (void)info;
    return 0; /* 返回非 0 可拒绝安装 */
}

static const struct HookDecl hooks[] = {
    { "before_install_module", "block_install" },
};

const struct HookDecl *get_all_hook(size_t *count) {
    *count = sizeof(hooks) / sizeof(hooks[0]);
    return hooks;
}
```

## 命令行管理

```sh
# 查看启用与禁用的 Hook 模块（JSON 输出）
ksud hook list

# 启用：从 hooks_disabled 移动到 hooks
ksud hook enable <文件名>

# 禁用：从 hooks 移动到 hooks_disabled
ksud hook disable <文件名>

# 安装/覆盖一个 Hook 模块到启用目录
ksud hook install /path/to/module.so

# 删除 Hook 模块（启用和禁用目录都会尝试删除）
ksud hook remove <文件名>
```

## 管理器页面

在管理器设置页进入 **Hook 模块** 页面，可以：

- 查看已启用与已禁用的 Hook 模块
- 通过开关在启用/禁用状态之间移动模块文件
- 导入新的 `.so` Hook 模块到启用目录
- 刷新列表

启用/禁用操作本质上是在 `/data/adb/ksu/hooks/` 与 `/data/adb/ksu/hooks_disabled/` 之间移动文件；Hook 模块的重新加载在下次 `ksud` 进程执行时生效。删除模块可通过 `ksud hook remove` 完成。
