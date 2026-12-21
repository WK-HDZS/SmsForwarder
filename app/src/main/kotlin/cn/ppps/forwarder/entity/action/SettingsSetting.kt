package cn.ppps.forwarder.entity.action

import cn.ppps.forwarder.utils.SettingUtils
import java.io.Serializable

data class SettingsSetting(
    var description: String = "", //描述
    var enableSms: Boolean = SettingUtils.enableSms, //是否转发短信

    var enablePhone: Boolean = SettingUtils.enablePhone, //是否转发通话
    var enableCallType1: Boolean = SettingUtils.enableCallType1, //是否转发通话——来电挂机
    var enableCallType2: Boolean = SettingUtils.enableCallType2, //是否转发通话——去电挂机
    var enableCallType3: Boolean = SettingUtils.enableCallType3, //是否转发通话——未接来电
    var enableCallType4: Boolean = SettingUtils.enableCallType4, //是否转发通话——来电提醒
    var enableCallType5: Boolean = SettingUtils.enableCallType5, //是否转发通话——来电接通
    var enableCallType6: Boolean = SettingUtils.enableCallType6, //是否转发通话——去电拨出

    var enableAppNotify: Boolean = SettingUtils.enableAppNotify, //是否转发应用通知
    var enableCancelAppNotify: Boolean = SettingUtils.enableCancelAppNotify, //是否转发应用通知——自动消除通知
    var enableNotUserPresent: Boolean = SettingUtils.enableNotUserPresent, //是否转发应用通知——仅锁屏状态
) : Serializable
