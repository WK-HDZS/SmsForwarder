package cn.ppps.forwarder.utils.task

import android.os.BatteryManager
import com.google.gson.Gson
import cn.ppps.forwarder.database.entity.Rule
import cn.ppps.forwarder.entity.TaskSetting
import cn.ppps.forwarder.entity.condition.BatterySetting
import cn.ppps.forwarder.entity.condition.ChargeSetting
import cn.ppps.forwarder.entity.condition.CronSetting
import cn.ppps.forwarder.entity.condition.LockScreenSetting
import cn.ppps.forwarder.entity.condition.NetworkSetting
import cn.ppps.forwarder.entity.condition.SimSetting
import cn.ppps.forwarder.utils.DELAY_TIME_AFTER_SIM_READY
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.TASK_CONDITION_APP
import cn.ppps.forwarder.utils.TASK_CONDITION_BATTERY
import cn.ppps.forwarder.utils.TASK_CONDITION_CALL
import cn.ppps.forwarder.utils.TASK_CONDITION_CHARGE
import cn.ppps.forwarder.utils.TASK_CONDITION_CRON
import cn.ppps.forwarder.utils.TASK_CONDITION_LOCK_SCREEN
import cn.ppps.forwarder.utils.TASK_CONDITION_NETWORK
import cn.ppps.forwarder.utils.TASK_CONDITION_SIM
import cn.ppps.forwarder.utils.TASK_CONDITION_SMS
import gatewayapps.crondroid.CronExpression
import java.util.Date
import kotlin.math.min

/**
 * 自动任务条件工具类
 */
class ConditionUtils private constructor() {

