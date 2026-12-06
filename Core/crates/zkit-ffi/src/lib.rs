use std::ffi::{CStr, CString, c_char};
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::{LazyLock, Mutex};
use zkit_core::Result;
use zkit_github::{
    GitHubClient,
    auth::{self, AuthState, DeviceFlow},
    backup::BackupStore,
    update::{Platform, UpdateChecker},
};

/// 后台上传的当前状态。UI 通过 backup_upload_status 轮询以显示详细进度。
#[derive(Default, Clone)]
struct UploadStatus {
    running: bool,
    done: bool,
    percent: u8,
    stage: String,
    error: String,
    file_name: String,
}

static UPLOAD_STATUS: LazyLock<Mutex<UploadStatus>> =
    LazyLock::new(|| Mutex::new(UploadStatus::default()));

fn set_upload_status(update: impl FnOnce(&mut UploadStatus)) {
    if let Ok(mut status) = UPLOAD_STATUS.lock() {
        update(&mut status);
    }
}

/// 所有桥接函数返回 JSON 字符串；调用方必须通过 zkit_free 释放。
///
/// # Safety
/// `operation` 与 `payload` 必须指向以 NUL 结尾的有效 UTF-8 C 字符串，且在调用期间保持有效。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn zkit_call(
    operation: *const c_char,
    payload: *const c_char,
) -> *mut c_char {
    let result = catch_unwind(AssertUnwindSafe(|| unsafe {
        let operation = CStr::from_ptr(operation).to_string_lossy().into_owned();
        let payload = CStr::from_ptr(payload).to_string_lossy().into_owned();
        execute(&operation, &payload)
    }))
    .unwrap_or_else(|_| Err("内部错误".into()));
    match result {
        Ok(value) => CString::new(value).unwrap().into_raw(),
        Err(message) => CString::new(serde_json::json!({"error": message}).to_string())
            .unwrap()
            .into_raw(),
    }
}

/// # Safety
/// `ptr` 必须是由 `zkit_call` 返回的指针，或为空指针；不得重复释放。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn zkit_free(ptr: *mut c_char) {
    if !ptr.is_null() {
        unsafe {
            drop(CString::from_raw(ptr));
        }
    }
}

fn execute(operation: &str, payload: &str) -> std::result::Result<String, String> {
    let value: serde_json::Value = serde_json::from_str(payload).map_err(|e| e.to_string())?;
    let runtime = tokio::runtime::Builder::new_multi_thread()
        .worker_threads(2)
        .enable_all()
        .build()
        .map_err(|e| e.to_string())?;
    runtime
        .block_on(run(operation, value))
        .map_err(|e| e.to_string())
}

