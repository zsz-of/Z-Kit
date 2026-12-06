use crate::GitHubClient;
use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};
use zkit_core::{Error, Result, sha256_file};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Platform {
    WindowsX64,
    AndroidArm64,
    AndroidX64,
}

/// 安装包类型：由 Release 资产自动探测，不在源代码中写死。
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum InstallerKind {
    /// Windows Installer（.msi）
    Msi,
    /// Inno Setup 等生成的 exe 安装包
    Exe,
    /// Android APK
    Apk,
}

impl InstallerKind {
    pub fn extension(self) -> &'static str {
        match self {
            Self::Msi => "msi",
            Self::Exe => "exe",
            Self::Apk => "apk",
        }
    }
}

impl Platform {
    pub fn asset_pattern(self) -> &'static str {
        match self {
            Self::WindowsX64 => "windows-x64",
            Self::AndroidArm64 => "android-arm64",
            Self::AndroidX64 => "android-x64_64",
        }
    }
    /// 该平台可能出现的安装包类型，按优先级排列（自动探测顺序）。
    pub fn installer_kinds(self) -> &'static [InstallerKind] {
        match self {
            Self::WindowsX64 => &[InstallerKind::Msi, InstallerKind::Exe],
            Self::AndroidArm64 | Self::AndroidX64 => &[InstallerKind::Apk],
        }
    }
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Asset {
    /// 老版本平台层回传的 update JSON 可能不带 name，下载路径不需要它，允许缺省。
    #[serde(default)]
    pub name: String,
    pub browser_download_url: String,
    #[serde(default)]
    pub digest: Option<String>,
    #[serde(default)]
    pub size: u64,
}

#[derive(Debug, Clone, Deserialize)]
pub struct Release {
    pub tag_name: String,
    #[serde(default)]
    pub body: String,
    #[serde(default)]
    pub html_url: String,
    #[serde(default)]
    pub assets: Vec<Asset>,
    #[serde(default)]
    pub prerelease: bool,
}

#[derive(Debug, Clone, Deserialize, Serialize, Default)]
pub struct InstallMetadata {
    #[serde(default)]
    pub silent_args: Vec<String>,
    #[serde(default)]
    pub restart_executable: Option<String>,
}

/// 按安装包类型提供的安装元数据，键为 `msi` / `exe` / `apk`。
#[derive(Debug, Clone, Deserialize, Default)]
pub struct InstallersManifest {
    #[serde(default)]
    pub prefer: Option<String>,
    #[serde(default)]
    pub kinds: std::collections::BTreeMap<String, InstallMetadata>,
}

#[derive(Debug, Clone, Deserialize, Default)]
pub struct ReleaseManifest {
    #[serde(default)]
    pub install: std::collections::BTreeMap<String, InstallMetadata>,
    #[serde(default)]
    pub installers: std::collections::BTreeMap<String, InstallersManifest>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Update {
    pub version: String,
    pub notes: String,
    pub release_url: String,
    pub asset: Asset,
    pub installer_kind: InstallerKind,
    pub lanzou_url: Option<String>,
    pub lanzou_password: Option<String>,
    pub install: InstallMetadata,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DownloadedUpdate {
    pub path: PathBuf,
    pub sha256: String,
    pub install: InstallMetadata,
}

pub struct UpdateChecker<'a> {
    client: &'a GitHubClient,
    owner: String,
    repo: String,
    platform: Platform,
}

impl<'a> UpdateChecker<'a> {
    pub fn new(
        client: &'a GitHubClient,
        owner: impl Into<String>,
        repo: impl Into<String>,
        platform: Platform,
    ) -> Self {
        Self {
            client,
            owner: owner.into(),
            repo: repo.into(),
            platform,
        }
    }

    pub async fn latest(
        &self,
        current_version: &str,
        allow_prerelease: bool,
    ) -> Result<Option<Update>> {
        let release: Release = match self
            .client
            .get(
                &format!("/repos/{}/{}/releases/latest", self.owner, self.repo),
                "",
            )
            .await
        {
            Ok(release) => release,
            // GitHub 对从未发布 Release 的仓库返回 404；这表示没有可用更新，不是故障。
            Err(Error::GitHub { status: 404, .. }) => return Ok(None),
            Err(error) => return Err(error),
        };
        let update = self.parse_release(release, allow_prerelease)?;
        let current = semver::Version::parse(current_version.trim_start_matches('v'))
            .map_err(|e| Error::InvalidInput(format!("当前版本号无效：{e}")))?;
        if semver::Version::parse(&update.version)
            .map_err(|e| Error::InvalidInput(format!("发布版本号无效：{e}")))?
            > current
        {
            Ok(Some(update))
        } else {
            Ok(None)
        }
    }

