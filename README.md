# Z-Kit

> 跨平台组件库：GitHub 账户登录、私有仓库数据/设置备份，以及双平台应用内更新。

开发者：zsz

当前版本：v0.3.0

## 许可证

本程序基于 **GNU General Public License v3.0 (GPLv3)** 开源协议发布。

Copyright (C) 2026 zsz

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

本程序分发时附带希望其有用的保证，但不提供任何担保；甚至不提供适销性或特定用途适用性的默示担保。详见 [LICENSE](LICENSE)。

---

## 系统要求

| 平台 | 最低版本 | 说明 |
|---|---|---|
| Windows | Windows 10 64 位 | WinUI 3 Demo，需要 .NET 10 与 Windows SDK |
| Android | Android 13 (API 33) | Flutter 3.41+ Demo，需要 JDK 17 + Android SDK 37 + NDK 27.1.12297006 |
| 核心库 | Rust 1.88+ | 通过 cargo 构建 |

## 下载安装

本项目是组件库与示例源码，不直接提供安装包。请在 [Releases](https://github.com/zsz-of/Z-Kit/releases) 获取版本说明，或按“运行方式”从源码构建 Demo。

## 项目简介

Z-Kit 将登录、备份、更新这三类通用能力下沉到一个 Rust 核心，平台层只负责界面、凭据安全存储与安装动作。

- **Core**：Rust 工作区，包含领域模型、GitHub 客户端、备份管理、更新检查与蓝奏云解析。
- **Windows**：WinUI 3 Demo，通过 C ABI 调用核心，使用 DPAPI 保管令牌。
- **Android**：Flutter + liquid_glass_widgets Demo，通过 dart:ffi 直接调用 Rust C ABI（`libzkit_ffi.so`）；支持 GitHub / 蓝奏云双渠道下载与系统安装器安装。

核心入口：`Core/crates/zkit-ffi/src/lib.rs`（跨平台 C ABI）、`Core/crates/zkit-github/src/lib.rs`（GitHub 客户端）。

## 功能特性

| 功能 | 说明 | 依赖 |
|---|---|---|
| GitHub 登录 | OAuth Device Flow，显示头像与用户名，令牌不落明文 | GitHub OAuth App |
| 私有备份仓库 | 首次使用自动创建当前账户下的私有仓库 | `repo` 权限 |
| 备份上传 | 接收 `.zip` / `.json` 文件，带备注上传，计算 SHA-256 | 核心库 |
| 备份列表 | 列出全部备份的时间、大小、格式与备注 | GitHub Contents API |
| 备份获取 | 下载并校验完整性，ZIP 安全解压防路径穿越 | 核心库 |
| 备注与删除 | 修改备份备注、删除指定备份 | GitHub Contents API |
| 更新检查 | 读取 Release，语义化版本比较，按平台匹配安装包 | GitHub Releases API |
| 完整性校验 | SHA-256 完全一致才允许安装 | Release 资产摘要 |
| 静默安装参数 | 从 Release 元数据读取，Windows 静默安装后重启应用 | Release 元数据 |
| 蓝奏云加速 | 解析带提取码的分享页获取直链，失败自动回退 GitHub | 蓝奏云分享链接 |

## OAuth Client ID 与备份数据互通

- **Client ID 按平台分开**：正式发布时，手机版本与桌面版本应各自注册独立的 GitHub OAuth App 并使用各自的 Client ID，不要共用一个。当前 Demo 为方便体验，两个平台临时共用同一个 Client ID，仅用于演示，不代表正式配置。
- **备份数据可以互通**：备份仓库名固定为 `zkit-backup-<登录名>`，内部按 `app_id` 分目录（当前 Demo 两端均为 `zkit-demo`，即 `backups/zkit-demo/`）。只要两个平台使用**相同的 `app_id`（备份文件夹名）**，备份数据即可互相读取与恢复；`app_id` 目前在两端 Demo 中分别是 `ZKitRepository.AppId`（Windows）与 `ZKitRepository.APP_ID`（Android）常量，改它即可隔离不同客户端的备份。
- **Client ID 配置位置**：桌面端放在程序目录 `host-config.json` 的 `ClientId`；Android 放在 `android/assets/host-config.json` 的 `ClientId`。字段是公开的 OAuth 标识（Device Flow 无需 Secret），用户也可在界面「高级」中覆盖。

## 目录结构

```text
Core/
├── crates/
│   ├── zkit-core/      # 模型、错误、ZIP 安全解压、哈希
│   ├── zkit-github/    # OAuth、备份、更新
│   ├── zkit-lanzou/    # 蓝奏云直链解析
│   └── zkit-ffi/       # 跨平台 C ABI
Windows/Z-Kit.Demo/      # WinUI 3 示例
Android/                 # Flutter + liquid_glass_widgets 示例（Dart + dart:ffi）
```

从源码恢复开发环境：

1. 安装 Rust 1.88+，执行 `cargo fetch --manifest-path Core/Cargo.toml`。
2. Windows：安装 .NET 10 与 Windows SDK，用 `dotnet build` 构建 `Windows/Z-Kit.Demo`。
3. Android：安装 Flutter 3.41+（Dart 3.11+）、JDK 17、Android SDK 37 与 NDK `27.1.12297006`；在 `android/` 执行 `flutter pub get`、`flutter analyze`、`flutter test`、`flutter build apk --debug`。Rust `.so` 由 `Core/build-android.ps1` 构建并复制到 `android/android/app/src/main/jniLibs/`。

## 运行方式

核心库验证：

```bash
cd Core
cargo fmt --check
cargo clippy --workspace --all-targets -- -D warnings
cargo test --workspace
```

Demo 需要配置 GitHub OAuth App 的 Client ID（见各平台示例说明），随后在界面中完成设备码授权。令牌通过各平台安全存储保存，不会写入仓库。

## 开源引用

| 项目 | 用途 | 仓库链接 |
|---|---|---|
| reqwest | HTTPS 客户端 | https://github.com/seanmonstar/reqwest |
| zip | ZIP 打包与解压 | https://github.com/zip-rs/zip2 |
| serde | 数据序列化 | https://github.com/serde-rs/serde |
| tokio | 异步运行时 | https://github.com/tokio-rs/tokio |
| UniGetUI | 软件包备份交互参考 | https://github.com/Devolutions/UniGetUI |
| ZLC | 更新与蓝奏云解析参考 | https://github.com/zsz-of/ZLC |
