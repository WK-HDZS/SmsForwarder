package cn.ppps.forwarder.utils

import android.os.BatteryManager

/**
 * Passive device snapshot consumed only by message templates
 * ({{BATTERY_*}}, {{IPV4}}, {{IPV6}}, {{IP_LIST}}).
 *
 * Automatic-task condition state was removed with the task feature; these
 * fields are refreshed by the foreground/broadcast collectors instead.
 */
object RuntimeState {
    var batteryInfo: String by SharedPreference(SP_BATTERY_INFO, "")
    var batteryPct: Float by SharedPreference(SP_BATTERY_PCT, 0.00F)
    var batteryStatus: Int by SharedPreference(SP_BATTERY_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
    var batteryPlugged: Int by SharedPreference(SP_BATTERY_PLUGGED, BatteryManager.BATTERY_PLUGGED_AC)
    var networkState: Int by SharedPreference(SP_NETWORK_STATE, 0)
    var ipv4: String by SharedPreference(SP_IPV4, "")
    var ipv6: String by SharedPreference(SP_IPV6, "")
    var ipList: String by SharedPreference(SP_IP_LIST, "")
}
