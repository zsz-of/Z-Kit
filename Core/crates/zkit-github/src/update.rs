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

impl Platform {
    pub fn asset_pattern(self) -> &'static str {
        match self {
            Self::WindowsX64 => "windows-x64",
            Self::AndroidArm64 => "android-arm64",
            Self::AndroidX64 => "android-x64_64",
        }
    }
    pub fn extension(self) -> &'static str {
        match self {
            Self::WindowsX64 => "exe",
            _ => "apk",
        }
    }
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Asset {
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

#[derive(Debug, Clone, Deserialize, Default)]
pub struct ReleaseManifest {
    #[serde(default)]
    pub install: std::collections::BTreeMap<String, InstallMetadata>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Update {
    pub version: String,
    pub notes: String,
    pub release_url: String,
    pub asset: Asset,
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
        let release: Release = self
            .client
            .get(
                &format!("/repos/{}/{}/releases/latest", self.owner, self.repo),
                "",
            )
            .await?;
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
        let asset = select_asset(&release.assets, self.platform)?;
        let lanzou = parse_lanzou(&release.body, self.platform);
        let install = parse_install_metadata(&release.body, self.platform)?;
        Ok(Update {
            version,
            notes: release.body,
            release_url: release.html_url,
            asset,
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

pub fn select_asset(assets: &[Asset], platform: Platform) -> Result<Asset> {
    let candidates: Vec<_> = assets
        .iter()
        .filter(|asset| {
            let name = asset.name.to_ascii_lowercase();
            name.ends_with(&format!(".{}", platform.extension()))
                && name.contains(platform.asset_pattern())
        })
        .collect();
    if candidates.len() != 1 {
        return Err(Error::NoMatchingAsset);
    }
    Ok(candidates[0].clone())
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

/// 发布者在 Release 正文放置一个 fenced JSON 块，例如：
/// ```zkit-release
/// {"install":{"windows-x64":{"silent_args":["/VERYSILENT","/SUPPRESSMSGBOXES"],"restart_executable":"ZKit.exe"}}}
/// ```
pub fn parse_install_metadata(body: &str, platform: Platform) -> Result<InstallMetadata> {
    let key = platform.asset_pattern();
    let Some(start) = body.find("```zkit-release") else {
        return Ok(InstallMetadata::default());
    };
    let after = &body[start + "```zkit-release".len()..];
    let after = after.trim_start_matches(['\r', '\n', ' ']);
    let Some(end) = after.find("```") else {
        return Err(Error::InvalidInput("更新安装元数据未闭合".into()));
    };
    let json = after[..end].trim();
    if json.is_empty() {
        return Ok(InstallMetadata::default());
    }
    let manifest: ReleaseManifest = serde_json::from_str(json)?;
    Ok(manifest.install.get(key).cloned().unwrap_or_default())
}

#[cfg(test)]
mod tests {
    use super::*;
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
    fn selects_exact_platform() {
        let assets = vec![
            Asset {
                name: "ZKit_android-arm64.apk".into(),
                browser_download_url: "x".into(),
                digest: None,
                size: 0,
            },
            Asset {
                name: "ZKit_windows-x64.exe".into(),
                browser_download_url: "x".into(),
                digest: None,
                size: 0,
            },
        ];
        assert_eq!(
            select_asset(&assets, Platform::WindowsX64).unwrap().name,
            "ZKit_windows-x64.exe"
        );
        assert!(select_asset(&assets, Platform::AndroidX64).is_err());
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
        let body = "```zkit-release\n{\"install\":{\"windows-x64\":{\"silent_args\":[\"/S\"],\"restart_executable\":\"ZKit.exe\"}}}\n```";
        let install = parse_install_metadata(body, Platform::WindowsX64).unwrap();
        assert_eq!(install.silent_args, vec!["/S"]);
        assert_eq!(install.restart_executable.as_deref(), Some("ZKit.exe"));
    }
    #[test]
    fn rejects_unsigned_release() {
        let asset = Asset {
            name: "ZKit_windows-x64.exe".into(),
            browser_download_url: "x".into(),
            digest: None,
            size: 0,
        };
        let update = parse_release_for_test(release(vec![asset.clone()])).unwrap();
        assert!(required_sha256(&update).is_err());
        let mut asset = asset;
        asset.digest = Some("sha256:bad".into());
        assert!(select_asset(&[asset], Platform::WindowsX64).is_ok());
    }
    #[test]
    fn default_silent_arg_is_s() {
        assert!(
            parse_install_metadata("", Platform::WindowsX64)
                .unwrap()
                .silent_args
                .is_empty()
        );
    }
}
