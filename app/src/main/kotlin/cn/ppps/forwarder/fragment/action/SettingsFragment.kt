package cn.ppps.forwarder.fragment.action

import android.annotation.SuppressLint
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.gson.Gson
import com.hjq.permissions.OnPermissionCallback
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.permission.PermissionLists
import com.hjq.permissions.permission.base.IPermission
import cn.ppps.forwarder.R
import cn.ppps.forwarder.core.BaseFragment
import cn.ppps.forwarder.databinding.FragmentTasksActionSettingsBinding
import cn.ppps.forwarder.entity.MsgInfo
import cn.ppps.forwarder.entity.TaskSetting
import cn.ppps.forwarder.entity.action.SettingsSetting
import cn.ppps.forwarder.service.NotificationService
import cn.ppps.forwarder.utils.CommonUtils
import cn.ppps.forwarder.utils.KEY_BACK_DATA_ACTION
import cn.ppps.forwarder.utils.KEY_BACK_DESCRIPTION_ACTION
import cn.ppps.forwarder.utils.KEY_EVENT_DATA_ACTION
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.TASK_ACTION_SETTINGS
import cn.ppps.forwarder.utils.TaskWorker
import cn.ppps.forwarder.utils.XToastUtils
import cn.ppps.forwarder.workers.ActionWorker
import com.xuexiang.xaop.annotation.SingleClick
import com.xuexiang.xpage.annotation.Page
import com.xuexiang.xrouter.annotation.AutoWired
import com.xuexiang.xrouter.launcher.XRouter
import com.xuexiang.xui.utils.CountDownButtonHelper
import com.xuexiang.xui.widget.actionbar.TitleBar
import java.util.Date

@Page(name = "Settings")
@Suppress("PrivatePropertyName", "DEPRECATION")
class SettingsFragment : BaseFragment<FragmentTasksActionSettingsBinding?>(), View.OnClickListener {

    private val TAG: String = SettingsFragment::class.java.simpleName
    private var titleBar: TitleBar? = null
    private var mCountDownHelper: CountDownButtonHelper? = null

    @JvmField
    @AutoWired(name = KEY_EVENT_DATA_ACTION)
    var eventData: String? = null

    override fun initArgs() {
        XRouter.getInstance().inject(this)
    }

    override fun viewBindingInflate(
        inflater: LayoutInflater,
        container: ViewGroup,
    ): FragmentTasksActionSettingsBinding {
        return FragmentTasksActionSettingsBinding.inflate(inflater, container, false)
    }

    override fun initTitle(): TitleBar? {
        titleBar = super.initTitle()!!.setImmersive(false).setTitle(R.string.task_settings)
        return titleBar
    }

    /**
     * 初始化控件
     */
    override fun initViews() {
        //测试按钮增加倒计时，避免重复点击
        mCountDownHelper = CountDownButtonHelper(binding!!.btnTest, 1)
        mCountDownHelper!!.setOnCountDownListener(object : CountDownButtonHelper.OnCountDownListener {
            override fun onCountDown(time: Int) {
                binding!!.btnTest.text = String.format(getString(R.string.seconds_n), time)
            }

            override fun onFinished() {
                binding!!.btnTest.text = getString(R.string.test)
            }
        })

        Log.d(TAG, "initViews eventData:$eventData")
        var settingVo = SettingsSetting(getString(R.string.task_settings_tips))
        if (eventData != null) {
            settingVo = Gson().fromJson(eventData, SettingsSetting::class.java)
            Log.d(TAG, "initViews settingVo:$settingVo")
        }
        binding!!.sbEnableSms.isChecked = settingVo.enableSms
        binding!!.sbEnablePhone.isChecked = settingVo.enablePhone
        binding!!.scbCallType1.isChecked = settingVo.enableCallType1
        binding!!.scbCallType2.isChecked = settingVo.enableCallType2
        binding!!.scbCallType3.isChecked = settingVo.enableCallType3
        binding!!.scbCallType4.isChecked = settingVo.enableCallType4
        binding!!.scbCallType5.isChecked = settingVo.enableCallType5
        binding!!.scbCallType6.isChecked = settingVo.enableCallType6
        binding!!.sbEnableAppNotify.isChecked = settingVo.enableAppNotify
        binding!!.scbCancelAppNotify.isChecked = settingVo.enableCancelAppNotify
        binding!!.scbNotUserPresent.isChecked = settingVo.enableNotUserPresent
    }

