package cn.ppps.forwarder.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import cn.ppps.forwarder.utils.BatteryUtils
import cn.ppps.forwarder.utils.RuntimeState

/** Collects battery values consumed by forwarding templates. */
@Suppress("PrivatePropertyName")
class BatteryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != Intent.ACTION_BATTERY_CHANGED) return

        RuntimeState.batteryInfo = BatteryUtils.getBatteryInfo(intent).toString()
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        RuntimeState.batteryPct = if (scale > 0) level.toFloat() / scale.toFloat() * 100 else 0f
        RuntimeState.batteryPlugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        RuntimeState.batteryStatus = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
    }
}
