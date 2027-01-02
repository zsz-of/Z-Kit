# Z-Kit

> 跨平台组件库：GitHub 账户登录、私有仓库数据/设置备份，以及双平台应用内更新。

开发者：zsz

当前版本：v0.5.0（Android 0.5.0；Windows Demo 仍为 0.2.3，v0.5.0 发布沿用 v0.2.3 已验证的二进制）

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
| Android | Android 13 (API 33) | Kotlin + Jetpack Compose Material 3，需要 JDK 21 + Android SDK 37.1 + NDK 27.1.12297006 |
| 核心库 | Rust 1.88+ | 通过 cargo 构建 |

## 下载安装

仓库不提交构建产物；安装包请到 [Releases](https://github.com/zsz-of/Z-Kit/releases) 下载（Windows 提供 EXE / MSI，Android 提供 APK），或按“运行方式”从源码构建 Demo。

## 项目简介

Z-Kit 将登录、备份、更新这三类通用能力下沉到一个 Rust 核心，平台层只负责界面、凭据安全存储与安装动作。

- **Core**：Rust 工作区，包含领域模型、GitHub 客户端、备份管理、更新检查与蓝奏云解析。
- **Windows**：WinUI 3 Demo，通过 C ABI 调用核心，使用 DPAPI 保管令牌。
- **Android**：Kotlin + Compose Material 3 Demo，通过 JNI 调用 Rust 核心；支持 GitHub / 蓝奏云双渠道下载与系统安装器安装。

核心入口：`Core/crates/zkit-ffi/src/lib.rs`（跨平台 C ABI）、`Core/crates/zkit-github/src/lib.rs`（GitHub 客户端）。

## 功能特性

| 功能 | 说明 | 依赖 |
|---|---|---|
| GitHub 登录 | OAuth Device Flow，显示头像与用户名，令牌不落明文 | GitHub OAuth App |
| 私有备份仓库 | 首次使用自动创建当前账户下的私有仓库 | `repo` 权限 |
| 备份上传 | 接收任意文件（单文件上限 90 MB），带备注上传，计算 SHA-256；ZIP 支持解压恢复 | 核心库 |
| 备份列表 | 列出全部备份的时间、大小、格式与备注 | GitHub Contents API |
| 备份获取 | 下载并校验完整性；ZIP 可安全解压防路径穿越，其他文件原样下载 | 核心库 |
| 备注与删除 | 修改备份备注、删除指定备份 | GitHub Contents API |
| 更新检查 | 读取 Release，语义化版本比较，按平台匹配安装包 | GitHub Releases API |
| 完整性校验 | SHA-256 完全一致才允许安装 | Release 资产摘要 |
| 静默安装参数 | 从 Release 元数据读取，Windows 静默安装后重启应用 | Release 元数据 |
| 蓝奏云加速 | 解析带提取码的分享页获取直链，失败自动回退 GitHub | 蓝奏云分享链接 |

## OAuth Client ID 与备份数据互通

- **Client ID 按平台分开**：正式发布时，手机版本与桌面版本应各自注册独立的 GitHub OAuth App 并使用各自的 Client ID，不要共用一个。当前 Demo 为方便体验，两个平台临时共用同一个 Client ID，仅用于演示，不代表正式配置。
- **备份数据可以互通**：备份仓库名固定为 `zkit-backup-<登录名>`，内部按 `app_id` 分目录（当前 Demo 两端均为 `zkit-demo`，即 `backups/zkit-demo/`）。只要两个平台使用**相同的 `app_id`（备份文件夹名）**，备份数据即可互相读取与恢复；`app_id` 目前在两端 Demo 中分别是 `ZKitRepository.AppId`（Windows）与 `ZKitRepository.APP_ID`（Android）常量，改它即可隔离不同客户端的备份。
- **Client ID 配置位置**：桌面端放在程序目录 `host-config.json` 的 `ClientId`（源码树 `Windows/Z-Kit.Demo/host-config.json`，模板 `host-config.example.json`）；Android 放在 `android/app/src/main/assets/host-config.json` 的 `ClientId`（模板同目录 `host-config.example.json`）。字段是公开的 OAuth 标识（Device Flow 无需 Secret）。Android 登录页的「高级：自定义 Client ID（可选）」可覆盖并保存到安全存储，留空保存即恢复宿主配置；Windows 当前只能修改配置文件。`host-config.json` 与 `local.properties` 均被 gitignore，不入库。

## 目录结构

```text
Core/
├── crates/
│   ├── zkit-core/      # 模型、错误、ZIP 安全解压、哈希
│   ├── zkit-github/    # OAuth、备份、更新
│   ├── zkit-lanzou/    # 蓝奏云直链解析
│   ├── zkit-ffi/       # 跨平台 C ABI（Windows）
│   └── zkit-android/   # Android JNI 桥
Windows/Z-Kit.Demo/      # WinUI 3 示例
Android/                 # Kotlin + Compose Material 3 示例
```

从源码恢复开发环境：

1. 安装 Rust 1.88+，执行 `cargo fetch --manifest-path Core/Cargo.toml`。
2. Windows：安装 .NET 10 与 Windows SDK，用 `dotnet build` 构建 `Windows/Z-Kit.Demo`；首次运行前按 `host-config.example.json` 准备程序目录的 `host-config.json`。
3. Android：安装 JDK 21、Android SDK 37.1 与 NDK `27.1.12297006`；构建前按 `host-config.example.json` 准备 `app/src/main/assets/host-config.json`，并准备本机 `local.properties`（两者被 gitignore，干净工作树需先从已有开发检出复制或按模板创建）。在 `android/` 执行 `./gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`；Rust JNI `.so` 由 `Core/build-android.ps1` 构建并复制到 `app/src/main/jniLibs/`。详见 [android/README.md](android/README.md)。

## 运行方式

核心库验证：

```bash
cd Core
cargo fmt --check
cargo clippy --workspace --all-targets -- -D warnings
cargo test --workspace
```

Demo 需要配置 GitHub OAuth App 的 Client ID：按上文放置各平台的 `host-config.json`（模板见 `host-config.example.json`），随后在界面中完成设备码授权。令牌通过各平台安全存储保存，不会写入仓库。

## 开源引用

| 项目 | 用途 | 仓库链接 |
|---|---|---|
| reqwest | HTTPS 客户端 | https://github.com/seanmonstar/reqwest |
| zip | ZIP 打包与解压 | https://github.com/zip-rs/zip2 |
| serde | 数据序列化 | https://github.com/serde-rs/serde |
| tokio | 异步运行时 | https://github.com/tokio-rs/tokio |
| UniGetUI | 软件包备份交互参考 | https://github.com/Devolutions/UniGetUI |
| ZLC | 更新与蓝奏云解析参考 | https://github.com/zsz-of/ZLC |