async fn run(operation: &str, value: serde_json::Value) -> Result<String> {
    let client = GitHubClient::new()?;
    if operation_needs_token(operation)
        && value
            .get("token")
            .and_then(|v| v.as_str())
            .filter(|s| !s.is_empty())
            .is_none()
    {
        return Err(zkit_core::Error::InvalidInput(
            "请先登录 GitHub 账户".into(),
        ));
    }
    match operation {
        "user" => Ok(serde_json::to_string(
            &auth::current_user(&client, text(&value, "token")?).await?,
        )?),
        "login_start" => {
            let flow = DeviceFlow::start(&client, optional_text(&value, "client_id")).await?;
            Ok(serde_json::json!({"device_code": flow.device_code_for_bridge(), "user_code": flow.user_code(), "verification_uri": flow.verification_uri(), "expires_in": flow.expires_in().as_secs(), "interval": flow.interval().as_secs()}).to_string())
        }
        "login_poll" => {
            let flow = DeviceFlow::from_device_code(
                &client,
                optional_text(&value, "client_id"),
                text(&value, "device_code")?.to_owned(),
                value.get("interval").and_then(|v| v.as_u64()).unwrap_or(5),
            )?;
            let state = flow.poll_token().await?;
            Ok(serde_json::json!({"state": state.as_str(), "token": match state { AuthState::Authorized(ref token) => serde_json::Value::String(token.clone()), _ => serde_json::Value::Null }}).to_string())
        }
        "backup_upload_status" => {
            let status = UPLOAD_STATUS
                .lock()
                .map_err(|_| zkit_core::Error::InvalidInput("状态锁异常".into()))?;
            Ok(serde_json::json!({
                "running": status.running,
                "done": status.done,
                "percent": status.percent,
                "stage": status.stage,
                "error": status.error,
                "file_name": status.file_name,
            })
            .to_string())
        }
        "backup_upload_start" => {
            // 复制所有参数到 owned，供后台线程使用。
            let token = text(&value, "token")?.to_owned();
            let owner = text(&value, "owner")?.to_owned();
            let repo = text(&value, "repo")?.to_owned();
            let app_id = text(&value, "app_id")?.to_owned();
            let path = text(&value, "path")?.to_owned();
            let note = optional_text(&value, "note");
            let file_name = std::path::Path::new(&path)
                .file_name()
                .and_then(|s| s.to_str())
                .unwrap_or("备份文件")
                .to_owned();
            set_upload_status(|s| {
                *s = UploadStatus {
                    running: true,
                    done: false,
                    percent: 0,
                    stage: "准备上传…".into(),
                    error: String::new(),
                    file_name,
                };
            });
            std::thread::spawn(move || {
                let runtime = match tokio::runtime::Builder::new_current_thread()
                    .enable_all()
                    .build()
                {
                    Ok(rt) => rt,
                    Err(e) => {
                        set_upload_status(|s| {
                            s.running = false;
                            s.error = format!("运行时错误：{e}");
                        });
                        return;
                    }
                };
                runtime.block_on(async {
                    match GitHubClient::new() {
                        Ok(client) => {
                            let store = match BackupStore::create(
                                &client, token, owner, repo, app_id,
                            )
                            .await
                            {
                                Ok(s) => s,
                                Err(e) => {
                                    set_upload_status(|s| {
                                        s.running = false;
                                        s.error = e.to_string();
                                    });
                                    return;
                                }
                            };
                            match store
                                .upload_with_progress(
                                    std::path::Path::new(&path),
                                    note,
                                    |percent, stage| {
                                        set_upload_status(|s| {
                                            s.percent = percent;
                                            s.stage = stage.into();
                                        });
                                    },
                                )
                                .await
                            {
                                Ok(_) => set_upload_status(|s| {
                                    s.running = false;
                                    s.done = true;
                                    s.percent = 100;
                                    s.stage = "上传完成".into();
                                }),
                                Err(e) => set_upload_status(|s| {
                                    s.running = false;
                                    s.error = e.to_string();
                                }),
                            }
                        }
                        Err(e) => set_upload_status(|s| {
                            s.running = false;
                            s.error = e.to_string();
                        }),
                    }
                });
            });
            Ok(serde_json::json!({"started":true}).to_string())
        }
        "backup_create" => {
            let store = BackupStore::create(
                &client,
                text(&value, "token")?.to_owned(),
                text(&value, "owner")?.to_owned(),
                text(&value, "repo")?.to_owned(),
                text(&value, "app_id")?.to_owned(),
            )
            .await?;
            Ok(store_repo_json(store))
        }
        "backup_upload" | "backup_list" | "backup_note" | "backup_download" | "backup_delete" => {
            let store = BackupStore::create(
                &client,
                text(&value, "token")?.to_owned(),
                text(&value, "owner")?.to_owned(),
                text(&value, "repo")?.to_owned(),
                text(&value, "app_id")?.to_owned(),
            )
            .await?;
            let result = match operation {
                "backup_upload" => serde_json::to_value(
                    store
                        .upload(
                            std::path::Path::new(text(&value, "path")?),
                            text(&value, "note")?,
                        )
                        .await?,
                )?,
                "backup_list" => serde_json::json!({"backups": store.list().await?}),
                "backup_note" => {
                    store
                        .set_note(text(&value, "id")?, text(&value, "note")?)
                        .await?;
                    serde_json::json!({"ok":true})
                }
                "backup_download" => {
                    let backup = store
                        .download(
                            text(&value, "id")?,
                            std::path::Path::new(text(&value, "destination")?),
                        )
                        .await?;
                    serde_json::to_value(backup)?
                }
                "backup_delete" => {
                    store.delete(text(&value, "id")?).await?;
                    serde_json::json!({"ok":true})
                }
                _ => unreachable!(),
            };
            Ok(result.to_string())
        }
        "restore_zip" => {
            zkit_core::restore_zip(
                std::path::Path::new(text(&value, "archive")?),
                std::path::Path::new(text(&value, "target")?),
                value
                    .get("max_bytes")
                    .and_then(|v| v.as_u64())
                    .unwrap_or(512 * 1024 * 1024),
            )?;
            Ok(serde_json::json!({"ok":true}).to_string())
        }
        "update_check" => {
            let checker = checker(&client, &value)?;
            let update = checker
                .latest(
                    text(&value, "version")?,
                    value
                        .get("allow_prerelease")
                        .and_then(|v| v.as_bool())
                        .unwrap_or(false),
                )
                .await?;
            update_response(update)
        }
        "update_download" => {
            let checker = checker(&client, &value)?;
            let update: zkit_github::update::Update =
                serde_json::from_value(value.get("update").cloned().unwrap_or_default())?;
            let downloaded = checker
                .download(
                    &update,
                    std::path::Path::new(text(&value, "destination")?),
                    value
                        .get("prefer_lanzou")
                        .and_then(|v| v.as_bool())
                        .unwrap_or(false),
                )
                .await?;
            Ok(serde_json::to_string(&downloaded)?)
        }
        "qr_generate" => {
            let matrix = zkit_core::qr::generate(text(&value, "content")?)?;
            Ok(serde_json::to_string(&matrix)?)
        }
        _ => Err(zkit_core::Error::InvalidInput("未知操作".into())),
    }
}

