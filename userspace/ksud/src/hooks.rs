//! Hook 动态模块管理与模块相关 Hook 调用封装。
//!
//! 启用的 Hook 模块存放在 `/data/adb/ksu/hooks/`，禁用的移动到
//! `/data/adb/ksu/hooks_disabled/`。只有在调用模块相关 Hook 时才懒加载模块，
//! 未安装插件、加载失败或 Hook 异常时记录日志并放行，只有插件明确拒绝才阻断操作。

use crate::defs;
use anyhow::{Context, Result, anyhow, bail, ensure};
use dynamic_module::discover::{LicensePolicy, auto_register_dir_with_policy, is_library_file};
use dynamic_module::hook::{Hook, HookResult};
use log::{debug, info, warn};
use serde_json::json;
use std::ffi::{CString, c_char};
use std::fs;
use std::os::unix::fs::PermissionsExt;
use std::path::{Component, Path, PathBuf};
use std::sync::OnceLock;

/// 当前支持的全部模块相关 Hook 位置。
pub const HOOK_POSITIONS: &[&str] = &[
    "before_install_module",
    "after_install_module",
    "before_uninstall_module",
    "after_uninstall_module",
    "before_undo_uninstall_module",
    "after_undo_uninstall_module",
    "before_enable_module",
    "after_enable_module",
    "before_disable_module",
    "after_disable_module",
    "before_run_module_action",
    "after_run_module_action",
    "before_handle_updated_modules",
    "after_handle_updated_modules",
];

/// `before_install_module` 的参数结构。
#[repr(C)]
pub struct InstallHookData {
    pub zip: *const c_char,
}

/// `after_install_module` 的参数结构。
#[repr(C)]
pub struct InstallResultHookData {
    pub zip: *const c_char,
    pub module_id: *const c_char,
}

/// 以模块 id 为目标的 Hook 参数结构。
#[repr(C)]
pub struct ModuleIdHookData {
    pub module_id: *const c_char,
}

static HOOKS_READY: OnceLock<()> = OnceLock::new();

/// 确保启用/禁用目录存在且仅 root 可访问。
pub fn ensure_hook_dirs() -> Result<()> {
    for dir in [defs::HOOK_DIR, defs::HOOK_DISABLED_DIR] {
        let path = Path::new(dir);
        fs::create_dir_all(path).with_context(|| format!("failed to create {}", path.display()))?;
        fs::set_permissions(path, fs::Permissions::from_mode(0o700))
            .with_context(|| format!("failed to chmod {}", path.display()))?;
    }
    Ok(())
}

fn init_hooks() {
    HOOKS_READY.get_or_init(|| {
        for position in HOOK_POSITIONS {
            let _ = Hook::register(position);
        }

        if let Err(error) = ensure_hook_dirs() {
            warn!("prepare hook directories failed: {error:#}");
        }

        let hook_dir = Path::new(defs::HOOK_DIR);
        if !hook_dir.is_dir() {
            debug!("hook directory {} does not exist", hook_dir.display());
            return;
        }

        match auto_register_dir_with_policy(hook_dir, LicensePolicy::StrictGpl) {
            Ok(report) => {
                for module in &report.registered {
                    info!(
                        "loaded hook module {} (id={}) v{} by {} [{}] {}",
                        module.path.display(),
                        module.meta.id,
                        module.meta.version,
                        module.meta.author,
                        module.meta.license,
                        module.meta.description
                    );
                }
                for skipped in &report.skipped {
                    warn!(
                        "skipped hook module {}: {}",
                        skipped.path.display(),
                        skipped.reason
                    );
                }
                info!(
                    "hook modules ready: {} module(s), {} hook(s)",
                    report.registered.len(),
                    report.total_hooks()
                );
            }
            Err(error) => {
                warn!("scan hook directory {} failed: {error}", hook_dir.display());
            }
        }
    });
}

fn handle_before_result(position: &str, result: HookResult) -> Result<()> {
    match result {
        HookResult::Ok | HookResult::NotRegistered(_) => Ok(()),
        HookResult::Rejected { hook, code } => {
            warn!("hook {position} rejected by {hook} (code={code})");
            bail!("hook {position} rejected by {hook} (code={code})")
        }
        other => {
            warn!("hook {position} ignored due to error: {other}");
            Ok(())
        }
    }
}

fn handle_after_result(position: &str, result: HookResult) {
    match result {
        HookResult::Ok | HookResult::NotRegistered(_) => {}
        HookResult::Rejected { hook, code } => {
            warn!("after hook {position} rejected by {hook} (code={code}), ignored");
        }
        other => {
            warn!("after hook {position} error ignored: {other}");
        }
    }
}

/// 调用 `before_*` Hook：插件拒绝时返回错误，加载/执行异常时记录并放行。
pub fn invoke_before<T>(position: &str, data: &mut T) -> Result<()> {
    init_hooks();
    let result = Hook::invoke(position, data);
    handle_before_result(position, result)
}

/// 调用 `after_*` Hook：仅作通知，任何错误都记录后放行。
pub fn notify_after<T>(position: &str, data: &mut T) {
    init_hooks();
    let result = Hook::invoke(position, data);
    handle_after_result(position, result);
}

/// 调用带 zip 路径的 `before_install_module` Hook。
pub fn invoke_before_install(zip: &str) -> Result<()> {
    let zip = CString::new(zip)?;
    let mut data = InstallHookData { zip: zip.as_ptr() };
    invoke_before("before_install_module", &mut data)
}

