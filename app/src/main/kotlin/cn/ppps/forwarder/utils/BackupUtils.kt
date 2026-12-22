package cn.ppps.forwarder.utils

import cn.ppps.forwarder.R
import cn.ppps.forwarder.core.Core
import cn.ppps.forwarder.App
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
        cloneInfo.settings = SettingUtils.exportBackupSettings()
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
        // Parse and validate before clearing either preferences or database.
        val importedSettings = SettingUtils.parseBackupSettings(cloneInfo.settings)
        val senders = cloneInfo.senderList.orEmpty().filter { isSupportedSenderType(it.type) }
        val rules = cloneInfo.ruleList.orEmpty()
        validateRelations(senders, rules)
        val oldSettings = SharedPreference.preference.all.toMap()

        try {
            check(SettingUtils.replaceBackupSettings(importedSettings)) { "unable to commit backup settings" }
            (Core.app as App).database.runInTransaction {
                // Do not use clearAllTables(): Task/Frpc are frozen legacy tables.
                Core.logs.deleteAll()
                Core.msg.deleteAll()
                Core.rule.deleteAll()
                Core.sender.deleteAll()
                for (sender in senders) Core.sender.insert(sender)
                for (rule in rules) {
                    if (rule.title.isNullOrEmpty()) rule.title = ""
                    Core.rule.insert(rule)
                }
            }
            return true
        } catch (e: Exception) {
            // Preferences are not part of the Room transaction; restore the
            // previous portable snapshot if the database transaction fails.
            runCatching { SettingUtils.replaceRawSettings(oldSettings) }
            Log.e("BackupUtils", "restoreSettings failed: ${e.message}")
            throw IllegalArgumentException(e.message)
        }
    }

    private fun validateRelations(senders: List<cn.ppps.forwarder.database.entity.Sender>, rules: List<cn.ppps.forwarder.database.entity.Rule>) {
        val ids = senders.map { it.id }
        require(ids.all { it > 0L } && ids.size == ids.toSet().size) { "backup contains invalid sender IDs" }
        val senderIds = ids.toSet()
        rules.forEach { rule ->
            require(rule.senderId in senderIds) { "rule references a missing sender" }
            require(rule.senderList.isNotEmpty()) { "rule has no senders" }
            require(rule.senderList.all { it.id in senderIds && isSupportedSenderType(it.type) }) { "rule references an unsupported sender" }
            require(rule.senderList.map { it.id }.toSet().size == rule.senderList.size) { "rule contains duplicate senders" }
        }
    }
}