    override fun onDestroyView() {
        if (mCountDownHelper != null) mCountDownHelper!!.recycle()
        super.onDestroyView()
    }

    @SuppressLint("SetTextI18n")
    override fun initListeners() {
        binding!!.btnTest.setOnClickListener(this)
        binding!!.btnDel.setOnClickListener(this)
        binding!!.btnSave.setOnClickListener(this)

        binding!!.sbEnableSms.setOnCheckedChangeListener { _: CompoundButton?, isChecked: Boolean ->
            if (isChecked) {
                XXPermissions.with(this)
                    // 接收 WAP 推送消息
                    .permission(PermissionLists.getReceiveWapPushPermission())
                    // 接收彩信
                    .permission(PermissionLists.getReceiveMmsPermission())
                    // 接收短信
                    .permission(PermissionLists.getReceiveSmsPermission())
                    // 发送短信
                    //.permission(PermissionLists.getSendSmsPermission())
                    // 读取短信
                    .permission(PermissionLists.getReadSmsPermission())
                    .request(object : OnPermissionCallback {
                        override fun onResult(grantedList: MutableList<IPermission>, deniedList: MutableList<IPermission>) {
                            val allGranted = deniedList.isEmpty()
                            if (!allGranted) {
                                // 判断请求失败的权限是否被用户勾选了不再询问的选项
                                val doNotAskAgain = XXPermissions.isDoNotAskAgainPermissions(requireActivity(), deniedList)
                                if (doNotAskAgain) {
                                    XToastUtils.error(R.string.toast_denied_never)
                                    // 如果是被永久拒绝就跳转到应用权限系统设置页面
                                    XXPermissions.startPermissionActivity(requireContext(), deniedList)
                                }
                                // 处理权限请求失败的逻辑
                                binding!!.sbEnableSms.isChecked = false
                                return
                            }
                            // 处理权限请求成功的逻辑
                            XToastUtils.info(R.string.toast_granted_all)
                        }
                    })
            }
        }

        binding!!.sbEnablePhone.setOnCheckedChangeListener { _: CompoundButton?, isChecked: Boolean ->
            if (isChecked) {
                XXPermissions.with(this)
                    // 读取电话状态
                    .permission(PermissionLists.getReadPhoneStatePermission())
                    // 读取手机号码
                    .permission(PermissionLists.getReadPhoneNumbersPermission())
                    // 读取通话记录
                    .permission(PermissionLists.getReadCallLogPermission())
                    // 读取联系人
                    .permission(PermissionLists.getReadContactsPermission())
                    .request(object : OnPermissionCallback {
                        override fun onResult(grantedList: MutableList<IPermission>, deniedList: MutableList<IPermission>) {
                            val allGranted = deniedList.isEmpty()
                            if (!allGranted) {
                                // 判断请求失败的权限是否被用户勾选了不再询问的选项
                                val doNotAskAgain = XXPermissions.isDoNotAskAgainPermissions(requireActivity(), deniedList)
                                if (doNotAskAgain) {
                                    XToastUtils.error(R.string.toast_denied_never)
                                    // 如果是被永久拒绝就跳转到应用权限系统设置页面
                                    XXPermissions.startPermissionActivity(requireContext(), deniedList)
                                }
                                // 处理权限请求失败的逻辑
                                binding!!.sbEnablePhone.isChecked = false
                                return
                            }
                            // 处理权限请求成功的逻辑
                            XToastUtils.info(R.string.toast_granted_all)
                        }
                    })
            }
        }

        binding!!.sbEnableAppNotify.setOnCheckedChangeListener { _: CompoundButton?, isChecked: Boolean ->
            if (isChecked) {
                XXPermissions.with(this)
                    .permission(
                        PermissionLists.getBindNotificationListenerServicePermission(
                            NotificationService::class.java
                        )
                    )
                    .request(object : OnPermissionCallback {
                        override fun onResult(grantedList: MutableList<IPermission>, deniedList: MutableList<IPermission>) {
                            val allGranted = deniedList.isEmpty()
                            if (!allGranted) {
                                binding!!.sbEnableAppNotify.isChecked = false
                                XToastUtils.error(R.string.tips_notification_listener)
                                return
                            }
                            binding!!.sbEnableAppNotify.isChecked = true
                            CommonUtils.toggleNotificationListenerService(requireContext())
                        }
                    })
            }
        }

    }

