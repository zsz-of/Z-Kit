# 构建 Android JNI 动态库。NDK 路径从 ANDROID_HOME / ANDROID_SDK_ROOT 或默认位置推断。
$ErrorActionPreference = 'Stop'

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if (-not (Test-Path $sdk)) { throw "未找到 Android SDK：$sdk" }

$ndkRoot = Join-Path $sdk 'ndk'
if (-not (Test-Path $ndkRoot)) { throw "未找到 NDK：$ndkRoot" }
$preferred = Join-Path $ndkRoot '27.1.12297006'
if (Test-Path $preferred) {
    $ndkVersion = $preferred
} else {
    $ndkVersion = (Get-ChildItem -Directory $ndkRoot | Sort-Object Name -Descending | Select-Object -First 1).FullName
}
if (-not $ndkVersion) { throw "NDK 目录为空：$ndkRoot" }

$toolchain = Join-Path $ndkVersion 'toolchains\llvm\prebuilt\windows-x86_64\bin'
# minSdk 33，使用 API 33 的 clang 包装，避免链接到更低 API。
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = Join-Path $toolchain 'aarch64-linux-android33-clang.cmd'
$env:CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER = Join-Path $toolchain 'x86_64-linux-android33-clang.cmd'
$env:CC_aarch64_linux_android = Join-Path $toolchain 'aarch64-linux-android33-clang.cmd'
$env:CC_x86_64_linux_android = Join-Path $toolchain 'x86_64-linux-android33-clang.cmd'
$env:AR_aarch64_linux_android = Join-Path $toolchain 'llvm-ar.exe'
$env:AR_x86_64_linux_android = Join-Path $toolchain 'llvm-ar.exe'
$env:PATH = "$toolchain;$env:PATH"

# Android 15+ 16 KB 页面：Rust JNI 库的 LOAD 段按 16384 字节对齐。
$env:RUSTFLAGS = ($env:RUSTFLAGS + ' -C link-arg=-Wl,-z,max-page-size=16384').Trim()

Write-Host "Using NDK: $ndkVersion"
Push-Location $PSScriptRoot
try {
    cargo build --release --package zkit-android --target aarch64-linux-android
    if ($LASTEXITCODE -ne 0) { throw 'aarch64 build failed' }
    cargo build --release --package zkit-android --target x86_64-linux-android
    if ($LASTEXITCODE -ne 0) { throw 'x86_64 build failed' }
} finally {
    Pop-Location
}
