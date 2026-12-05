use crate::GitHubClient;
use serde::{Deserialize, Serialize};
use std::time::Duration;
use zkit_core::{Error, Result};

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct User {
    pub login: String,
    pub name: Option<String>,
    pub avatar_url: String,
}

#[derive(Debug, Clone, Deserialize)]
pub struct DeviceCode {
    pub device_code: String,
    pub user_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
    pub interval: u64,
}

#[derive(Debug, Clone, Deserialize)]
struct TokenResponse {
    access_token: Option<String>,
    error: Option<String>,
}

/// ZKit 官方 OAuth App 的 Client ID（公开标识，非密钥）。Client ID 可随源码公开；
/// Device Flow 不需要 Client Secret，因此不存在密钥泄露风险。
pub const DEFAULT_CLIENT_ID: &str = "Ov23liRk2fK9gEwUwVwW";

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum AuthState {
    Authorized(String),
    SlowDown,
    Pending,
    Expired,
    Denied,
}

impl AuthState {
    /// 稳定的跨平台状态标识，不含 token 内容，供 FFI 序列化。
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Authorized(_) => "Authorized",
            Self::SlowDown => "SlowDown",
            Self::Pending => "Pending",
            Self::Expired => "Expired",
            Self::Denied => "Denied",
        }
    }
}

pub struct DeviceFlow<'a> {
    client: &'a GitHubClient,
    device: DeviceCode,
    client_id: String,
}

impl<'a> DeviceFlow<'a> {
    pub async fn start(client: &'a GitHubClient, client_id: impl Into<String>) -> Result<Self> {
        let client_id = client_id.into();
        let client_id = if client_id.trim().is_empty() {
            DEFAULT_CLIENT_ID.to_string()
        } else {
            client_id
        };
        let response = client
            .http
            .post("https://github.com/login/device/code")
            .header("Accept", "application/json")
            .json(&serde_json::json!({"client_id": client_id, "scope": "repo"}))
            .send()
            .await?;
        if !response.status().is_success() {
            return Err(Error::InvalidInput(
                "无法启动 GitHub 登录，请检查 OAuth Client ID".into(),
            ));
        }
        let device = response.json().await?;
        Ok(Self {
            client,
            device,
            client_id,
        })
    }

    pub fn user_code(&self) -> &str {
        &self.device.user_code
    }
    pub fn verification_uri(&self) -> &str {
        &self.device.verification_uri
    }
    pub fn device_code_for_bridge(&self) -> &str {
        &self.device.device_code
    }

    pub fn from_device_code(
        client: &'a GitHubClient,
        client_id: String,
        device_code: String,
        interval: u64,
    ) -> Result<Self> {
        let client_id = if client_id.trim().is_empty() {
            DEFAULT_CLIENT_ID.to_string()
        } else {
            client_id
        };
        Ok(Self {
            client,
            device: DeviceCode {
                device_code,
                user_code: String::new(),
                verification_uri: String::new(),
                expires_in: 900,
                interval,
            },
            client_id,
        })
    }

    pub async fn poll_token(&self) -> Result<AuthState> {
        self.poll().await
    }
    pub fn cached_token(&self) -> Option<&str> {
        None
    }

    pub async fn poll(&self) -> Result<AuthState> {
        let response = self
            .client
            .http
            .post("https://github.com/login/oauth/access_token")
            .header("Accept", "application/json")
            .json(&serde_json::json!({
                "client_id": self.client_id,
                "device_code": self.device.device_code,
                "grant_type": "urn:ietf:params:oauth:grant-type:device_code"
            }))
            .send()
            .await?;
        if !response.status().is_success() {
            return Err(Error::InvalidInput("GitHub 登录请求失败".into()));
        }
        let token: TokenResponse = response.json().await?;
        Ok(match token.error.as_deref() {
            Some("authorization_pending") => AuthState::Pending,
            Some("slow_down") => AuthState::SlowDown,
            Some("expired_token") => AuthState::Expired,
            Some("access_denied") => AuthState::Denied,
            Some(other) => return Err(Error::InvalidInput(format!("GitHub 登录失败：{other}"))),
            None => AuthState::Authorized(
                token
                    .access_token
                    .ok_or_else(|| Error::InvalidInput("GitHub 未返回访问令牌".into()))?,
            ),
        })
    }

    pub fn interval(&self) -> Duration {
        Duration::from_secs(self.device.interval.max(5))
    }
    pub fn expires_in(&self) -> Duration {
        Duration::from_secs(self.device.expires_in)
    }
}

pub async fn current_user(client: &GitHubClient, token: &str) -> Result<User> {
    client.get("/user", token).await
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn auth_state_serializes_without_token_leak() {
        assert_eq!(
            AuthState::Authorized("secret-token".into()).as_str(),
            "Authorized"
        );
        assert_eq!(AuthState::Pending.as_str(), "Pending");
        assert_eq!(AuthState::Denied.as_str(), "Denied");
    }

    #[tokio::test]
    async fn device_flow_exposes_browser_steps() {
        let client = GitHubClient::new().unwrap();
        let flow = DeviceFlow {
            client: &client,
            device: DeviceCode {
                device_code: "d".into(),
                user_code: "ABCD-EFGH".into(),
                verification_uri: "https://github.com/login/device".into(),
                expires_in: 900,
                interval: 5,
            },
            client_id: "id".into(),
        };
        assert_eq!(flow.user_code(), "ABCD-EFGH");
        assert!(flow.verification_uri().starts_with("https://github.com/"));
        assert_eq!(flow.interval(), Duration::from_secs(5));
    }
}
