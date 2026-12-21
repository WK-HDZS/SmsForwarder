package cn.ppps.forwarder.utils.task

import cn.ppps.forwarder.entity.TaskSetting
import org.junit.Assert.assertFalse
import org.junit.Test

class ConditionUtilsLegacyTest {

    @Test
    fun removedLocationAndBluetoothConditionsFailClosed() {
        // 1001=to-address, 1002=leave-address, 1011=Bluetooth were removed.
        // A task with a message trigger and one of these stale additional
        // conditions must never execute just because the branch is gone.
        for (legacyType in listOf(1001, 1002, 1011)) {
            val conditions = mutableListOf(
                TaskSetting(1008, "sms", "sms trigger"),
                TaskSetting(legacyType, "removed", "removed condition", "{}"),
            )
            assertFalse(
                "legacy condition $legacyType must fail closed",
                ConditionUtils.checkCondition(1L, conditions),
            )
        }
    }
}
