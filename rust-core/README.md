# SmsForwarder Rust core (pilot)

This crate is the first step of a Rust migration, not a full rewrite of the
Android app. The Android UI, storage, services, HTTP stack and message
templating remain Kotlin.

## What moved to Rust

- ServerChan SendKey routing and validation (Max / ServerChan 3 / Turbo)
- SendKey redaction in request URLs
- The local sender allow-list (`TYPE_SERVERCHAN = 6`, `TYPE_SMS = 8`)

These are the security-sensitive pure functions with no Android dependencies.
Rust owns them on Android; the original Kotlin implementations remain as an
explicit fallback when the native library cannot be loaded (for example JVM
unit tests or unsupported ABIs).

## Layout

- `src/lib.rs` — pure logic, unit tests, and the JNI exports consumed by
  `ServerchanNative.kt`
- `../scripts/build-rust-core.ps1` — cross-compiles for `arm64-v8a` and copies
  `libsmsforwarder_core.so` into `app/src/main/jniLibs/arm64-v8a/`

The built `.so` is checked in so a normal Gradle build does not require a Rust
toolchain. Rebuild it after changing the crate.

## Build and test

Host tests:

```powershell
$env:CARGO_HOME = 'D:\H\工具\cargo'
$env:RUSTUP_HOME = 'D:\H\工具\rustup'
$env:TEMP = 'D:\H\tmp'; $env:TMP = $env:TEMP
cargo test --manifest-path rust-core\Cargo.toml --release
```

Android library (requires NDK 27.3.13750724 and the
`aarch64-linux-android` rust-std component):

```powershell
$env:ANDROID_HOME = 'D:\H\android-sdk'
.\scripts\build-rust-core.ps1
```

## Compatibility notes

- The Rust library is built against Android API 21 because NDK r27 no longer
  ships older sysroots. On API 19–20 the Kotlin fallback stays active.
- Error messages intentionally do not contain the raw SendKey or the Turbo
  fallback host.
- This is a pilot migration. A full Rust rewrite of the Android app is not
  attempted here; see the main README for the next candidate modules.

## Benchmark

Host microbenchmark results and methodology are in
[`benchmarks/REPORT.md`](../benchmarks/REPORT.md). Summary: pure Rust routing is
faster than Kotlin, but JNI string/exception overhead makes the integrated
path slower for these tiny functions. Do not expect an end-to-end speedup from
this pilot.