/// 跨层协议始终返回 JSON 对象：无更新时返回 {}，避免 Android JSONObject(null) 崩溃。
fn update_response(update: Option<zkit_github::update::Update>) -> Result<String> {
    let body = match update {
        Some(update) => serde_json::to_value(update)?,
        None => serde_json::json!({}),
    };
    Ok(body.to_string())
}

fn checker<'a>(client: &'a GitHubClient, value: &serde_json::Value) -> Result<UpdateChecker<'a>> {
    let platform = match text(value, "platform")? {
        "windows-x64" => Platform::WindowsX64,
        "android-arm64" => Platform::AndroidArm64,
        "android-x64_64" => Platform::AndroidX64,
        _ => return Err(zkit_core::Error::InvalidInput("未知平台".into())),
    };
    Ok(UpdateChecker::new(
        client,
        text(value, "owner")?,
        text(value, "repo")?,
        platform,
    ))
}

fn store_repo_json(_store: BackupStore<'_>) -> String {
    serde_json::json!({"ok":true,"private":true}).to_string()
}
fn text<'a>(value: &'a serde_json::Value, key: &str) -> Result<&'a str> {
    value
        .get(key)
        .and_then(|v| v.as_str())
        .filter(|s| !s.is_empty())
        .ok_or_else(|| zkit_core::Error::InvalidInput(format!("缺少参数：{key}")))
}

/// 可选字符串参数，缺失时返回空串（由下游决定是否使用默认值）。
fn optional_text(value: &serde_json::Value, key: &str) -> String {
    value
        .get(key)
        .and_then(|v| v.as_str())
        .unwrap_or_default()
        .to_string()
}

/// 无需认证的操作不能因为 payload 缺少 token 而失败。
fn operation_needs_token(operation: &str) -> bool {
    matches!(
        operation,
        "user"
            | "backup_create"
            | "backup_upload"
            | "backup_upload_start"
            | "backup_list"
            | "backup_note"
            | "backup_download"
            | "backup_delete"
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn upload_status_is_queryable_without_token() {
        let result = execute("backup_upload_status", "{}");
        assert!(result.is_ok(), "状态查询不应失败：{:?}", result);
        let json: serde_json::Value = serde_json::from_str(&result.unwrap()).unwrap();
        assert!(json.get("running").is_some(), "应返回 running 字段");
        assert!(json.get("percent").is_some(), "应返回 percent 字段");
    }

    #[test]
    fn public_operations_do_not_require_token() {
        for operation in [
            "login_start",
            "login_poll",
            "restore_zip",
            "update_check",
            "update_download",
            "qr_generate",
        ] {
            assert!(
                !operation_needs_token(operation),
                "{operation} 不应要求 token"
            );
        }
        assert!(operation_needs_token("user"));
        assert!(operation_needs_token("backup_list"));
    }

    #[test]
    fn no_update_returns_empty_json_object() {
        let response = update_response(None).unwrap();
        let json: serde_json::Value = serde_json::from_str(&response).unwrap();
        assert!(json.is_object(), "无更新必须返回 JSON 对象，不能返回 null");
        assert_eq!(json.as_object().unwrap().len(), 0);
    }

    #[test]
    fn qr_generate_returns_matrix_without_token() {
        let payload = serde_json::json!({"content": "https://example.com/sponsor"}).to_string();
        let result = execute("qr_generate", &payload);
        assert!(result.is_ok(), "二维码生成不应需要 token：{:?}", result);
        let json: serde_json::Value = serde_json::from_str(&result.unwrap()).unwrap();
        assert!(json.get("width").and_then(|v| v.as_u64()).unwrap_or(0) > 0);
        assert!(json.get("modules").and_then(|v| v.as_array()).is_some());
    }
}
