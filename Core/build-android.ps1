# 构建 Rust 核心的 Android JNI 桥与 C ABI 动态库（供 Flutter dart:ffi 使用）。
# Android 15+ 16 KB 页面：所有 .so 的 LOAD 段按 16384 字节对齐。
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
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = Join-Path $toolchain 'aarch64-linux-android33-clang.cmd'
$env:CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER = Join-Path $toolchain 'x86_64-linux-android33-clang.cmd'
$env:CC_aarch64_linux_android = Join-Path $toolchain 'aarch64-linux-android33-clang.cmd'
$env:CC_x86_64_linux_android = Join-Path $toolchain 'x86_64-linux-android33-clang.cmd'
$env:AR_aarch64_linux_android = Join-Path $toolchain 'llvm-ar.exe'
$env:AR_x86_64_linux_android = Join-Path $toolchain 'llvm-ar.exe'
$env:PATH = "$toolchain;$env:PATH"
$env:RUSTFLAGS = ($env:RUSTFLAGS + ' -C link-arg=-Wl,-z,max-page-size=16384').Trim()

Write-Host "Using NDK: $ndkVersion"
Push-Location $PSScriptRoot
try {
    # Flutter dart:ffi 直接加载 C ABI：libzkit_ffi.so，构建后复制进 jniLibs。
    cargo build --release --package zkit-ffi --target aarch64-linux-android
    if ($LASTEXITCODE -ne 0) { throw 'aarch64 zkit-ffi build failed' }
    cargo build --release --package zkit-ffi --target x86_64-linux-android
    if ($LASTEXITCODE -ne 0) { throw 'x86_64 zkit-ffi build failed' }

    $jni = Join-Path $PSScriptRoot '..\android\android\app\src\main\jniLibs'
    $targets = @{
        'aarch64-linux-android' = 'arm64-v8a'
        'x86_64-linux-android' = 'x86_64'
    }
    foreach ($triple in $targets.Keys) {
        $src = Join-Path $PSScriptRoot "target\$triple\release\libzkit_ffi.so"
        $dstDir = Join-Path $jni $targets[$triple]
        New-Item -ItemType Directory -Path $dstDir -Force | Out-Null
        Copy-Item -LiteralPath $src -Destination (Join-Path $dstDir 'libzkit_ffi.so') -Force
        Write-Host "Copied $triple libzkit_ffi.so to $dstDir"
    }
} finally {
    Pop-Location
}
