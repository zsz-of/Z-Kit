# Z-Kit Android Demo

Kotlin + Jetpack Compose + Material 3（MD3）示例，通过 JNI 调用 Rust 核心，不使用 Flutter/Dart。

## 环境要求

- JDK 21
- Android SDK 37.1（`minSdk 33`，`compileSdk/targetSdk 37`）
- Android NDK `27.1.12297006`
- Rust 1.88+ 及 `aarch64-linux-android`、`x86_64-linux-android` 目标
- PowerShell（`Core/build-android.ps1` 由 Gradle 在 `preBuild` 阶段执行）

## 构建与验证

在 `android/` 目录执行：

```powershell
./gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

`preBuild` 会先调用 `Core/build-android.ps1` 构建 Rust JNI 库，并复制到 `app/src/main/jniLibs/`（`arm64-v8a`、`x86_64`）。Debug APK 输出到 `app/build/outputs/apk/debug/`。

## 私有配置

以下两个文件被 `.gitignore` 忽略，仓库只保留 `host-config.example.json` 模板：

- `local.properties`：本机 Android SDK 路径
- `app/src/main/assets/host-config.json`：OAuth Client ID、更新源、作者与赞助链接

从干净 worktree 构建前，先从已有开发检出复制这两个文件；缺少 `host-config.json` 时应用仍可能构建成功，但 Client ID、更新源等配置会为空。不要把真实配置提交到仓库。
