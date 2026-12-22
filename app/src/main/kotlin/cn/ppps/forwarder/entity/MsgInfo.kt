package cn.ppps.forwarder.entity

import android.annotation.SuppressLint
import android.text.TextUtils
import cn.ppps.forwarder.App.Companion.CALL_TYPE_MAP
import cn.ppps.forwarder.R
import cn.ppps.forwarder.utils.AppUtils
import cn.ppps.forwarder.utils.BatteryUtils
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.PhoneUtils
import cn.ppps.forwarder.utils.SettingUtils
import cn.ppps.forwarder.utils.SettingUtils.Companion.enableSmsTemplate
import cn.ppps.forwarder.utils.SettingUtils.Companion.extraDeviceMark
import cn.ppps.forwarder.utils.SettingUtils.Companion.smsTemplate
import cn.ppps.forwarder.utils.RuntimeState
import cn.ppps.forwarder.utils.template.TemplateRenderBridge
import cn.ppps.forwarder.utils.template.TemplateTagValue
import com.google.gson.Gson
import com.xuexiang.xutil.net.NetworkUtils
import com.xuexiang.xutil.resource.ResUtils.getString
import java.io.Serializable
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date

@Suppress("unused")
data class MsgInfo(
    var type: String = "sms",
    var from: String,
    var content: String,
    var date: Date,
    var simInfo: String,
    var simSlot: Int = -1, //卡槽id：-1=获取失败、0=卡槽1、1=卡槽2
    var subId: Int = 0, //卡槽主键
    var callType: Int = 0, //通话类型：1.来电挂机 2.去电挂机 3.未接来电 4.来电提醒 5.来电接通 6.去电拨出
    var uid: Int = 0, //APP通知的UID
) : Serializable {

    val titleForSend = getTitleForSend()

    val smsVoForSend = getContentForSend()

    fun getTitleForSend(titleTemplate: String = "", regexReplace: String = "", ruleTitle: String = ""): String {
        return replaceTemplate(selectTitleTemplate(titleTemplate), regexReplace, "", ruleTitle)
    }

    fun getContentForSend(ruleSmsTemplate: String = "", regexReplace: String = "", ruleTitle: String = ""): String {
        return replaceTemplate(selectContentTemplate(ruleSmsTemplate), regexReplace, "", ruleTitle)
    }

    /**
     * Render title and content together. On Android API 21+ the ordered
     * replacements run in Rust in one JNI call; regex-bearing templates and
     * any native failure fall back to the original Kotlin renderer.
     */
    fun getTitleAndContentForSend(
        titleTemplate: String,
        ruleSmsTemplate: String,
        regexReplace: String = "",
        ruleTitle: String = ""
    ): Pair<String, String> {
        val selectedTitle = selectTitleTemplate(titleTemplate)
        val selectedContent = selectContentTemplate(ruleSmsTemplate)
        TemplateRenderBridge.render(
            selectedTitle,
            selectedContent,
            buildTemplateTagValues(selectedTitle, selectedContent, ruleTitle),
            regexReplace
        )?.let { return it }
        return getTitleForSend(titleTemplate, regexReplace, ruleTitle) to
            getContentForSend(ruleSmsTemplate, regexReplace, ruleTitle)
    }

    private fun selectTitleTemplate(titleTemplate: String): String {
        var template = titleTemplate.replace("null", "")
        if (TextUtils.isEmpty(template)) template = getString(R.string.tag_from)
        return template
    }

    private fun selectContentTemplate(ruleSmsTemplate: String): String {
        val defaultTemplate = defaultContentTemplate()
        // 优先取转发规则的自定义模板，留空则取全局设置。
        if (ruleSmsTemplate.isNotEmpty()) return ruleSmsTemplate.replace("null", "")
        val globalTemplate = smsTemplate.trim()
        if (enableSmsTemplate && globalTemplate.isNotEmpty()) {
            return globalTemplate.replace("null", "")
        }
        return defaultTemplate
    }

    private fun defaultContentTemplate(): String {
        return getString(R.string.tag_from).toString() + "\n" +
                getString(R.string.tag_sms) + "\n" +
                getString(R.string.tag_card_slot) + "\n" +
                when (type) {
                    "sms", "call" -> "SubId：${getString(R.string.tag_card_subid)}\n"
                    "app" -> "UID：${getString(R.string.tag_uid)}\n"
                    else -> ""
                } +
                getString(R.string.tag_receive_time) + "\n" +
                getString(R.string.tag_device_name)
    }

    /**
     * Resolve every ordered tag -> value pair used by [replaceTemplate].
     * The list order is part of the rendering contract exactly as the chained
     * replaceTag calls below. Optional contact/area/app lookups are only done
     * when their tag can appear in one of the templates or prior values.
     */
    private fun buildTemplateTagValues(
        titleTemplate: String,
        contentTemplate: String,
        ruleTitle: String
    ): List<TemplateTagValue> {
        val result = ArrayList<TemplateTagValue>(26)

        fun tagCanAppear(tag: String): Boolean {
            return titleTemplate.contains(tag, ignoreCase = true) ||
                contentTemplate.contains(tag, ignoreCase = true) ||
                result.any { it.value.contains(tag, ignoreCase = true) }
        }

        fun add(tagRes: Int, value: String) {
            result.add(TemplateTagValue(getString(tagRes), value))
        }

        add(R.string.tag_from, from)
        add(R.string.tag_package_name, from)
        add(R.string.tag_sms, content)
        add(R.string.tag_msg, content)
        add(R.string.tag_card_slot, simInfo)
        add(R.string.tag_card_subid, subId.toString())
        add(R.string.tag_title, simInfo)
        add(R.string.tag_uid, uid.toString())
        add(R.string.tag_rule_title, ruleTitle.replace("null", ""))
        add(R.string.tag_receive_time, SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date))
        add(R.string.tag_current_time, SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(Date()))
        add(R.string.tag_device_name, extraDeviceMark.trim())
        add(R.string.tag_app_version, AppUtils.getAppVersionName())
        add(R.string.tag_call_type, CALL_TYPE_MAP[callType.toString()] ?: getString(R.string.unknown_call))
        add(R.string.tag_ipv4, RuntimeState.ipv4)
        add(R.string.tag_ipv6, RuntimeState.ipv6)
        add(R.string.tag_ip_list, RuntimeState.ipList)
        add(R.string.tag_battery_pct, "%.0f%%".format(RuntimeState.batteryPct))
        add(R.string.tag_battery_status, BatteryUtils.getStatus(RuntimeState.batteryStatus))
        add(R.string.tag_battery_plugged, BatteryUtils.getPlugged(RuntimeState.batteryPlugged))
        add(R.string.tag_battery_info, RuntimeState.batteryInfo)
        add(
            R.string.tag_battery_info_simple,
            "%.0f%%".format(RuntimeState.batteryPct) +
                with(BatteryUtils.getPlugged(RuntimeState.batteryPlugged)) {
                    if (this == getString(R.string.battery_unknown)) "" else " - $this"
                }
        )
        add(
            R.string.tag_net_type,
            with(NetworkUtils.getNetStateType()) {
                if (this == NetworkUtils.NetState.NET_NO || this == NetworkUtils.NetState.NET_UNKNOWN)
                    this.name
                this.name.removePrefix("NET_")
            }
        )
        val appName = if (tagCanAppear(getString(R.string.tag_app_name))) AppUtils.getAppName(from) else ""
        add(R.string.tag_app_name, appName)
        val contactName = if (tagCanAppear(getString(R.string.tag_contact_name))) {
            val contacts = PhoneUtils.getContactByNumber(from)
            if (contacts.isNotEmpty()) contacts[0].name else getString(R.string.unknown_number)
        } else ""
        add(R.string.tag_contact_name, contactName)
        val phoneArea = if (tagCanAppear(getString(R.string.tag_phone_area))) PhoneUtils.getPhoneArea(from) else ""
        add(R.string.tag_phone_area, phoneArea)
        return result
    }

    fun getContentFromJson(jsonTemplate: String, ruleTitle: String = ""): String {
        var template = jsonTemplate.replace("null", "")
        if (TextUtils.isEmpty(template)) template = getString(R.string.tag_from)
        return replaceTemplate(template, "", "Gson", ruleTitle)
    }

    @SuppressLint("SimpleDateFormat")
    fun replaceTemplate(template: String, regexReplace: String = "", encoderName: String = "", ruleTitle: String = ""): String {
        return template.replaceTag(getString(R.string.tag_from), from, encoderName)
            .replaceTag(getString(R.string.tag_package_name), from, encoderName)
            .replaceTag(getString(R.string.tag_sms), content, encoderName)
            .replaceTag(getString(R.string.tag_msg), content, encoderName)
            .replaceTag(getString(R.string.tag_card_slot), simInfo, encoderName)
            .replaceTag(getString(R.string.tag_card_subid), subId.toString(), encoderName)
            .replaceTag(getString(R.string.tag_title), simInfo, encoderName)
            .replaceTag(getString(R.string.tag_uid), uid.toString(), encoderName)
            .replaceTag(getString(R.string.tag_rule_title), ruleTitle.replace("null", ""), encoderName)
            .replaceTag(
                getString(R.string.tag_receive_time),
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date),
                encoderName
            )
            .replaceTag(
                getString(R.string.tag_current_time),
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(Date()),
                encoderName
            )
            .replaceTag(getString(R.string.tag_device_name), extraDeviceMark.trim(), encoderName)
            .replaceTag(getString(R.string.tag_app_version), AppUtils.getAppVersionName(), encoderName)
            .replaceTag(
                getString(R.string.tag_call_type),
                CALL_TYPE_MAP[callType.toString()] ?: getString(R.string.unknown_call), encoderName
            )
            .replaceTag(getString(R.string.tag_ipv4), RuntimeState.ipv4, encoderName)
            .replaceTag(getString(R.string.tag_ipv6), RuntimeState.ipv6, encoderName)
            .replaceTag(getString(R.string.tag_ip_list), RuntimeState.ipList, encoderName)
            .replaceTag(getString(R.string.tag_battery_pct), "%.0f%%".format(RuntimeState.batteryPct), encoderName)
            .replaceTag(getString(R.string.tag_battery_status), BatteryUtils.getStatus(RuntimeState.batteryStatus), encoderName)
            .replaceTag(getString(R.string.tag_battery_plugged), BatteryUtils.getPlugged(RuntimeState.batteryPlugged), encoderName)
            .replaceTag(getString(R.string.tag_battery_info), RuntimeState.batteryInfo, encoderName)
            .replaceTag(
                getString(R.string.tag_battery_info_simple),
                "%.0f%%".format(RuntimeState.batteryPct)
                        + with(BatteryUtils.getPlugged(RuntimeState.batteryPlugged)) {
                    if (this == getString(R.string.battery_unknown)) "" else " - $this"
                },
                encoderName
            )
            .replaceTag(
                getString(R.string.tag_net_type), with(NetworkUtils.getNetStateType()) {
                    if (this == NetworkUtils.NetState.NET_NO || this == NetworkUtils.NetState.NET_UNKNOWN)
                        this.name
                    this.name.removePrefix("NET_")
                },
                encoderName
            )
            .replaceAppNameTag(from, encoderName)
            .replaceContactNameTag(encoderName)
            .replacePhoneAreaTag(encoderName)
            .regexReplace(regexReplace)
            .trim()
    }

    //正则替换内容
    private fun String.regexReplace(regexReplace: String): String {
        return if (TextUtils.isEmpty(regexReplace)) this else try {
            var newContent = this
            val lineArray = regexReplace.split("\\n".toRegex()).toTypedArray()
            for (line in lineArray) {
                val lineSplit = line.split("===".toRegex()).toTypedArray()
                if (lineSplit.isNotEmpty()) {
                    val regex = lineSplit[0]
                    val replacement =
                        if (lineSplit.size >= 2)
                            lineSplit[1].replace("\\\\n".toRegex(), "\n") else ""
                    newContent = newContent.replace(regex.toRegex(), replacement)
                }
            }
            newContent
        } catch (e: Exception) {
            Log.e("RegexReplace", "Failed to get the receiving phone number:" + e.message)
            this
        }
    }

    //替换标签（支持正则替换）
    private fun String.replaceTag(tag: String, info: String, encoderName: String = "", ignoreCase: Boolean = true): String {
        var result = when (encoderName) {
            "Gson" -> this.replace(tag, toJsonStr(info), ignoreCase)
            "URLEncoder" -> this.replace(tag, URLEncoder.encode(info, "UTF-8"), ignoreCase)
            else -> this.replace(tag, info, ignoreCase)
        }

        val tagName = tag.removePrefix("{{").removeSuffix("}}")
        //使用 (.+?) 而非 ([^=]+)：正则部分可能包含 "=" 字符（如 (?=...) 正向先行断言），([^=]+) 会提前截断导致标签解析失败
        val tagRegex = "\\{\\{${tagName}###(.+?)===(.*?)\\}\\}".toRegex()
        tagRegex.findAll(result).forEach {
            try {
                Log.d("MsgInfo", "tagRegex: ${it.value}, ${it.groupValues}")
                val regex = it.groupValues[1]
                val replacement = it.groupValues[2]
                val temp = info.replace(regex.toRegex(), replacement)
                Log.d("MsgInfo", "tagRegex: regex=$regex, replacement=$replacement, temp=$temp")
                result = when (encoderName) {
                    "Gson" -> this.replace(it.value, toJsonStr(temp), ignoreCase)
                    "URLEncoder" -> this.replace(it.value, URLEncoder.encode(temp, "UTF-8"), ignoreCase)
                    else -> this.replace(it.value, temp, ignoreCase)
                }
            } catch (e: Exception) {
                Log.e("MsgInfo", "Failed to replace tagRegex: ${e.message}")
            }
        }

        return result
    }

    //替换{{CONTACT_NAME}}标签
    private fun String.replaceContactNameTag(encoderName: String = ""): String {
        if (TextUtils.isEmpty(this)) return this
        if (this.indexOf(getString(R.string.tag_contact_name), ignoreCase = true) == -1) return this

        val contacts = PhoneUtils.getContactByNumber(from)
        var contactName = if (contacts.isNotEmpty()) contacts[0].name else getString(R.string.unknown_number)
        when (encoderName) {
            "Gson" -> contactName = toJsonStr(contactName)
            "URLEncoder" -> contactName = URLEncoder.encode(contactName, "UTF-8")
        }
        return this.replaceTag(getString(R.string.tag_contact_name), contactName)
    }

    //替换{{PHONE_AREA}}标签
    private fun String.replacePhoneAreaTag(encoderName: String = ""): String {
        if (TextUtils.isEmpty(this)) return this
        if (this.indexOf(getString(R.string.tag_phone_area), ignoreCase = true) == -1) return this

        var phoneArea = PhoneUtils.getPhoneArea(from)
        when (encoderName) {
            "Gson" -> phoneArea = toJsonStr(phoneArea)
            "URLEncoder" -> phoneArea = URLEncoder.encode(phoneArea, "UTF-8")
        }
        return this.replaceTag(getString(R.string.tag_phone_area), phoneArea)
    }

    //替换{{APP_NAME}}标签
    private fun String.replaceAppNameTag(packageName: String, encoderName: String = ""): String {
        if (TextUtils.isEmpty(this)) return this
        if (this.indexOf(getString(R.string.tag_app_name), ignoreCase = true) == -1) return this

        var appName = AppUtils.getAppName(packageName)

        when (encoderName) {
            "Gson" -> appName = toJsonStr(appName)
            "URLEncoder" -> appName = URLEncoder.encode(appName, "UTF-8")
        }

        return this.replaceTag(getString(R.string.tag_app_name), appName)
    }

    //直接插入json字符串需要转义
    private fun toJsonStr(string: String?): String {
        if (string == null) return "null"

        val jsonStr: String = Gson().toJson(string)
        return if (jsonStr.length >= 2) jsonStr.substring(1, jsonStr.length - 1) else jsonStr
    }

    override fun toString(): String {
        return "MsgInfo{" +
                "mobile='" + from + '\'' +
                ", content='" + content + '\'' +
                ", date=" + date +
                ", simInfo=" + simInfo +
                '}'
    }
}