    pub fn parse_release(&self, release: Release, allow_prerelease: bool) -> Result<Update> {
        let version = release.tag_name.trim_start_matches('v').to_string();
        semver::Version::parse(&version)
            .map_err(|e| Error::InvalidInput(format!("发布版本号无效：{e}")))?;
        if release.prerelease && !allow_prerelease {
            return Err(Error::InvalidInput("该版本为预发布版".into()));
        }
        let manifest = parse_release_manifest(&release.body)?;
        let (asset, installer_kind) = select_asset(&release.assets, self.platform, &manifest)?;
        let lanzou = parse_lanzou(&release.body, self.platform);
        let install = install_for(&manifest, self.platform, installer_kind);
        Ok(Update {
            version,
            notes: release.body,
            release_url: release.html_url,
            asset,
            installer_kind,
            lanzou_url: lanzou.as_ref().map(|(url, _)| url.clone()),
            lanzou_password: lanzou.and_then(|(_, password)| password),
            install,
        })
    }

    /// 蓝奏云直链也必须与 Release 声明的哈希一致，不使用来源本身作为信任依据。
    pub async fn download(
        &self,
        update: &Update,
        destination: &Path,
        prefer_lanzou: bool,
    ) -> Result<DownloadedUpdate> {
        let expected = required_sha256(update)?;
        let (url, referer) = if prefer_lanzou {
            match update.lanzou_url.as_deref() {
                Some(url) => {
                    let (direct, referer) =
                        zkit_lanzou::resolve(url, update.lanzou_password.as_deref())?;
                    (direct, referer)
                }
                None => return Err(Error::InvalidInput("该版本未提供蓝奏云下载".into())),
            }
        } else {
            (update.asset.browser_download_url.clone(), None)
        };
        let mut request = self.client.http.get(url);
        if let Some(referer) = referer {
            request = request.header(reqwest::header::REFERER, referer);
        }
        let mut response = request.send().await?;
        if !response.status().is_success() {
            return Err(Error::InvalidInput(format!(
                "下载失败：HTTP {}",
                response.status()
            )));
        }
        if let Some(parent) = destination.parent() {
            std::fs::create_dir_all(parent)?;
        }
        let mut file = std::fs::File::create(destination)?;
        let mut hash = sha2::Sha256::new();
        let mut size = 0u64;
        use sha2::Digest;
        while let Some(chunk) = response.chunk().await? {
            use std::io::Write;
            size += chunk.len() as u64;
            if update.asset.size > 0 && size > update.asset.size {
                let _ = std::fs::remove_file(destination);
                return Err(Error::InvalidInput("下载文件超出发布大小".into()));
            }
            hash.update(&chunk);
            file.write_all(&chunk)?;
        }
        drop(file);
        let actual = hex::encode(hash.finalize());
        if actual != expected {
            let _ = std::fs::remove_file(destination);
            return Err(Error::Checksum { expected, actual });
        }
        Ok(DownloadedUpdate {
            path: destination.to_path_buf(),
            sha256: actual,
            install: update.install.clone(),
        })
    }

