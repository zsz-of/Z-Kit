#[derive(Debug, thiserror::Error)]
pub enum Error {
    #[error("网络请求失败：{0}")]
    Network(#[from] reqwest::Error),
    #[error("数据解析失败：{0}")]
    Json(#[from] serde_json::Error),
    #[error("GitHub 返回错误 {status}：{message}")]
    GitHub { status: u16, message: String },
    #[error("{0}")]
    InvalidInput(String),
    #[error("{0}")]
    Io(#[from] std::io::Error),
    #[error("压缩包处理失败：{0}")]
    Zip(#[from] zip::result::ZipError),
    #[error("SHA-256 校验失败：期望 {expected}，实际 {actual}")]
    Checksum { expected: String, actual: String },
    #[error("没有匹配的更新安装包")]
    NoMatchingAsset,
    #[error("蓝奏云解析失败：{0}")]
    Lanzou(String),
}

pub type Result<T> = std::result::Result<T, Error>;
