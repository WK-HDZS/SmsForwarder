param(
    [string]$NdkVersion = "27.3.13750724",
    [string]$ApiLevel = "21"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$core = Join-Path $root "rust-core"

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { "" }
if (-not $sdk) {
    throw "Set ANDROID_HOME or ANDROID_SDK_ROOT to the Android SDK directory."
}

$ndk = Join-Path $sdk "ndk\$NdkVersion"
if (-not (Test-Path $ndk)) {
    throw "Android NDK $NdkVersion was not found at $ndk. Install it with: sdkmanager --sdk_root=$sdk 'ndk;$NdkVersion'"
}

$bin = Join-Path $ndk "toolchains\llvm\prebuilt\windows-x86_64\bin"
$clang = Get-ChildItem $bin -Filter "aarch64-linux-android$ApiLevel-clang.cmd" -ErrorAction SilentlyContinue |
    Select-Object -First 1
if (-not $clang) {
    throw "No aarch64-linux-android$ApiLevel-clang.cmd under $bin"
}

if (-not $env:CARGO_HOME) { $env:CARGO_HOME = "D:\H\工具\cargo" }
if (-not $env:RUSTUP_HOME) { $env:RUSTUP_HOME = "D:\H\工具\rustup" }
if (-not $env:TEMP) { $env:TEMP = "D:\H\tmp" }
if (-not $env:TMP) { $env:TMP = $env:TEMP }

$cargo = Join-Path $env:CARGO_HOME "bin\cargo.exe"
if (-not (Test-Path $cargo)) { $cargo = "cargo" }

$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = $clang.FullName
$env:CC_aarch64_linux_android = $clang.FullName
$env:AR_aarch64_linux_android = (Join-Path $bin "llvm-ar.exe")

& $cargo build --manifest-path (Join-Path $core "Cargo.toml") --release --target aarch64-linux-android
if ($LASTEXITCODE -ne 0) { throw "cargo build failed with exit code $LASTEXITCODE" }

$so = Join-Path $core "target\aarch64-linux-android\release\libsmsforwarder_core.so"
if (-not (Test-Path $so)) { throw "Missing build output: $so" }

$destDir = Join-Path $root "app\src\main\jniLibs\arm64-v8a"
New-Item -ItemType Directory -Force -Path $destDir | Out-Null
Copy-Item $so (Join-Path $destDir "libsmsforwarder_core.so") -Force
Write-Host "Installed libsmsforwarder_core.so ($((Get-Item $so).Length) bytes) into $destDir"
