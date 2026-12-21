package cn.ppps.forwarder.utils.template

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateRenderBridgeTest {

    @Test
    fun requestJsonUsesStableProtocolFieldNames() {
        val request = TemplateRenderRequest(
            schemaVersion = 1,
            titleTemplate = "{{FROM}}",
            contentTemplate = "{{SMS}}",
            tagValues = listOf(TemplateTagValue("{{FROM}}", "10086"), TemplateTagValue("{{SMS}}", "hello")),
            regexReplace = "",
        )
        val json = Gson().toJson(request)
        assertTrue(json.contains("\"schemaVersion\":1"))
        assertTrue(json.contains("\"titleTemplate\":\"{{FROM}}\""))
        assertTrue(json.contains("\"tagValues\":[{\"tag\":\"{{FROM}}\",\"value\":\"10086\"}"))
        assertTrue(json.contains("\"regexReplace\":\"\""))
        assertFalse(json.contains("schema_version"))
    }

    @Test
    fun responseParserReadsOkAndFallback() {
        val gson = Gson()
        val ok = gson.fromJson(
            "{\"status\":\"ok\",\"title\":\"T\",\"content\":\"C\"}",
            TemplateRenderResponse::class.java,
        )
        assertEquals("ok", ok.status)
        assertEquals("T", ok.title)
        assertEquals("C", ok.content)
        assertNull(ok.reason)

        val fallback = gson.fromJson(
            "{\"status\":\"fallback\",\"reason\":\"unsupported_regex\"}",
            TemplateRenderResponse::class.java,
        )
        assertEquals("fallback", fallback.status)
        assertNotNull(fallback.reason)
        assertNull(fallback.title)
    }

    @Test
    fun unpairedSurrogatesAreRejectedButEmojiPairsAreAccepted() {
        assertFalse(TemplateRenderBridge.containsUnpairedSurrogate("号码 13800000000"))
        assertFalse(TemplateRenderBridge.containsUnpairedSurrogate("emoji 😀 结束"))
        assertTrue(TemplateRenderBridge.containsUnpairedSurrogate("bad \uD83D end"))
        assertTrue(TemplateRenderBridge.containsUnpairedSurrogate("bad \uDE00 end"))
    }

    @Test
    fun nativeUnavailableOnJvmFallsBackWithoutThrowing() {
        val result = TemplateRenderBridge.render(
            "{{FROM}}",
            "{{SMS}}",
            listOf(TemplateTagValue("{{FROM}}", "10086"), TemplateTagValue("{{SMS}}", "hello")),
            "",
        )
        assertNull(result)
    }
}
