package cn.ppps.forwarder.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cn.ppps.forwarder.utils.CommonUtils
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.RuntimeState
import java.net.HttpURLConnection
import java.net.URL

/** Refreshes IP address placeholders used by normal message templates. */
class NetworkInfoWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val TAG: String = NetworkInfoWorker::class.java.simpleName
    private val ipv4Pattern = Regex("^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$")
    private val ipv6Pattern = Regex("^((?:[\\da-fA-F]{0,4}:[\\da-fA-F]{0,4}){2,7})(?:[/\\\\%](\\d{1,3}))?$")

    override suspend fun doWork(): Result {
        try {
            if (RuntimeState.networkState == 0) {
                RuntimeState.ipv4 = ""
                RuntimeState.ipv6 = ""
                RuntimeState.ipList = ""
                return Result.success()
            }
            val ipv4 = getPublicIP(false)
            RuntimeState.ipv4 = if (ipv4Pattern.matches(ipv4)) ipv4 else ""
            val ipv6 = getPublicIP(true)
            RuntimeState.ipv6 = if (ipv6Pattern.matches(ipv6)) ipv6 else ""
            val ipList = CommonUtils.getIPAddresses().filter { !isLocalAddress(it) }
            RuntimeState.ipList = if (ipList.isNotEmpty()) ipList.joinToString("\n") else ""
            return Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "refresh network info failed: ${e.message}")
            return Result.failure()
        }
    }

    private fun getPublicIP(ipv6: Boolean = false): String {
        return try {
            val url = if (ipv6) URL("https://api6.ipify.org/") else URL("https://api.ipify.org/")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = "GET"
            connection.inputStream.bufferedReader().use { it.readText() }.trim()
        } catch (e: Exception) {
            Log.e(TAG, "getPublicIP failed: ${e.message}")
            ""
        }
    }

    private fun isLocalAddress(ip: String): Boolean {
        return ip == "127.0.0.1" || ip == "::1" || ip.startsWith("fe80:") || ip.startsWith("fec0:")
    }
}