/// 调用安装完成后的 `after_install_module` Hook。
pub fn notify_after_install(zip: &str, module_id: &str) {
    let Ok(zip) = CString::new(zip) else {
        warn!("after_install_module: zip path contains NUL");
        return;
    };
    let Ok(module_id) = CString::new(module_id) else {
        warn!("after_install_module: module_id contains NUL");
        return;
    };
    let mut data = InstallResultHookData {
        zip: zip.as_ptr(),
        module_id: module_id.as_ptr(),
    };
    notify_after("after_install_module", &mut data);
}

/// 调用以模块 id 为参数的 `before_*` Hook。
pub fn invoke_before_module(position: &str, module_id: &str) -> Result<()> {
    let module_id = CString::new(module_id)?;
    let mut data = ModuleIdHookData {
        module_id: module_id.as_ptr(),
    };
    invoke_before(position, &mut data)
}

/// 调用以模块 id 为参数的 `after_*` Hook。
pub fn notify_after_module(position: &str, module_id: &str) {
    let Ok(module_id) = CString::new(module_id) else {
        warn!("{position}: module_id contains NUL");
        return;
    };
    let mut data = ModuleIdHookData {
        module_id: module_id.as_ptr(),
    };
    notify_after(position, &mut data);
}

fn validate_hook_name(name: &str) -> Result<&str> {
    let path = Path::new(name);
    let mut components = path.components();
    match (components.next(), components.next()) {
        (Some(Component::Normal(_)), None) => {}
        _ => bail!("invalid hook module name: {name}"),
    }
    if !is_library_file(path) {
        bail!("hook module must be a dynamic library: {name}");
    }
    Ok(name)
}

fn hook_path(dir: &str, name: &str) -> PathBuf {
    Path::new(dir).join(name)
}

fn collect_hook_entries(dir: &str, enabled: bool, entries: &mut Vec<serde_json::Value>) {
    let Ok(read_dir) = fs::read_dir(dir) else {
        return;
    };
    for entry in read_dir.flatten() {
        let path = entry.path();
        if !is_library_file(&path) {
            continue;
        }
        let Some(name) = path.file_name().and_then(|name| name.to_str()) else {
            continue;
        };
        let size = entry.metadata().map_or(0, |meta| meta.len());
        entries.push(json!({
            "name": name,
            "enabled": enabled,
            "size": size,
        }));
    }
}

/// 列出启用与禁用目录中的 Hook 模块（JSON）。
pub fn list_hooks() -> Result<()> {
    ensure_hook_dirs()?;
    let mut entries = Vec::new();
    collect_hook_entries(defs::HOOK_DIR, true, &mut entries);
    collect_hook_entries(defs::HOOK_DISABLED_DIR, false, &mut entries);
    entries.sort_by(|a, b| {
        let a_name = a
            .get("name")
            .and_then(serde_json::Value::as_str)
            .unwrap_or("");
        let b_name = b
            .get("name")
            .and_then(serde_json::Value::as_str)
            .unwrap_or("");
        a_name.cmp(b_name)
    });
    println!("{}", serde_json::to_string(&entries)?);
    Ok(())
}

/// 启用 Hook 模块：从禁用到启用目录。
pub fn enable_hook(name: &str) -> Result<()> {
    let name = validate_hook_name(name)?;
    ensure_hook_dirs()?;
    let source = hook_path(defs::HOOK_DISABLED_DIR, name);
    let destination = hook_path(defs::HOOK_DIR, name);
    ensure!(
        source.is_file(),
        "hook module not found in disabled directory: {name}"
    );
    fs::rename(&source, &destination)
        .with_context(|| format!("failed to enable hook module {name}"))?;
    info!("hook module enabled: {name}");
    println!("Hook module enabled: {name}");
    Ok(())
}

/// 禁用 Hook 模块：从启用到禁用目录。
pub fn disable_hook(name: &str) -> Result<()> {
    let name = validate_hook_name(name)?;
    ensure_hook_dirs()?;
    let source = hook_path(defs::HOOK_DIR, name);
    let destination = hook_path(defs::HOOK_DISABLED_DIR, name);
    ensure!(
        source.is_file(),
        "hook module not found in enabled directory: {name}"
    );
    fs::rename(&source, &destination)
        .with_context(|| format!("failed to disable hook module {name}"))?;
    info!("hook module disabled: {name}");
    println!("Hook module disabled: {name}");
    Ok(())
}

/// 删除 Hook 模块（启用与禁用目录都会尝试删除）。
pub fn remove_hook(name: &str) -> Result<()> {
    let name = validate_hook_name(name)?;
    ensure_hook_dirs()?;
    let mut removed = false;
    for dir in [defs::HOOK_DIR, defs::HOOK_DISABLED_DIR] {
        let path = hook_path(dir, name);
        if path.is_file() {
            fs::remove_file(&path)
                .with_context(|| format!("failed to remove {}", path.display()))?;
            removed = true;
        }
    }
    ensure!(removed, "hook module not found: {name}");
    info!("hook module removed: {name}");
    println!("Hook module removed: {name}");
    Ok(())
}

/// 安装/覆盖一个 Hook 模块到启用目录。
pub fn install_hook(path: &str) -> Result<()> {
    let source = Path::new(path);
    ensure!(source.is_file(), "hook module file not found: {path}");
    let file_name = source
        .file_name()
        .and_then(|name| name.to_str())
        .ok_or_else(|| anyhow!("invalid hook module path: {path}"))?;
    let name = validate_hook_name(file_name)?.to_string();
    ensure_hook_dirs()?;
    let destination = hook_path(defs::HOOK_DIR, &name);
    if source != destination {
        fs::copy(source, &destination)
            .with_context(|| format!("failed to install hook module {name}"))?;
    }
    fs::set_permissions(&destination, fs::Permissions::from_mode(0o700))
        .with_context(|| format!("failed to chmod hook module {name}"))?;
    info!("hook module installed: {name}");
    println!("Hook module installed: {name}");
    Ok(())
}
