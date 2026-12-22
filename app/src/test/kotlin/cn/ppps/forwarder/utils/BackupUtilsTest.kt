package cn.ppps.forwarder.utils

import cn.ppps.forwarder.entity.CloneInfo
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupUtilsTest {

    @Test
    fun backupFromPreviousReleaseRemainsCompatible() {
        assertTrue(BackupUtils.isVersionCompatible(59, 60))
        assertTrue(BackupUtils.isVersionCompatible(58, 60))
        assertTrue(BackupUtils.isVersionCompatible(60, 60))
        assertFalse(BackupUtils.isVersionCompatible(57, 60))
        assertFalse(BackupUtils.isVersionCompatible(61, 60))
        assertTrue(BackupUtils.isVersionCompatible(55, 55))
        assertFalse(BackupUtils.isVersionCompatible(56, 55))
    }

    @Test
    fun removedFeatureFieldsInLegacyBackupAreIgnored() {
        val json = """{"version_code":300059,"version_name":"3.5.1","frpc_list":[{"uid":"x"}],"task_list":[{"id":1}],"rule_list":[],"sender_list":[]}"""
        val info = Gson().fromJson(json, CloneInfo::class.java)
        assertEquals(300059, info.versionCode)
        assertTrue(info.ruleList.isNullOrEmpty())
        assertTrue(info.senderList.isNullOrEmpty())
    }

    @Test
    fun newBackupModelHasNoRemovedFeatureLists() {
        val names = CloneInfo::class.java.declaredFields.map { it.name }
        assertFalse(names.contains("frpcList"))
        assertFalse(names.contains("taskList"))
        assertTrue(names.contains("ruleList"))
        assertTrue(names.contains("senderList"))
    }
}
