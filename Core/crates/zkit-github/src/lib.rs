pub mod auth;
pub mod backup;
pub mod update;

use reqwest::{Client, header};
use serde::de::DeserializeOwned;
use std::time::Duration;
use zkit_core::{Error, Result};

pub const USER_AGENT: &str = concat!("Z-Kit/", env!("CARGO_PKG_VERSION"));
/// 网络请求超时。国内直连 GitHub 可能很慢，但必须有上限，否则界面会一直无响应。
const REQUEST_TIMEOUT: Duration = Duration::from_secs(30);
const CONNECT_TIMEOUT: Duration = Duration::from_secs(10);

#[derive(Clone)]
pub struct GitHubClient {
    http: Client,
    api: String,
}

impl GitHubClient {
    pub fn new() -> Result<Self> {
        Self::with_api("https://api.github.com")
    }

    pub fn with_api(api: impl Into<String>) -> Result<Self> {
        Ok(Self {
            http: Client::builder()
                .user_agent(USER_AGENT)
                .timeout(REQUEST_TIMEOUT)
                .connect_timeout(CONNECT_TIMEOUT)
                .build()?,
            api: api.into().trim_end_matches('/').to_string(),
        })
    }

    pub fn public(&self) -> Client {
        self.http.clone()
    }

    async fn request<T: DeserializeOwned>(
        &self,
        method: reqwest::Method,
        path: &str,
        token: &str,
        body: Option<serde_json::Value>,
    ) -> Result<T> {
        let mut request = self
            .http
            .request(method, format!("{}{path}", self.api))
            .header(header::ACCEPT, "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28");
        // 公开接口（如 releases/latest）没有 token：不能发空 Bearer，
        // GitHub 会把 Authorization: Bearer（空）当成无效凭据返回 401。
        if !token.is_empty() {
            request = request.bearer_auth(token);
        }
        if let Some(body) = body {
            request = request.json(&body);
        }
        let response = request.send().await?;
        self.decode(response).await
    }

    pub async fn get<T: DeserializeOwned>(&self, path: &str, token: &str) -> Result<T> {
        self.request(reqwest::Method::GET, path, token, None).await
    }

    pub async fn put<T: DeserializeOwned>(
        &self,
        path: &str,
        token: &str,
        body: serde_json::Value,
    ) -> Result<T> {
        self.request(reqwest::Method::PUT, path, token, Some(body))
            .await
    }

    pub async fn post<T: DeserializeOwned>(
        &self,
        path: &str,
        token: &str,
        body: serde_json::Value,
    ) -> Result<T> {
        self.request(reqwest::Method::POST, path, token, Some(body))
            .await
    }

    pub async fn delete(
        &self,
        path: &str,
        token: &str,
        body: Option<serde_json::Value>,
    ) -> Result<()> {
        let mut request = self
            .http
            .delete(format!("{}{path}", self.api))
            .header(header::ACCEPT, "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28");
        if !token.is_empty() {
            request = request.bearer_auth(token);
        }
        if let Some(body) = body {
            request = request.json(&body);
        }
        let response = request.send().await?;
        if response.status().is_success() {
            Ok(())
        } else {
            Err(self.error(response).await)
        }
    }

    async fn decode<T: DeserializeOwned>(&self, response: reqwest::Response) -> Result<T> {
        if !response.status().is_success() {
            return Err(self.error(response).await);
        }
        Ok(response.json().await?)
    }

    async fn error(&self, response: reqwest::Response) -> Error {
        let status = response.status().as_u16();
        let message = response.text().await.unwrap_or_default();
        let parsed = serde_json::from_str::<serde_json::Value>(&message).ok();
        let detail = parsed
            .and_then(|v| v.get("message").and_then(|m| m.as_str()).map(str::to_owned))
            .unwrap_or_else(|| {
                if message.is_empty() {
                    "GitHub 未提供错误详情".into()
                } else {
                    message
                }
            });
        Error::GitHub {
            status,
            message: detail,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::{Read, Write};
    use std::net::TcpListener;

    /// 公开接口（releases/latest）不能发空的 Bearer，否则 GitHub 返回 401。
    #[test]
    fn public_request_does_not_send_authorization_header() {
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        let addr = listener.local_addr().unwrap();
        let server = std::thread::spawn(move || {
            let (mut stream, _) = listener.accept().unwrap();
            let mut buf = [0u8; 4096];
            let n = stream.read(&mut buf).unwrap();
            let request = String::from_utf8_lossy(&buf[..n]).to_string();
            let body = r#"{"ok":true}"#;
            write!(
                stream,
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                body.len(),
                body
            )
            .unwrap();
            request
        });

        let runtime = tokio::runtime::Runtime::new().unwrap();
        let client = GitHubClient::with_api(format!("http://{addr}")).unwrap();
        let result: serde_json::Value = runtime.block_on(client.get("/test", "")).unwrap();
        assert_eq!(result["ok"], true);

        let request = server.join().unwrap().to_ascii_lowercase();
        assert!(
            !request.contains("authorization"),
            "公开请求不应携带 Authorization 头：{request}"
        );
    }
}
