use crate::GitHubClient;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::path::Path;
use zkit_core::{Error, Result, sha256_file};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Backup {
    pub id: String,
    pub app_id: String,
    pub file_name: String,
    pub sha256: String,
    pub size: u64,
    pub created_at: String,
    pub note: String,
    #[serde(default)]
    pub format: BackupFormat,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, Default, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum BackupFormat {
    Zip,
    #[default]
    Json,
    /// 任意其他文件：仅原样备份/下载，不做 ZIP 解压。
    Raw,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
struct Manifest {
    version: u8,
    backups: Vec<Backup>,
}

pub struct BackupStore<'a> {
    client: &'a GitHubClient,
    token: String,
    owner: String,
    repo: String,
    app_id: String,
}

impl<'a> BackupStore<'a> {
    /// 自动确保用户拥有的私有备份仓库存在，并在指定应用目录维护备份清单。
    pub async fn create(
        client: &'a GitHubClient,
        token: String,
        owner: String,
        repo: String,
        app_id: String,
    ) -> Result<Self> {
        validate_segment(&owner, "用户名")?;
        validate_segment(&repo, "仓库名")?;
        validate_segment(&app_id, "应用标识")?;
        let store = Self {
            client,
            token,
            owner,
            repo,
            app_id,
        };
        match store
            .client
            .get::<Value>(
                &format!("/repos/{}/{}", store.owner, store.repo),
                &store.token,
            )
            .await
        {
            Ok(repository) => {
                if repository.get("private").and_then(Value::as_bool) != Some(true) {
                    return Err(Error::InvalidInput("备份仓库必须是私有仓库".into()));
                }
                if repository
                    .get("permissions")
                    .and_then(|v| v.get("push"))
                    .and_then(Value::as_bool)
                    != Some(true)
                    && repository
                        .get("permissions")
                        .and_then(|v| v.get("admin"))
                        .and_then(Value::as_bool)
                        != Some(true)
                {
                    return Err(Error::InvalidInput("当前账户没有备份仓库写入权限".into()));
                }
            }
            Err(Error::GitHub { status: 404, .. }) => {
                store.client.post::<Value>("/user/repos", &store.token, json!({
                    "name": store.repo, "private": true, "description": "Z-Kit 私有数据备份", "auto_init": true
                })).await?;
            }
            Err(error) => return Err(error),
        }
        Ok(store)
    }

    fn manifest_path(&self) -> String {
        format!("backups/{}/manifest.json", self.app_id)
    }
    fn data_path(&self, file_name: &str) -> String {
        format!("backups/{}/data/{}", self.app_id, file_name)
    }

    pub async fn upload(&self, file: &Path, note: impl Into<String>) -> Result<Backup> {
        self.upload_with_progress(file, note, |_, _| {}).await
    }

    /// 带分阶段进度的上传。回调参数：(百分比, 阶段描述)。
    pub async fn upload_with_progress(
        &self,
        file: &Path,
        note: impl Into<String>,
        progress: impl Fn(u8, &str),
    ) -> Result<Backup> {
        progress(5, "读取本地备份文件…");
        let bytes = std::fs::read(file)?;
        if bytes.is_empty() {
            return Err(Error::InvalidInput("备份文件不能为空".into()));
        }
        if bytes.len() > 90 * 1024 * 1024 {
            return Err(Error::InvalidInput("单文件备份请小于 90 MB".into()));
        }
        let file_name = file
            .file_name()
            .and_then(|s| s.to_str())
            .ok_or_else(|| Error::InvalidInput("无效文件名".into()))?;
        validate_file_name(file_name)?;
        // 不再限制文件类型：zip 走 ZIP 分类，其余（含 json 与任意文件）统一按 Raw 原样备份。
        let format = match file
            .extension()
            .and_then(|s| s.to_str())
            .map(str::to_ascii_lowercase)
            .as_deref()
        {
            Some("zip") => BackupFormat::Zip,
            _ => BackupFormat::Raw,
        };
        let now = chrono_like_now();
        let sha256 = sha256_file(file)?;
        let id = format!(
            "{}-{}",
            now.replace([':', '.', '-'], ""),
            sha256[..8].to_owned()
        );
        let backup = Backup {
            id: id.clone(),
            app_id: self.app_id.clone(),
            file_name: format!("{id}_{file_name}"),
            sha256,
            size: bytes.len() as u64,
            created_at: now,
            note: note.into(),
            format,
        };
        progress(25, "正在上传备份文件…");
        self.put_base64(&self.data_path(&backup.file_name), &bytes)
            .await?;
        progress(70, "正在更新备份清单…");
        let mut manifest = self.manifest().await.unwrap_or_default();
        if !manifest.backups.iter().any(|item| item.id == backup.id) {
            manifest.backups.push(backup.clone());
        }
        self.write_manifest(&manifest).await?;
        progress(100, "上传完成");
        Ok(backup)
    }

    pub async fn list(&self) -> Result<Vec<Backup>> {
        Ok(self.manifest().await?.backups)
    }

    pub async fn set_note(&self, id: &str, note: impl Into<String>) -> Result<()> {
        validate_segment(id, "备份 ID")?;
        let mut manifest = self.manifest().await?;
        let item = manifest
            .backups
            .iter_mut()
            .find(|b| b.id == id)
            .ok_or_else(|| Error::InvalidInput("备份不存在".into()))?;
        item.note = note.into();
        self.write_manifest(&manifest).await
    }

    /// 获取原始备份文件并校验完整性。调用方负责后续恢复或应用。
    pub async fn download(&self, id: &str, destination: &Path) -> Result<Backup> {
        validate_segment(id, "备份 ID")?;
        let backup = self
            .manifest()
            .await?
            .backups
            .into_iter()
            .find(|b| b.id == id)
            .ok_or_else(|| Error::InvalidInput("备份不存在".into()))?;
        let value = self
            .client
            .get::<Value>(
                &format!(
                    "/repos/{}/{}/contents/{}",
                    self.owner,
                    self.repo,
                    self.data_path(&backup.file_name)
                ),
                &self.token,
            )
            .await?;
        let encoded = value
            .get("content")
            .and_then(Value::as_str)
            .ok_or_else(|| Error::InvalidInput("备份内容缺失".into()))?;
        use base64::Engine;
        let bytes = base64::engine::general_purpose::STANDARD
            .decode(encoded.split_whitespace().collect::<String>())
            .map_err(|e| Error::InvalidInput(format!("备份 Base64 无效：{e}")))?;
        if bytes.len() as u64 != backup.size || zkit_core::sha256_hex(&bytes) != backup.sha256 {
            return Err(Error::Checksum {
                expected: backup.sha256,
                actual: zkit_core::sha256_hex(&bytes),
            });
        }
        std::fs::write(destination, bytes)?;
        Ok(backup)
    }

    pub async fn delete(&self, id: &str) -> Result<()> {
        validate_segment(id, "备份 ID")?;
        let mut manifest = self.manifest().await?;
        let index = manifest
            .backups
            .iter()
            .position(|b| b.id == id)
            .ok_or_else(|| Error::InvalidInput("备份不存在".into()))?;
        let backup = manifest.backups.remove(index);
        let path = format!(
            "/repos/{}/{}/contents/{}",
            self.owner,
            self.repo,
            self.data_path(&backup.file_name)
        );
        // GitHub Contents API 删除文件必须提供该文件的 blob sha，否则返回 422。
        let existing = self.client.get::<Value>(&path, &self.token).await?;
        let sha = existing
            .get("sha")
            .and_then(Value::as_str)
            .ok_or_else(|| Error::InvalidInput("备份文件信息缺失，无法删除".into()))?
            .to_owned();
        self.client
            .delete(
                &path,
                &self.token,
                Some(json!({
                    "message": format!("Delete backup {}", backup.id),
                    "sha": sha,
                })),
            )
            .await?;
        self.write_manifest(&manifest).await
    }

    async fn manifest(&self) -> Result<Manifest> {
        let path = format!(
            "/repos/{}/{}/contents/{}",
            self.owner,
            self.repo,
            self.manifest_path()
        );
        match self.client.get::<Value>(&path, &self.token).await {
            Ok(value) => decode_content(value),
            Err(Error::GitHub { status: 404, .. }) => Ok(Manifest::default()),
            Err(error) => Err(error),
        }
    }

    async fn write_manifest(&self, manifest: &Manifest) -> Result<()> {
        let path = format!(
            "/repos/{}/{}/contents/{}",
            self.owner,
            self.repo,
            self.manifest_path()
        );
        let bytes = serde_json::to_vec_pretty(manifest)?;
        let existing = self.client.get::<Value>(&path, &self.token).await.ok();
        let mut body = json!({"message": "Update backup manifest", "content": encode(&bytes)});
        if let Some(sha) =
            existing.and_then(|v| v.get("sha").and_then(Value::as_str).map(str::to_owned))
        {
            body["sha"] = json!(sha);
        }
        self.client.put::<Value>(&path, &self.token, body).await?;
        Ok(())
    }

    async fn put_base64(&self, path: &str, bytes: &[u8]) -> Result<()> {
        self.client
            .put::<Value>(
                &format!("/repos/{}/{}/contents/{path}", self.owner, self.repo),
                &self.token,
                json!({"message": "Upload Z-Kit backup", "content": encode(bytes)}),
            )
            .await?;
        Ok(())
    }
}

fn decode_content(value: Value) -> Result<Manifest> {
    let content = value
        .get("content")
        .and_then(Value::as_str)
        .ok_or_else(|| Error::InvalidInput("备份清单内容缺失".into()))?;
    use base64::Engine;
    let bytes = base64::engine::general_purpose::STANDARD
        .decode(content.split_whitespace().collect::<String>())
        .map_err(|e| Error::InvalidInput(format!("备份清单无效：{e}")))?;
    Ok(serde_json::from_slice(&bytes)?)
}

fn encode(bytes: &[u8]) -> String {
    use base64::Engine;
    base64::engine::general_purpose::STANDARD.encode(bytes)
}

fn validate_segment(value: &str, label: &str) -> Result<()> {
    if value.is_empty()
        || value == "."
        || value == ".."
        || value.contains(['/', '\\', '\0'])
        || value.chars().any(char::is_control)
    {
        return Err(Error::InvalidInput(format!("{label}格式无效")));
    }
    Ok(())
}

fn validate_file_name(value: &str) -> Result<()> {
    validate_segment(value, "文件名")
}

fn chrono_like_now() -> String {
    use std::time::{SystemTime, UNIX_EPOCH};
    let seconds = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs();
    // 备份 ID 使用单调 UTC 时间；界面展示日期由平台本地化。
    format!("utc-{seconds}")
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn rejects_path_segments() {
        assert!(validate_segment("../x", "测试").is_err());
        assert!(validate_file_name("a/b.json").is_err());
        assert!(validate_segment("ZLC", "应用").is_ok());
    }
    #[test]
    fn backup_format_is_explicit() {
        let backup: Backup = serde_json::from_str(r#"{"id":"1","app_id":"a","file_name":"a.zip","sha256":"x","size":1,"created_at":"now","note":"","format":"zip"}"#).unwrap();
        assert_eq!(backup.format, BackupFormat::Zip);
    }
}