    @SingleClick
    override fun onClick(v: View) {
        try {
            when (v.id) {
                R.id.btn_test -> {
                    mCountDownHelper?.start()
                    try {
                        val settingVo = checkSetting()
                        Log.d(TAG, settingVo.toString())
                        val taskAction = TaskSetting(TASK_ACTION_SETTINGS, getString(R.string.task_settings), settingVo.description, Gson().toJson(settingVo), requestCode)
                        val taskActionsJson = Gson().toJson(arrayListOf(taskAction))
                        val msgInfo = MsgInfo("task", getString(R.string.task_settings), settingVo.description, Date(), getString(R.string.task_settings))
                        val actionData = Data.Builder().putLong(TaskWorker.TASK_ID, 0).putString(TaskWorker.TASK_ACTIONS, taskActionsJson).putString(TaskWorker.MSG_INFO, Gson().toJson(msgInfo)).build()
                        val actionRequest = OneTimeWorkRequestBuilder<ActionWorker>().setInputData(actionData).build()
                        WorkManager.getInstance().enqueue(actionRequest)
                    } catch (e: Exception) {
                        mCountDownHelper?.finish()
                        e.printStackTrace()
                        Log.e(TAG, "onClick error: ${e.message}")
                        XToastUtils.error(e.message.toString(), 30000)
                    }
                    return
                }

                R.id.btn_del -> {
                    popToBack()
                    return
                }

                R.id.btn_save -> {
                    val settingVo = checkSetting()
                    val intent = Intent()
                    intent.putExtra(KEY_BACK_DESCRIPTION_ACTION, settingVo.description)
                    intent.putExtra(KEY_BACK_DATA_ACTION, Gson().toJson(settingVo))
                    setFragmentResult(TASK_ACTION_SETTINGS, intent)
                    popToBack()
                    return
                }
            }
        } catch (e: Exception) {
            XToastUtils.error(e.message.toString(), 30000)
            e.printStackTrace()
            Log.e(TAG, "onClick error: ${e.message}")
        }
    }

    //检查设置
    @SuppressLint("SetTextI18n")
    private fun checkSetting(): SettingsSetting {
        val enableList = mutableListOf<String>()
        val disableList = mutableListOf<String>()

        val enableSms = binding!!.sbEnableSms.isChecked
        if (enableSms) enableList.add(getString(R.string.forward_sms)) else disableList.add(getString(R.string.forward_sms))

        val enablePhone = binding!!.sbEnablePhone.isChecked
        if (enablePhone) enableList.add(getString(R.string.forward_calls)) else disableList.add(getString(R.string.forward_calls))
        val enableCallType1 = binding!!.scbCallType1.isChecked
        val enableCallType2 = binding!!.scbCallType2.isChecked
        val enableCallType3 = binding!!.scbCallType3.isChecked
        val enableCallType4 = binding!!.scbCallType4.isChecked
        val enableCallType5 = binding!!.scbCallType5.isChecked
        val enableCallType6 = binding!!.scbCallType6.isChecked
        if (enablePhone && !enableCallType1 && !enableCallType2 && !enableCallType3 && !enableCallType4 && !enableCallType5 && !enableCallType6) {
            throw Exception(getString(R.string.enable_phone_fw_tips))
        }

        val enableAppNotify = binding!!.sbEnableAppNotify.isChecked
        if (enableAppNotify) enableList.add(getString(R.string.forward_app_notify)) else disableList.add(getString(R.string.forward_app_notify))
        val enableCancelAppNotify = binding!!.scbCancelAppNotify.isChecked
        val enableNotUserPresent = binding!!.scbNotUserPresent.isChecked

        val description = StringBuilder()
        if (enableList.isNotEmpty()) {
            description.append(" ").append(getString(R.string.enable_function)).append(": ").append(enableList.joinToString(","))
        }
        if (disableList.isNotEmpty()) {
            description.append(" ").append(getString(R.string.disable_function)).append(": ").append(disableList.joinToString(","))
        }

        return SettingsSetting(description.toString().trim(), enableSms, enablePhone, enableCallType1, enableCallType2, enableCallType3, enableCallType4, enableCallType5, enableCallType6, enableAppNotify, enableCancelAppNotify, enableNotUserPresent)
    }
}
