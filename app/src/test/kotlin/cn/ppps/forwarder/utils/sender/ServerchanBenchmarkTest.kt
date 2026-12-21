package cn.ppps.forwarder.utils.sender

import cn.ppps.forwarder.utils.isSupportedSenderType
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Host JVM microbenchmark for the Rust core pilot.
 *
 * Skipped during normal unit-test runs. Enable with environment variables:
 * RUN_SMSFORWARDER_BENCH=1
 * SMSFORWARDER_RUST_DLL=<path to host smsforwarder_core.dll>
 * SMSFORWARDER_BENCH_OUT=<optional CSV output path>
 */
class ServerchanBenchmarkTest {

    private val iterations = System.getenv("SMSFORWARDER_BENCH_ITERATIONS")?.toIntOrNull() ?: 2_000_000
    private val rounds = 7
    private val results = ArrayList<String>()

    @Volatile
    private var sink: Long = 0

    private fun bench(name: String, op: () -> Long) {
        val warmup = (iterations / 2).coerceAtLeast(1_000)
        var acc = 0L
        repeat(warmup) { acc = acc * 31 + op() }
        sink = sink xor acc

        val times = LongArray(rounds)
        for (r in 0 until rounds) {
            acc = 0L
            val start = System.nanoTime()
            var i = 0
            while (i < iterations) {
                acc = acc * 31 + op()
                i++
            }
            times[r] = System.nanoTime() - start
            sink = sink xor acc
        }
        val median = times.sorted()[rounds / 2]
        val nsPerOp = median.toDouble() / iterations
        results += "$name,${String.format(Locale.ROOT, "%.2f", nsPerOp)},$iterations,$rounds"
    }

    private fun buildUrl(impl: String, fn: (String) -> String, key: String) {
        bench("$impl,url_max") { fn(key).hashCode().toLong() }
        bench("$impl,url_sc3") { fn("sctp12345tRustPilotDummy").hashCode().toLong() }
        bench("$impl,url_turbo") { fn("SCT12345TRustPilotDummy").hashCode().toLong() }
        bench("$impl,url_invalid_max") {
            try {
                fn("scx-0-abc").hashCode().toLong()
            } catch (e: IllegalArgumentException) {
                e.message.hashCode().toLong()
            }
        }
    }

    @Test
    fun benchmarkKotlinAndRustJni() {
        assumeTrue(System.getenv("RUN_SMSFORWARDER_BENCH") == "1")
        val dllPath = System.getenv("SMSFORWARDER_RUST_DLL")
            ?: error("SMSFORWARDER_RUST_DLL is required")
        System.load(dllPath)

        val maxUrl = "https://12345.max.ft07.com/scx-12345-AbCdEf.send"
        val sc3Url = "https://12345.push.ft07.com/send/sctp12345tRustPilotDummy.send"
        val turboUrl = "https://sctapi.ftqq.com/SCT12345TRustPilotDummy.send"

        results += "# java=${System.getProperty("java.version")} vm=${System.getProperty("java.vm.name")} os=${System.getProperty("os.name")} arch=${System.getProperty("os.arch")}"
        results += "# iterations=$iterations rounds=$rounds warmup=${(iterations / 2).coerceAtLeast(1_000)}"

        buildUrl("kotlin", { ServerchanUtils.buildRequestUrl(it) }, "scx-12345-AbCdEf")
        buildUrl("rust_jni", { ServerchanNative.buildRequestUrl(it) }, "scx-12345-AbCdEf")

        for ((impl, redact) in listOf<Pair<String, (String) -> String>>(
            "kotlin" to { ServerchanUtils.redactRequestUrl(it) },
            "rust_jni" to { ServerchanNative.redactRequestUrl(it) }
        )) {
            bench("$impl,redact_max") { redact(maxUrl).hashCode().toLong() }
            bench("$impl,redact_sc3") { redact(sc3Url).hashCode().toLong() }
            bench("$impl,redact_turbo") { redact(turboUrl).hashCode().toLong() }
        }

        bench("kotlin,allowlist_6") { if (isSupportedSenderType(6)) 1L else 0L }
        bench("kotlin,allowlist_8") { if (isSupportedSenderType(8)) 1L else 0L }
        bench("kotlin,allowlist_3_rejected") { if (isSupportedSenderType(3)) 1L else 0L }
        bench("rust_jni,allowlist_6") { if (ServerchanNative.isSupportedSenderType(6)) 1L else 0L }
        bench("rust_jni,allowlist_8") { if (ServerchanNative.isSupportedSenderType(8)) 1L else 0L }
        bench("rust_jni,allowlist_3_rejected") { if (ServerchanNative.isSupportedSenderType(3)) 1L else 0L }

        val header = "impl,operation,ns_per_op,iterations,rounds"
        val output = header + "\n" + results.joinToString("\n") + "\n"
        System.getenv("SMSFORWARDER_BENCH_OUT")?.let { File(it).writeText(output) }
        print(output)
    }
}
