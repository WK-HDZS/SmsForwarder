package cn.ppps.forwarder.utils.template

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Host-only JNI smoke test; skipped unless a host DLL path is supplied. */
class TemplateRenderNativeTest {

    @Test
    fun hostJniRendersAndFallsBackAsProtocolSpecifies() {
        val dll = System.getenv("SMSFORWARDER_RUST_DLL")
        assumeTrue(!dll.isNullOrBlank())
        System.load(dll ?: error("SMSFORWARDER_RUST_DLL is required"))
        val request = TemplateRenderRequest(
            schemaVersion = 1,
            titleTemplate = "来自 {{from}}",
            contentTemplate = "{{SMS}} / {{DEVICE_NAME}}",
            tagValues = listOf(
                TemplateTagValue("{{FROM}}", "10086"),
                TemplateTagValue("{{SMS}}", "验证码 123456"),
                TemplateTagValue("{{DEVICE_NAME}}", "手机😀"),
            ),
            regexReplace = "",
        )
        val out = TemplateNative.renderForSend(Gson().toJson(request))
        assertNotNull(out)
        val response = Gson().fromJson(out, TemplateRenderResponse::class.java)
        assertEquals("ok", response.status)
        assertEquals("来自 10086", response.title)
        assertEquals("验证码 123456 / 手机😀", response.content)

        val regexRequest = request.copy(regexReplace = "a===b")
        val fallback = Gson().fromJson(
            TemplateNative.renderForSend(Gson().toJson(regexRequest)),
            TemplateRenderResponse::class.java,
        )
        assertEquals("fallback", fallback.status)
        assertEquals("unsupported_regex", fallback.reason)
        assertEquals("fallback", Gson().fromJson(
            TemplateNative.renderForSend("not-json"), TemplateRenderResponse::class.java
        ).status)
    }
}
