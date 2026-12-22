package cn.ppps.forwarder.utils

import cn.ppps.forwarder.R
import cn.ppps.forwarder.core.Core
import cn.ppps.forwarder.entity.CloneInfo
import com.xuexiang.xutil.resource.ResUtils.getString

/**
 * Local-only configuration backup/restore for the "一键换新机" screen.
 *
 * Network clone (HTTP server/client, Frpc and auto-task payloads) has been
 * removed. Only settings, supported senders and forwarding rules are exported.
 * Legacy JSON fields such as frpc_list/task_list are ignored by Gson.
 */
object BackupUtils {
    private val VERSION_COMPAT_MAP: Map<Int, IntRange> = mapOf(
        55 to (54..55),
        60 to (58..60),
    )

    internal fun isVersionCompatible(requestVersion: Int, localVersion: Int): Boolean {
        val range = VERSION_COMPAT_MAP[localVersion]
        return if (range != null) requestVersion in range else requestVersion == localVersion
    }

    @Throws(IllegalArgumentException::class)
    fun compareVersion(cloneInfo: CloneInfo) {
        val versionCode = cloneInfo.versionCode
        if (versionCode == 0) throw IllegalArgumentException(getString(R.string.version_code_required))
        val requestVersion = versionCode % 100000
        val localVersion = AppUtils.getAppVersionCode() % 100000
        if (!isVersionCompatible(requestVersion, localVersion)) {
            throw IllegalArgumentException(getString(R.string.inconsistent_version))
        }
    }

    fun exportSettings(): CloneInfo {
        val cloneInfo = CloneInfo()
        cloneInfo.versionCode = AppUtils.getAppVersionCode()
        cloneInfo.versionName = AppUtils.getAppVersionName()
        cloneInfo.settings = SharedPreference.exportPreference()
        cloneInfo.senderList = Core.sender.getAllNonCache().filter { isSupportedSenderType(it.type) }
        cloneInfo.ruleList = Core.rule.getAllNonCache()
        return cloneInfo
    }

    /**
     * Restore only the retained core data. Removed feature lists from an older
     * backup are ignored. Settings are imported before model rows are rebuilt.
     */
    fun restoreSettings(cloneInfo: CloneInfo): Boolean {
        compareVersion(cloneInfo)
        val senders = cloneInfo.senderList.orEmpty().filter { isSupportedSenderType(it.type) }
        val rules = cloneInfo.ruleList.orEmpty()

        try {
            val extraDeviceMark = SettingUtils.extraDeviceMark
            val subidSim1 = SettingUtils.subidSim1
            val extraSim1 = SettingUtils.extraSim1
            val subidSim2 = SettingUtils.subidSim2
            val extraSim2 = SettingUtils.extraSim2

            SharedPreference.clearPreference()
            SharedPreference.importPreference(cloneInfo.settings)
            SettingUtils.extraDeviceMark = extraDeviceMark
            SettingUtils.subidSim1 = subidSim1
            SettingUtils.extraSim1 = extraSim1
            SettingUtils.subidSim2 = subidSim2
            SettingUtils.extraSim2 = extraSim2

            Core.logs.deleteAll()
            Core.msg.deleteAll()
            Core.sender.deleteAll()
            Core.rule.deleteAll()

            for (sender in senders) Core.sender.insert(sender)
            for (rule in rules) {
                if (rule.title.isNullOrEmpty()) rule.title = ""
                Core.rule.insert(rule)
            }
            return true
        } catch (e: Exception) {
            Log.e("BackupUtils", "restoreSettings failed: ${e.message}")
            throw IllegalArgumentException(e.message)
        }
    }
}
