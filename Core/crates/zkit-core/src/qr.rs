//! 二维码生成：核心只产出模块矩阵，渲染由平台层完成。
//! 收款链接一律由宿主传入，本模块不内置任何链接。

use qrcode::{Color, EcLevel, QrCode};
use serde::Serialize;

use crate::{Error, Result};

/// 行优先的二维码模块矩阵，0 = 白，1 = 黑。不含静区，平台渲染时自行留白。
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct QrMatrix {
    pub width: usize,
    pub modules: Vec<u8>,
}

impl QrMatrix {
    /// 取指定模块是否为深色；越界返回 false。
    pub fn is_dark(&self, x: usize, y: usize) -> bool {
        x < self.width && y < self.width && self.modules[y * self.width + x] == 1
    }
}

/// 由任意文本内容生成二维码矩阵（纠错级别 M）。
pub fn generate(content: &str) -> Result<QrMatrix> {
    if content.trim().is_empty() {
        return Err(Error::InvalidInput("二维码内容不能为空".into()));
    }
    let code = QrCode::with_error_correction_level(content, EcLevel::M)
        .map_err(|e| Error::InvalidInput(format!("二维码生成失败：{e}")))?;
    let width = code.width();
    let mut modules = Vec::with_capacity(width * width);
    for y in 0..width {
        for x in 0..width {
            modules.push(u8::from(code[(x, y)] == Color::Dark));
        }
    }
    Ok(QrMatrix { width, modules })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn generates_square_matrix() {
        let matrix = generate("https://example.com/sponsor").unwrap();
        assert!(matrix.width >= 21);
        assert_eq!(matrix.modules.len(), matrix.width * matrix.width);
        assert!(matrix.modules.contains(&1));
    }

    #[test]
    fn rejects_empty_content() {
        assert!(generate("  ").is_err());
    }

    #[test]
    fn different_content_differs() {
        let a = generate("weixin://sponsor/a").unwrap();
        let b = generate("weixin://sponsor/b").unwrap();
        assert_ne!(a.modules, b.modules);
    }
}