    pub async fn verify_github_asset(&self, update: &Update, destination: &Path) -> Result<()> {
        let expected = required_sha256(update)?;
        let actual = sha256_file(destination)?;
        if actual == expected {
            Ok(())
        } else {
            Err(Error::Checksum { expected, actual })
        }
    }
}

/// 自动探测安装包：按平台匹配资产名，支持多种安装包类型（如 msi 与 exe）。
/// 优先顺序：Release 元数据 `installers.prefer` 指定 > 平台默认顺序（msi 优先）> 唯一候选。
/// 不在源代码中写死安装包类型，仅按资产实际存在情况与发布元数据决定。
pub fn select_asset(
    assets: &[Asset],
    platform: Platform,
    manifest: &ReleaseManifest,
) -> Result<(Asset, InstallerKind)> {
    let platform_key = platform.asset_pattern();
    let preferred = manifest
        .installers
        .get(platform_key)
        .and_then(|m| m.prefer.as_deref())
        .map(|s| s.to_ascii_lowercase());

    let mut order: Vec<InstallerKind> = platform.installer_kinds().to_vec();
    if let Some(ref prefer) = preferred
        && let Some(kind) = order.iter().position(|k| k.extension() == prefer)
    {
        let chosen = order.remove(kind);
        order.insert(0, chosen);
    }

    for kind in order {
        let mut candidates: Vec<_> = assets
            .iter()
            .filter(|asset| {
                let name = asset.name.to_ascii_lowercase();
                name.ends_with(&format!(".{}", kind.extension())) && name.contains(platform_key)
            })
            .collect();
        if candidates.len() == 1 {
            return Ok((candidates.remove(0).clone(), kind));
        }
        if candidates.len() > 1 {
            return Err(Error::InvalidInput(format!(
                "平台 {platform_key} 的 {} 安装包存在多个候选，无法确定唯一资产",
                kind.extension()
            )));
        }
    }
    Err(Error::NoMatchingAsset)
}

/// 取指定安装包类型的安装元数据：优先 `installers.kinds.<类型>`，回退旧的 `install.<平台>`。
fn install_for(
    manifest: &ReleaseManifest,
    platform: Platform,
    kind: InstallerKind,
) -> InstallMetadata {
    if let Some(spec) = manifest.installers.get(platform.asset_pattern())
        && let Some(meta) = spec.kinds.get(kind.extension())
    {
        return meta.clone();
    }
    manifest
        .install
        .get(platform.asset_pattern())
        .cloned()
        .unwrap_or_default()
}

pub fn parse_release_manifest(body: &str) -> Result<ReleaseManifest> {
    let Some(start) = body.find("```zkit-release") else {
        return Ok(ReleaseManifest::default());
    };
    let after = &body[start + "```zkit-release".len()..];
    let after = after.trim_start_matches(['\r', '\n', ' ']);
    let Some(end) = after.find("```") else {
        return Err(Error::InvalidInput("更新安装元数据未闭合".into()));
    };
    let json = after[..end].trim();
    if json.is_empty() {
        return Ok(ReleaseManifest::default());
    }
    Ok(serde_json::from_str(json)?)
}

pub fn required_sha256(update: &Update) -> Result<String> {
    let digest = update.asset.digest.as_deref().unwrap_or_default();
    let value = digest.strip_prefix("sha256:").unwrap_or(digest).trim();
    if value.len() != 64 || !value.as_bytes().iter().all(u8::is_ascii_hexdigit) {
        return Err(Error::InvalidInput(
            "发布资产缺少有效 SHA-256，拒绝安装".into(),
        ));
    }
    Ok(value.to_ascii_lowercase())
}

pub fn parse_lanzou(body: &str, platform: Platform) -> Option<(String, Option<String>)> {
    let label = match platform {
        Platform::WindowsX64 => "Windows",
        _ => "Android",
    };
    let re = regex::Regex::new(r"(?m)^\[蓝奏云-([^\]]+)\]\s*[：:]\s*(\S+)(?:\s*(?:提取码|提取密码|密码|pwd)\s*[：:]?\s*(\S+))?").ok()?;
    re.captures_iter(body)
        .find(|c| {
            c.get(1)
                .is_some_and(|m| m.as_str().eq_ignore_ascii_case(label))
        })
        .map(|c| {
            let url = c
                .get(2)
                .unwrap()
                .as_str()
                .trim_end_matches([')', '，', ',', '。'])
                .to_string();
            let password = c.get(3).map(|m| {
                m.as_str()
                    .trim_end_matches([')', '，', ',', '。'])
                    .to_string()
            });
            (url, password)
        })
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::{Read, Write};
    use std::net::TcpListener;

    #[test]
    fn missing_latest_release_means_no_update() {
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        let addr = listener.local_addr().unwrap();
        let server = std::thread::spawn(move || {
            let (mut stream, _) = listener.accept().unwrap();
            let mut buf = [0u8; 4096];
            let n = stream.read(&mut buf).unwrap();
            let request = String::from_utf8_lossy(&buf[..n]);
            assert!(request.starts_with("GET /repos/o/r/releases/latest "));
            let body = r#"{"message":"Not Found"}"#;
            write!(
                stream,
                "HTTP/1.1 404 Not Found\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                body.len(),
                body
            )
            .unwrap();
        });

        let runtime = tokio::runtime::Runtime::new().unwrap();
        let client = GitHubClient::with_api(format!("http://{addr}")).unwrap();
        let checker = UpdateChecker {
            client: &client,
            owner: "o".into(),
            repo: "r".into(),
            platform: Platform::AndroidArm64,
        };
        assert!(
            runtime
                .block_on(checker.latest("0.1.0", false))
                .unwrap()
                .is_none()
        );
        server.join().unwrap();
    }

    fn release(assets: Vec<Asset>) -> Release {
        Release {
            tag_name: "v1.2.0".into(),
            body: String::new(),
            html_url: "https://example.test".into(),
            assets,
            prerelease: false,
        }
    }
    fn parse_release_for_test(release: Release) -> Result<Update> {
        let client = GitHubClient::new().unwrap();
        let checker = UpdateChecker {
            client: &client,
            owner: "o".into(),
            repo: "r".into(),
            platform: Platform::WindowsX64,
        };
        checker.parse_release(release, false)
    }

    #[test]
    fn update_json_without_asset_name_deserializes() {
        let value = serde_json::json!({
            "version": "0.2.2",
            "notes": "",
            "release_url": "https://example.test",
            "asset": {"browser_download_url": "https://example.test/f.exe", "digest": "sha256:abc"},
            "installer_kind": "exe",
            "lanzou_url": null,
            "lanzou_password": null,
            "install": {}
        });
        let update: Update = serde_json::from_value(value).unwrap();
        assert_eq!(update.asset.name, "");
        assert_eq!(
            update.asset.browser_download_url,
            "https://example.test/f.exe"
        );
    }

    #[test]
    fn selects_exact_platform() {
        let assets = vec![
            asset("Z-Kit_android-arm64.apk"),
            asset("Z-Kit_windows-x64.exe"),
        ];
        let manifest = ReleaseManifest::default();
        let (selected, kind) = select_asset(&assets, Platform::WindowsX64, &manifest).unwrap();
        assert_eq!(selected.name, "Z-Kit_windows-x64.exe");
        assert_eq!(kind, InstallerKind::Exe);
        assert!(select_asset(&assets, Platform::AndroidX64, &manifest).is_err());
    }

    #[test]
    fn auto_detects_msi_and_exe_prefers_msi() {
        let assets = vec![
            asset("Z-Kit_windows-x64.exe"),
            asset("Z-Kit_windows-x64.msi"),
        ];
        let manifest = ReleaseManifest::default();
        let (selected, kind) = select_asset(&assets, Platform::WindowsX64, &manifest).unwrap();
        assert_eq!(selected.name, "Z-Kit_windows-x64.msi");
        assert_eq!(kind, InstallerKind::Msi);
    }

    #[test]
    fn manifest_prefer_overrides_default() {
        let assets = vec![
            asset("Z-Kit_windows-x64.exe"),
            asset("Z-Kit_windows-x64.msi"),
        ];
        let manifest: ReleaseManifest =
            serde_json::from_str(r#"{"installers":{"windows-x64":{"prefer":"exe","kinds":{}}}}"#)
                .unwrap();
        let (selected, kind) = select_asset(&assets, Platform::WindowsX64, &manifest).unwrap();
        assert_eq!(selected.name, "Z-Kit_windows-x64.exe");
        assert_eq!(kind, InstallerKind::Exe);
    }

    fn asset(name: &str) -> Asset {
        Asset {
            name: name.into(),
            browser_download_url: "x".into(),
            digest: None,
            size: 0,
        }
    }
    #[test]
    fn parses_lanzou_password() {
        assert_eq!(
            parse_lanzou(
                "[蓝奏云-Windows]: https://lanzoux.com/x 提取码：ab12",
                Platform::WindowsX64
            ),
            Some(("https://lanzoux.com/x".into(), Some("ab12".into())))
        );
    }
    #[test]
    fn install_args_come_only_from_release() {
        let body = "```zkit-release\n{\"installers\":{\"windows-x64\":{\"kinds\":{\"exe\":{\"silent_args\":[\"/VERYSILENT\"],\"restart_executable\":\"Z-Kit.exe\"}}}}}\n```";
        let manifest = parse_release_manifest(body).unwrap();
        let install = install_for(&manifest, Platform::WindowsX64, InstallerKind::Exe);
        assert_eq!(install.silent_args, vec!["/VERYSILENT"]);
        assert_eq!(install.restart_executable.as_deref(), Some("Z-Kit.exe"));
    }

    #[test]
    fn rejects_unsigned_release() {
        let asset = asset("Z-Kit_windows-x64.exe");
        let update = parse_release_for_test(release(vec![asset.clone()])).unwrap();
        assert!(required_sha256(&update).is_err());
        let mut asset = asset;
        asset.digest = Some("sha256:bad".into());
        assert!(select_asset(&[asset], Platform::WindowsX64, &ReleaseManifest::default()).is_ok());
    }

    #[test]
    fn default_install_metadata_is_empty() {
        assert!(parse_release_manifest("").unwrap().install.is_empty());
    }
}
