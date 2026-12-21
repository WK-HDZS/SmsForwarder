# SmsForwarder Rust core

This crate is an incremental Rust migration of pure logic in the Android app.
The Android UI, storage, services and HTTP stack remain Kotlin.

## What lives in Rust

- ServerChan SendKey routing/validation, redaction and the local sender allow-list.
  Their JNI exports stay available for tests and experiments, but the Android
  hot path now uses the Kotlin implementations again: the earlier benchmark
  showed that JNI overhead made these tiny functions slower.
- **Ordered message-template rendering** (`src/render.rs`): one JNI call renders
  both the title and content for a message send. Kotlin resolves Android
  resources and dynamic values, selects the template and passes an ordered
  `tag -> value` list. Rust applies all literal, ASCII-case-insensitive
  replacements in the same order as the original chained Kotlin replacements.

## Message-template protocol

Kotlin bridge: `app/src/main/kotlin/cn/ppps/forwarder/utils/template/TemplateNative.kt`.

Request JSON (`schemaVersion = 1`):

```json
{
  "schemaVersion": 1,
  "titleTemplate": "{{FROM}}",
  "contentTemplate": "{{FROM}} / {{SMS}}",
  "tagValues": [{"tag": "{{FROM}}", "value": "10086"}],
  "regexReplace": ""
}
```

Success response: `{"status":"ok","title":"...","content":"..."}`.

Fallback response: `{"status":"fallback","reason":"..."}` with a fixed reason
code (`unsupported_regex`, `unsupported_tag`, `unsupported_schema` or
`invalid_request`). The caller falls back to the original Kotlin renderer for
the whole title/content pair whenever Rust returns fallback, returns null or
fails. Kotlin performs final `trim()` on both implementations so whitespace
semantics remain identical.

### Deliberate boundaries

- Requests with non-empty `regexReplace`, any `###` tag-regex marker in a
  template/tag value, non-ASCII tags, a wrong schema version, or malformed JSON
  use fallback. Java regex semantics are not silently approximated by Rust.
- Kotlin rejects unpaired UTF-16 surrogates before calling JNI, so Rust only
  receives valid UTF-8.
- The JNI entry wraps parsing/rendering in `catch_unwind` and converts panics
  to null (Kotlin fallback). Error/fallback reasons never echo input text.
- API 19–20 and JVM unit tests keep using Kotlin. The library targets API 21+
  on `arm64-v8a` only.

## Layout

- `src/lib.rs` — routing/regex-free template wiring, JNI exports and routing tests
- `src/render.rs` — template DTOs, ordered renderer, fallback guards and tests
- `examples/bench.rs` — host microbenchmark for the original routing functions
- `../scripts/build-rust-core.ps1` — cross-compiles for `arm64-v8a` and copies
  `libsmsforwarder_core.so` into `app/src/main/jniLibs/arm64-v8a/`

The built `.so` is checked in so a normal Gradle build does not require Rust.
Rebuild it after changing the crate.

## Build and test

Host tests (offline works when the Cargo cache has `serde`/`serde_json`):

```powershell
$env:CARGO_HOME = 'D:\H\工具\cargo'
$env:RUSTUP_HOME = 'D:\H\rustup'   # ASCII host toolchain; has Android target linked
$env:TEMP = 'D:\H\tmp'; $env:TMP = $env:TEMP
cargo test --manifest-path rust-core\Cargo.toml --release --offline
cargo build --manifest-path rust-core\Cargo.toml --release --offline
```

Android library (NDK 27.3.13750724 + `aarch64-linux-android` rust-std):

```powershell
$env:ANDROID_HOME = 'D:\H\android-sdk'
.\scripts\build-rust-core.ps1
```

Host JNI smoke (JVM, Windows DLL):

```powershell
$env:SMSFORWARDER_RUST_DLL = 'D:\H\SmsForwarder\rust-core\target\release\smsforwarder_core.dll'
# run :app:testDebugUnitTest; TemplateRenderNativeTest is skipped without this variable
```

## Benchmarks and validation

Earlier host benchmarks (`../benchmarks/REPORT.md`) showed the tiny standalone
JNI functions were slower than Kotlin, which is why they are no longer the
default Android path. The coarser template-rendering call still needs Android
ART/device measurements before making performance claims; host unit tests validate
protocol/fallback/ordering only. The arm64 `.so` exports both the legacy JNI
symbols and `Java_cn_ppps_forwarder_utils_template_TemplateNative_renderForSend`.