    companion object {

        private val TAG: String = ConditionUtils::class.java.simpleName

        //遍历条件列表，判断是否满足条件，默认不校验第一个条件（第一个条件是触发条件）
        fun checkCondition(taskId: Long, conditionList: MutableList<TaskSetting>, beginIndex: Int = 1, endIndex: Int = -1): Boolean {
            val untilIndex = if (endIndex == -1) conditionList.size else min(endIndex + 1, conditionList.size)
            if (beginIndex >= untilIndex) {
                Log.d(TAG, "TASK-$taskId：no condition need to check")
                return true
            }

            //注意：触发条件 = SIM卡已准备就绪/网络状态改变时，延迟5秒（给够搜索信号时间）才执行任务
            val firstCondition = conditionList.firstOrNull()
            val needDelay = (firstCondition?.type == TASK_CONDITION_SIM && TaskUtils.simState == 5) || (firstCondition?.type == TASK_CONDITION_NETWORK && TaskUtils.networkState != 0)
            for (i in beginIndex until untilIndex) { //不包括untilIndex
                val condition = conditionList[i]
                when (condition.type) {
                    TASK_CONDITION_CRON -> {
                        val cronSetting = Gson().fromJson(condition.setting, CronSetting::class.java)
                        if (cronSetting == null) {
                            Log.d(TAG, "TASK-$taskId：cronSetting is null")
                            continue
                        }

                        val currentDate = if (needDelay) Date((Date().time / 1000) * 1000 - DELAY_TIME_AFTER_SIM_READY) else Date()
                        currentDate.time = currentDate.time / 1000 * 1000
                        val previousSecond = Date(currentDate.time - 1000)
                        val cronExpression = CronExpression(cronSetting.expression)
                        val nextValidTime = cronExpression.getNextValidTimeAfter(previousSecond)
                        nextValidTime.time = nextValidTime.time / 1000 * 1000
                        if (currentDate.time != nextValidTime.time) {
                            Log.d(TAG, "TASK-$taskId：cron condition is not satisfied")
                            return false
                        }

                        Log.d(TAG, "TASK-$taskId：cron condition is satisfied")
                    }

                    TASK_CONDITION_NETWORK -> {
                        val networkSetting = Gson().fromJson(condition.setting, NetworkSetting::class.java)
                        if (networkSetting == null) {
                            Log.d(TAG, "TASK-$taskId：networkSetting is null")
                            continue
                        }

                        if (TaskUtils.networkState != networkSetting.networkState) {
                            Log.d(TAG, "TASK-$taskId：networkState is not match, networkSetting = $networkSetting")
                            return false
                        }

                        //移动网络
                        if (networkSetting.networkState == 1 && networkSetting.dataSimSlot != 0 && TaskUtils.dataSimSlot != networkSetting.dataSimSlot) {
                            Log.d(TAG, "TASK-$taskId：dataSimSlot is not match, networkSetting = $networkSetting")
                            return false
                        }

                        //WiFi
                        else if (networkSetting.networkState == 2 && networkSetting.wifiSsid.isNotEmpty() && TaskUtils.wifiSsid != networkSetting.wifiSsid) {
                            Log.d(TAG, "TASK-$taskId：wifiSsid is not match, networkSetting = $networkSetting")
                            return false
                        }

                        Log.d(TAG, "TASK-$taskId：networkState is match, networkSetting = $networkSetting")
                    }

                    TASK_CONDITION_SIM -> {
                        val simSetting = Gson().fromJson(condition.setting, SimSetting::class.java)
                        if (simSetting == null) {
                            Log.d(TAG, "TASK-$taskId：simSetting is null")
                            continue
                        }

                        if (TaskUtils.simState != simSetting.simState) {
                            Log.d(TAG, "TASK-$taskId：simState is not match, simSetting = $simSetting")
                            return false
                        }

                        Log.d(TAG, "TASK-$taskId：simState is match, simSetting = $simSetting")
                    }

                    TASK_CONDITION_BATTERY -> {
                        val batteryLevel = TaskUtils.batteryLevel
                        val batteryStatus = TaskUtils.batteryStatus
                        val batterySetting = Gson().fromJson(condition.setting, BatterySetting::class.java)
                        if (batterySetting == null) {
                            Log.d(TAG, "TASK-$taskId：batterySetting is null")
                            continue
                        }

                        when (batteryStatus) {
                            BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL -> { //充电中
                                if (batterySetting.status != BatteryManager.BATTERY_STATUS_CHARGING) return false
                                if (batterySetting.keepReminding && batteryLevel >= batterySetting.levelMax) {
                                    Log.d(TAG, "TASK-$taskId：1 batteryLevel = $batteryLevel, batterySetting = $batterySetting")
                                    continue
                                } else if (!batterySetting.keepReminding && batteryLevel == batterySetting.levelMax) {
                                    Log.d(TAG, "TASK-$taskId：2 batteryLevel = $batteryLevel, batterySetting = $batterySetting")
                                    continue
                                }
                            }

                            BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> { //放电中
                                if (batterySetting.status != BatteryManager.BATTERY_STATUS_DISCHARGING) return false
                                if (batterySetting.keepReminding && batteryLevel <= batterySetting.levelMin) {
                                    Log.d(TAG, "TASK-$taskId：3 batteryLevel = $batteryLevel, batterySetting = $batterySetting")
                                    continue
                                } else if (!batterySetting.keepReminding && batteryLevel == batterySetting.levelMin) {
                                    Log.d(TAG, "TASK-$taskId：4 batteryLevel = $batteryLevel, batterySetting = $batterySetting")
                                    continue
                                }
                            }
                        }

                        Log.d(TAG, "TASK-$taskId：batteryStatus is not match! batteryLevel = $batteryLevel, batterySetting = $batterySetting")
                        return false
                    }

                    TASK_CONDITION_CHARGE -> {
                        val chargeSetting = Gson().fromJson(condition.setting, ChargeSetting::class.java)
                        if (chargeSetting == null) {
                            Log.d(TAG, "TASK-$taskId：chargeSetting is null")
                            continue
                        }

                        val batteryStatus = TaskUtils.batteryStatus
                        val batteryPlugged = TaskUtils.batteryPlugged
                        val batteryVoltage = TaskUtils.batteryVoltage
                        val batteryHealth = TaskUtils.batteryHealth
                        val batteryTemperature = TaskUtils.batteryTemperature
                        if (!chargeSetting.isMatch(batteryStatus, batteryPlugged, batteryVoltage, batteryHealth, batteryTemperature)) {
                            Log.d(TAG, "TASK-$taskId：charge condition is not match, batteryStatus = $batteryStatus, batteryPlugged = $batteryPlugged, batteryVoltage = $batteryVoltage, batteryHealth = $batteryHealth, batteryTemperature = $batteryTemperature, chargeSetting = $chargeSetting")
                            return false
                        }

                        Log.d(TAG, "TASK-$taskId：charge condition is match, chargeSetting = $chargeSetting")
                    }

                    TASK_CONDITION_LOCK_SCREEN -> {
                        val lockScreenSetting = Gson().fromJson(condition.setting, LockScreenSetting::class.java)
                        if (lockScreenSetting == null) {
                            Log.d(TAG, "TASK-$taskId：lockScreenSetting is null")
                            continue
                        }
                        if (TaskUtils.lockScreenAction != lockScreenSetting.action) {
                            Log.d(TAG, "TASK-$taskId：lockScreenAction is not match, lockScreenSetting = $lockScreenSetting")
                            return false
                        }

                        Log.d(TAG, "TASK-$taskId：lockScreenAction is match, lockScreenSetting = $lockScreenSetting")
                    }

                    TASK_CONDITION_SMS, TASK_CONDITION_CALL, TASK_CONDITION_APP -> {
                        val ruleSetting = Gson().fromJson(condition.setting, Rule::class.java)
                        if (ruleSetting == null) {
                            Log.d(TAG, "TASK-$taskId：ruleSetting is null")
                            continue
                        }
                        //TODO: 判断消息是否满足条件
                    }

                    else -> {
                        Log.w(TAG, "TASK-$taskId：unsupported condition type ${condition.type}")
                        return false
                    }

                }
            }

            return true
        }

    }
}
