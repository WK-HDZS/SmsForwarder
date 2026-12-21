package cn.ppps.forwarder.utils.template

import android.os.Build
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

internal data class TemplateTagValue(
    @SerializedName("tag") val tag: String,
    @SerializedName("value") val value: String,
)

internal data class TemplateRenderRequest(
    @SerializedName("schemaVersion") val schemaVersion: Int,
    @SerializedName("titleTemplate") val titleTemplate: String,
    @SerializedName("contentTemplate") val contentTemplate: String,
    @SerializedName("tagValues") val tagValues: List<TemplateTagValue>,
    @SerializedName("regexReplace") val regexReplace: String,
)

internal data class TemplateRenderResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("content") val content: String? = null,
    @SerializedName("reason") val reason: String? = null,
)

/**
 * JNI bridge for the Rust ordered template renderer.
 * Any load, linkage or protocol failure returns null so the caller can use the
 * original Kotlin renderer unchanged.
 */
internal object TemplateNative {
    private val loaded: Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        try {
            System.loadLibrary("smsforwarder_core")
            true
        } catch (t: Throwable) {
            false
        }
    } else {
        false
    }

    val isAvailable: Boolean
        get() = loaded

    @JvmStatic
    external fun renderForSend(requestJson: String): String?
}

internal object TemplateRenderBridge {
    private val gson = Gson()

    fun render(
        titleTemplate: String,
        contentTemplate: String,
        tags: List<TemplateTagValue>,
        regexReplace: String,
    ): Pair<String, String>? {
        if (!TemplateNative.isAvailable || regexReplace.isNotEmpty()) return null
        if (titleTemplate.contains("###") || contentTemplate.contains("###")) return null
        if (tags.any { it.value.contains("###") }) return null
        if (containsUnpairedSurrogate(titleTemplate) || containsUnpairedSurrogate(contentTemplate)) return null
        if (tags.any { containsUnpairedSurrogate(it.tag) || containsUnpairedSurrogate(it.value) }) return null
        val request = TemplateRenderRequest(1, titleTemplate, contentTemplate, tags, regexReplace)
        return try {
            val json = TemplateNative.renderForSend(gson.toJson(request)) ?: return null
            val response = gson.fromJson(json, TemplateRenderResponse::class.java) ?: return null
            if (response.status != "ok" || response.title == null || response.content == null) {
                return null
            }
            // Kotlin's trim() remains the single definition of final whitespace handling.
            response.title.trim() to response.content.trim()
        } catch (t: Throwable) {
            null
        }
    }

    internal fun containsUnpairedSurrogate(value: String): Boolean {
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= value.length || !Character.isLowSurrogate(value[i + 1])) return true
                i += 2
                continue
            }
            if (Character.isLowSurrogate(c)) return true
            i++
        }
        return false
    }
}
