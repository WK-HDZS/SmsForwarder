package cn.ppps.forwarder.utils

import cn.ppps.forwarder.R
import com.xuexiang.xutil.resource.ResUtils.getString

class SettingUtils private constructor() {
    companion object {

        //是否启动时检查更新
        var autoCheckUpdate: Boolean by SharedPreference(AUTO_CHECK_UPDATE, true)

        //是否加入SmsF预览体验计划
        var joinPreviewProgram: Boolean by SharedPreference(JOIN_PREVIEW_PROGRAM, false)

        //是否同意隐私政策
        var isAgreePrivacy: Boolean by SharedPreference(IS_AGREE_PRIVACY_KEY, false)

        //是否转发短信
        var enableSms: Boolean by SharedPreference(SP_ENABLE_SMS, false)

        //是否转发通话
        var enablePhone: Boolean by SharedPreference(SP_ENABLE_PHONE, false)

        //是否转发通话——来电挂机
        var enableCallType1: Boolean by SharedPreference(SP_ENABLE_CALL_TYPE_1, false)

        //是否转发通话——去电挂机
        var enableCallType2: Boolean by SharedPreference(SP_ENABLE_CALL_TYPE_2, false)

        //是否转发通话——未接来电
        var enableCallType3: Boolean by SharedPreference(SP_ENABLE_CALL_TYPE_3, false)

        //是否转发通话——来电提醒
        var enableCallType4: Boolean by SharedPreference(SP_ENABLE_CALL_TYPE_4, false)

        //是否转发通话——来电接通
        var enableCallType5: Boolean by SharedPreference(SP_ENABLE_CALL_TYPE_5, false)

        //是否转发通话——去电拨出
        var enableCallType6: Boolean by SharedPreference(SP_ENABLE_CALL_TYPE_6, false)

        //是否转发应用通知
        var enableAppNotify: Boolean by SharedPreference(SP_ENABLE_APP_NOTIFY, false)

        //是否转发应用通知——自动消除通知
        var enableCancelAppNotify: Boolean by SharedPreference(SP_ENABLE_CANCEL_APP_NOTIFY, false)

        //是否转发应用通知——仅锁屏状态
        var enableNotUserPresent: Boolean by SharedPreference(SP_ENABLE_NOT_USER_PRESENT, false)

        //是否不在最近任务列表中显示
        var enableExcludeFromRecents: Boolean by SharedPreference(SP_ENABLE_EXCLUDE_FROM_RECENTS, false)

        //请求接口失败重试次数
        var requestRetryTimes: Int by SharedPreference(SP_REQUEST_RETRY_TIMES, 0)

        //请求接口失败重试间隔（秒）
        var requestDelayTime: Int by SharedPreference(SP_REQUEST_DELAY_TIME, 1)

        //请求接口失败超时时间（秒）
        var requestTimeout: Int by SharedPreference(SP_REQUEST_TIMEOUT, 10)

        //通知内容
        var notifyContent: String by SharedPreference(SP_NOTIFY_CONTENT, getString(R.string.notification_content))

        //设备名称
        var extraDeviceMark: String by SharedPreference(SP_EXTRA_DEVICE_MARK, "")

        //SIM1主键
        var subidSim1: Int by SharedPreference(SP_SUBID_SIM1, 0)

        //SIM2主键
        var subidSim2: Int by SharedPreference(SP_SUBID_SIM2, 0)

        //SIM1备注
        var extraSim1: String by SharedPreference(SP_EXTRA_SIM1, "")

        //SIM2备注
        var extraSim2: String by SharedPreference(SP_EXTRA_SIM2, "")

        //是否启用自定义模板
        var enableSmsTemplate: Boolean by SharedPreference(SP_ENABLE_SMS_TEMPLATE, false)

        //自定义模板
        var smsTemplate: String by SharedPreference(SP_SMS_TEMPLATE, "")

        //是否调试模式
        var enableDebugMode: Boolean by SharedPreference(SP_DEBUG_MODE, false)

        // 增强功能已彻底删除；升级或导入旧备份后主动清除这些遗留键，
        // 避免旧定位坐标、安全手机号等敏感数据继续留在 Preferences 中。
        private val REMOVED_ENHANCEMENT_KEYS = listOf(
            "enable_sms_command",
            "sms_command_safe_phone",
            "enable_close_2_earpiece_turn_off_screen",
            "enable_load_app_list",
            "enable_load_user_app_list",
            "enable_load_system_app_list",
            "duplicate_messages_limits",
            "silent_period_start",
            "silent_period_end",
            "enable_silent_period_logs",
            "cancel_extra_app_notify_list",
            "app_notify_blacklist",
            "enable_cactus",
            "enable_play_silence_music",
            "enable_one_pixel_activity",
            "music_interval",
            "cactus_timer",
            "cactus_last_timer",
            "cactus_date",
            "cactus_end_date",
            "enable_location",
            "location_accuracy",
            "location_power_requirement",
            "location_min_interval_time",
            "location_min_distance",
            "enable_bluetooth",
            "bluetooth_scan_interval",
            "bluetooth_ignore_anonymous",
            "enable_api_location",
            "api_location_cache",
            "location_info_old",
            "location_info_new",
            "connected_device",
            "discovered_devices",
            "bluetooth_state",
            // 2026-12-22 去除自动任务/快捷指令、主动控制服务端+客户端、内网穿透
            "enable_pure_client_mode",
            "enable_pure_task_mode",
            "enable_server_autorun",
            "server_safety_measures",
            "server_sign_key",
            "server_time_tolerance",
            "server_sm4_key",
            "server_public_key",
            "server_private_key",
            "server_web_path",
            "server_port",
            "server_local_ip_only",
            "enable_api_clone",
            "enable_api_sms_send",
            "enable_api_sms_query",
            "enable_api_call_query",
            "enable_api_contact_query",
            "enable_api_contact_add",
            "enable_api_battery_query",
            "enable_api_wol",
            "enable_api_config_query",
            "wol_history",
            "server_address",
            "server_history",
            "server_config",
            "client_safety_measures",
            "client_sign_key",
            "security_defaults_version",
            "battery_level",
            "battery_voltage",
            "battery_health",
            "battery_temperature",
            "data_sim_slot",
            "wifi_ssid",
            "sim_state",
            "lock_screen_action",
        )

        fun purgeRemovedSettings() {
            val editor = SharedPreference.preference.edit()
            REMOVED_ENHANCEMENT_KEYS.forEach { editor.remove(it) }
            editor.apply()
        }

        internal fun exportBackupSettings(): String {
            val values = BackupSettingsCodec.allowedTypes.keys.mapNotNull { key ->
                SharedPreference.preference.all[key]?.let { key to it }
            }.toMap()
            return BackupSettingsCodec.encode(values)
        }

        internal fun parseBackupSettings(data: String): Map<String, Any> =
            BackupSettingsCodec.decode(data)

        /** Replace portable settings while preserving device identity and consent. */
        internal fun replaceBackupSettings(values: Map<String, Any>): Boolean {
            val current = SharedPreference.preference.all
            val editor = SharedPreference.preference.edit().clear()
            putIfPresent(editor, current, SP_EXTRA_DEVICE_MARK)
            putIfPresent(editor, current, SP_SUBID_SIM1)
            putIfPresent(editor, current, SP_SUBID_SIM2)
            putIfPresent(editor, current, SP_EXTRA_SIM1)
            putIfPresent(editor, current, SP_EXTRA_SIM2)
            putIfPresent(editor, current, IS_AGREE_PRIVACY_KEY)
            putIfPresent(editor, current, SP_DEBUG_MODE)
            for ((key, value) in values) {
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is String -> editor.putString(key, value)
                }
            }
            return editor.commit()
        }

        internal fun replaceRawSettings(values: Map<String, *>): Boolean {
            val editor = SharedPreference.preference.edit().clear()
            for ((key, value) in values) {
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is String -> editor.putString(key, value)
                    is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
            return editor.commit()
        }

        private fun putIfPresent(editor: android.content.SharedPreferences.Editor, values: Map<String, *>, key: String) {
            when (val value = values[key]) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is String -> editor.putString(key, value)
            }
        }
    }

    init {
        throw UnsupportedOperationException("u can't instantiate me...")
    }
}
