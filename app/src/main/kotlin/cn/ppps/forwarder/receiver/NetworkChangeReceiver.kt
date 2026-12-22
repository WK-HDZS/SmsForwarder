package cn.ppps.forwarder.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.RuntimeState
import cn.ppps.forwarder.workers.NetworkInfoWorker

/** Refreshes template IP values when connectivity changes. */
@Suppress("PrivatePropertyName", "DEPRECATION")
class NetworkChangeReceiver : BroadcastReceiver() {

    private val TAG: String = NetworkChangeReceiver::class.java.simpleName

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ConnectivityManager.CONNECTIVITY_ACTION, android.net.wifi.WifiManager.NETWORK_STATE_CHANGED_ACTION -> {
                val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val networkInfo = connectivityManager.activeNetworkInfo
                val newState = when {
                    networkInfo == null || !networkInfo.isConnected -> 0
                    networkInfo.type == ConnectivityManager.TYPE_MOBILE -> 1
                    networkInfo.type == ConnectivityManager.TYPE_WIFI -> 2
                    else -> 3
                }
                if (RuntimeState.networkState == newState) return
                RuntimeState.networkState = newState
                Log.d(TAG, "networkState=$newState")
                val request = OneTimeWorkRequestBuilder<NetworkInfoWorker>().build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "refresh_runtime_network_state",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }
    }
}
