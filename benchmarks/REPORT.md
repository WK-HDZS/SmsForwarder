# SmsForwarder Rust 核心试点：性能基准报告

日期：2026-12-22（Asia/Shanghai）

## 结论

**纯 Rust 核心的函数本体更快，但通过 JNI 接入 Android 实际调用路径后，反而比原 Kotlin 实现慢。**

- 纯 Rust 的 URL 构建比 Kotlin 快约 **1.9–3.0 倍**；非法 Max Key 的错误路径快约 **302 倍**（Rust 返回 `Err`，不构造 JVM 异常）。
- URL 脱敏纯 Rust 与 Kotlin 基本持平（约 **0.95–1.05 倍**）。
- 发送通道白名单纯 Rust 比 Kotlin 快约 **7–13 倍**。
- 但经过 JNI 后，URL 构建比 Kotlin 慢约 **5–8 倍**，脱敏慢约 **12–14 倍**，白名单慢约 **2 倍**。JNI 字符串转换和异常构造的成本压过了函数本体的收益。
- 按一次发送包含 1 次 URL 构建和 1 次脱敏估算，当前 JNI 路径约多 **4.2 µs/次**（仅两项差值，未计白名单和网络）。这相对网络请求耗时可以忽略，但**这不是端到端提速，纯性能上是负收益**。

如果目标是性能而不是语言统一，建议：这类极小函数不要跨 JNI；要么保留 Kotlin，要么把更重的整批逻辑（模板渲染、规则匹配等）整体放进 Rust，让一次 JNI 调用覆盖足够多的工作。

## 测试环境

| 项 | 值 |
|---|---|
| CPU | Intel Core i5-10210U @ 1.60GHz，4 核 / 8 线程 |
| OS | Windows 11 专业工作站版，10.0.26300，x64 |
| Rust | rustc 1.100.0，`opt-level = "s"`、LTO、`codegen-units = 1` |
| JVM | OpenJDK 64-Bit Server VM，Java 11.0.33.1（Gradle 测试 JVM） |
| Kotlin 路径 | `ServerchanUtils` 的实际 Kotlin 回退实现（JVM 上不加载 native 库） |
| Rust JNI 路径 | 同一 crate 编译的 Windows x64 `smsforwarder_core.dll`，加载进同一 JVM 后直接调用 `ServerchanNative` 的 native 方法 |
| Rust 纯函数路径 | `cargo run --release --example bench`，x86_64-pc-windows-gnu，无 JNI |

> 这是 **Windows x86_64 主机微基准**，不是 Android ARM64 真机或 ART 上的数据。没有在 Android 设备/模拟器上运行。

## 方法

- 每次测量先预热（测量迭代数的一半），再进行 7 轮计时，报告 7 轮的**中位数 ns/op**。
- JVM 每轮 200,000 次调用；纯 Rust 每轮 2,000,000 次调用。每轮用累计 hash 汇入 `volatile`/`black_box` 防止死代码消除。
- 输入为固定假数据：
  - Max：`scx-12345-AbCdEf`
  - Server酱³：`sctp12345tRustPilotDummy`
  - Turbo：`SCT12345TRustPilotDummy`
  - 非法 Max：`scx-0-abc`
- 每次调用包含返回字符串的分配和 hash 计算，和实际调用方拿到 URL/脱敏结果的成本一致。
- 原始数据：[rust-pure.csv](data/rust-pure.csv)、[jvm-jni.csv](data/jvm-jni.csv)。

## 结果

单位：纳秒/次（ns/op），越低越好。

