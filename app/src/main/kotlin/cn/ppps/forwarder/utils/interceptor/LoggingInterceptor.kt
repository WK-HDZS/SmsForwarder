package cn.ppps.forwarder.utils.interceptor

import cn.ppps.forwarder.App
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.SendUtils
import cn.ppps.forwarder.utils.sender.ServerchanUtils
import com.xuexiang.xhttp2.interceptor.HttpLoggingInterceptor
import okhttp3.Connection
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Records a compact request/response summary for the per-send log.
 *
 * URLs are logged without query/fragment and with the final path segment
 * masked, because sender URLs can carry access tokens. Request headers,
 * request bodies and response bodies are deliberately never logged here:
 * they may contain SendKeys, credentials or forwarded message text.
 */
@Suppress("PrivatePropertyName")
class LoggingInterceptor(private val logId: Long) : HttpLoggingInterceptor("custom") {

    private val TAG: String = LoggingInterceptor::class.java.simpleName

    init {
        level = if (App.isDebug) Level.BODY else Level.PARAM
    }

    override fun log(message: String) {
        Log.d(TAG, message)
        // 状态=-1，不更新原状态
        SendUtils.updateLogs(logId, -1, message)
    }

    @Throws(IOException::class)
    override fun logForRequest(request: Request, connection: Connection?) {
        val protocol = connection?.protocol() ?: Protocol.HTTP_1_1
        log("--> ${request.method()} ${safeUrl(request.url().toString())} $protocol")
    }

    override fun logForResponse(response: Response, tookMs: Long): Response {
        log("<-- ${response.code()} ${response.message()} ${safeUrl(response.request().url().toString())} ($tookMs ms)")
        return response
    }

    private fun safeUrl(rawUrl: String): String {
        val withoutQueryOrFragment = rawUrl.substringBefore('#').substringBefore('?')
        return ServerchanUtils.redactRequestUrl(withoutQueryOrFragment)
    }
}
