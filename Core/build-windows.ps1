# 构建 rust 核心的 Windows C ABI 动态库并复制到 WinUI 3 Demo。
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    cargo build --release --package zkit-ffi
    if ($LASTEXITCODE -ne 0) { throw 'zkit-ffi 构建失败' }
} finally {
    Pop-Location
}
$source = Join-Path $PSScriptRoot 'target\release\zkit_ffi.dll'
$destination = Join-Path $PSScriptRoot '..\Windows\Z-Kit.Demo\zkit_ffi.dll'
Copy-Item $source $destination -Force
Write-Host "已生成 $destination"