| 操作 | Kotlin JVM | Rust 纯函数 | Rust 经 JNI | 纯 Rust 相对 Kotlin | JNI 相对 Kotlin |
|---|---:|---:|---:|---:|---:|
| `url_max` | 370.07 | 195.18 | 2047.34 | 快 1.90× | 慢 5.53× |
| `url_sc3` | 395.80 | 173.43 | 2368.42 | 快 2.28× | 慢 5.98× |
| `url_turbo` | 279.37 | 93.87 | 2252.98 | 快 2.98× | 慢 8.06× |
| `url_invalid_max` | 4043.01 | 13.39 | 20422.77 | 快 301.94× | 慢 5.05× |
| `redact_max` | 188.18 | 194.05 | 2680.40 | 慢 1.03× | 慢 14.24× |
| `redact_sc3` | 219.20 | 209.60 | 2691.91 | 快 1.05× | 慢 12.28× |
| `redact_turbo` | 181.32 | 191.17 | 2580.36 | 慢 1.05× | 慢 14.23× |
| `allowlist_6` | 11.18 | 0.84 | 21.34 | 快 13.31× | 慢 1.91× |
| `allowlist_8` | 9.25 | 0.85 | 21.81 | 快 10.88× | 慢 2.36× |
| `allowlist_3_rejected` | 8.19 | 1.12 | 21.28 | 快 7.31× | 慢 2.60× |

## 解读

1. **URL 构建**：Rust 纯函数的字符串处理和校验更省时间，Max/SC3/Turbo 都快约 2–3 倍。但 JNI 调用一次就增加约 1.7–2.0 µs，最终比 Kotlin 慢 5–8 倍。
2. **非法 Max Key**：Kotlin 需要构造 `IllegalArgumentException`（约 4.0 µs），Rust 纯函数只返回错误枚举（约 13 ns）。JNI 侧要把错误转成 Java 异常，实测约 20.4 µs，仍比 Kotlin 慢约 5 倍。
3. **脱敏**：两边都要分配新字符串，纯函数成本接近；JNI 的字符串往返使成本增加约 2.4–2.5 µs。
4. **白名单**：纯函数几乎只是位判断，Rust 明显更快；但 JNI 调用固定成本约 21 ns，而 Kotlin 内联后只需 8–11 ns，所以集成路径仍更慢。
5. **对真实发送的影响**：一次发送的绝大部分时间在网络 I/O、数据库和日志。上述 4.2 µs 的额外开销不会造成可感知延迟变化，但也说明本次 Rust 试点**没有性能收益**；它的价值主要在边界清晰、可单测、为后续更大块迁移做验证。

## 局限

- 不是 Android 真机/模拟器结果：ART 的 JNI、GC 和 ARM64 代码质量可能与 HotSpot/Windows 不同，绝对数值不可直接外推到手机。
- 只测了迁移的 3 个纯函数，不代表应用启动、界面、数据库、网络请求或完整推送延迟。
- 只有一轮、7 个计时样本，报告中位数；没有置信区间或 p95。JVM 的 JIT/GC 会带来噪声。
- JNI 路径绕过 Kotlin 的 `isAvailable` 守卫直接调用 native 方法，略偏乐观；真实路径还会多一次属性读取。
- 没有在 CI 中设置性能回归阈值；该 JUnit 基准默认跳过，避免拖慢普通单测。

## 复现

纯 Rust：

```powershell
$env:CARGO_HOME = 'D:\H\工具\cargo'
$env:RUSTUP_HOME = 'D:\H\工具\rustup'
$env:TEMP = 'D:\H\tmp'; $env:TMP = $env:TEMP
cargo run --manifest-path rust-core\Cargo.toml --release --example bench -- 2000000
```

Kotlin 与 JNI（需要先 `cargo build --release` 生成主机 DLL）：

```powershell
$env:RUN_SMSFORWARDER_BENCH = '1'
$env:SMSFORWARDER_RUST_DLL = 'D:\H\SmsForwarder\rust-core\target\release\smsforwarder_core.dll'
$env:SMSFORWARDER_BENCH_OUT = 'D:\H\SmsForwarder-bench\jvm-jni.csv'
$env:SMSFORWARDER_BENCH_ITERATIONS = '200000'
gradle :app:testDebugUnitTest --tests 'cn.ppps.forwarder.utils.sender.ServerchanBenchmarkTest' --no-daemon --console=plain -Pkotlin.incremental=false
```

测试代码：[ServerchanBenchmarkTest.kt](../app/src/test/kotlin/cn/ppps/forwarder/utils/sender/ServerchanBenchmarkTest.kt)、[bench.rs](../rust-core/examples/bench.rs)。
