pub mod auth;
pub mod backup;
pub mod update;

use reqwest::{Client, header};
use serde::de::DeserializeOwned;
use zkit_core::{Error, Result};

pub const USER_AGENT: &str = concat!("ZKit/", env!("CARGO_PKG_VERSION"));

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
            http: Client::builder().user_agent(USER_AGENT).build()?,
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
            .bearer_auth(token)
            .header(header::ACCEPT, "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28");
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
            .bearer_auth(token)
            .header(header::ACCEPT, "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28");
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
