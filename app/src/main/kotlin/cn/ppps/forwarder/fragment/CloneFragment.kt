package cn.ppps.forwarder.fragment

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import cn.ppps.forwarder.R
import cn.ppps.forwarder.core.BaseFragment
import cn.ppps.forwarder.databinding.FragmentCloneBinding
import cn.ppps.forwarder.entity.CloneInfo
import cn.ppps.forwarder.utils.BackupUtils
import cn.ppps.forwarder.utils.CommonUtils
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.XToastUtils
import cn.ppps.forwarder.utils.motion.AnimeMotion
import com.google.gson.GsonBuilder
import com.hjq.permissions.OnPermissionCallback
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.permission.PermissionLists
import com.hjq.permissions.permission.base.IPermission
import com.xuexiang.xpage.annotation.Page
import com.xuexiang.xui.widget.actionbar.TitleBar
import java.io.File

/**
 * Local-only backup/restore. Active-control network clone and Frpc payloads
 * were removed; the backup file stays in the public Downloads directory.
 */
@Page(name = "一键换新机")
class CloneFragment : BaseFragment<FragmentCloneBinding?>(), View.OnClickListener {

    private val TAG: String = CloneFragment::class.java.simpleName
    private val backupFile = "SmsForwarder.json"

    override fun viewBindingInflate(
        inflater: LayoutInflater,
        container: ViewGroup,
    ): FragmentCloneBinding {
        return FragmentCloneBinding.inflate(inflater, container, false)
    }

    override fun initTitle(): TitleBar? {
        val titleBar = super.initTitle()!!.setImmersive(false)
        titleBar.setTitle(R.string.api_clone)
        return titleBar
    }

    override fun initViews() {
        binding!!.tvBackupPath.text = backupFilePath().absolutePath
        AnimeMotion.attachSpringPress(binding!!.btnExport, 0.95f)
        AnimeMotion.attachSpringPress(binding!!.btnImport, 0.95f)
        val root = binding!!.root
        root.post {
            val children = (0 until root.childCount).map { root.getChildAt(it) }
            AnimeMotion.staggerEnter(children, fromYDp = 16f, fromScale = 0.96f, stepMs = 40L)
        }
    }

    override fun initListeners() {
        binding!!.btnExport.setOnClickListener(this)
        binding!!.btnImport.setOnClickListener(this)
    }

    override fun onClick(v: View) {
        when (v.id) {
            R.id.btn_export -> withStoragePermission { exportBackup() }
            R.id.btn_import -> withStoragePermission { importBackup() }
        }
    }

    private fun backupFileDirectory(): File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    private fun backupFile(): File = File(backupFileDirectory(), backupFile)

    private fun backupFilePath(): File = backupFile()

    private fun storagePermissionGranted(): Boolean = ContextCompat.checkSelfPermission(
        requireContext(), Manifest.permission.MANAGE_EXTERNAL_STORAGE
    ) == PackageManager.PERMISSION_GRANTED

    private fun withStoragePermission(action: () -> Unit) {
        if (storagePermissionGranted()) {
            action()
            return
        }
        XXPermissions.with(this)
            .permission(PermissionLists.getManageExternalStoragePermission())
            .request(object : OnPermissionCallback {
                override fun onResult(grantedList: MutableList<IPermission>, deniedList: MutableList<IPermission>) {
                    if (deniedList.isEmpty()) {
                        action()
                    } else {
                        XToastUtils.error(R.string.storage_permission_tips)
                    }
                }
            })
    }

    private fun exportBackup() {
        try {
            val dir = backupFileDirectory()
            if (!dir.exists()) dir.mkdirs()
            val file = backupFile()
            file.writeText(GsonBuilder().setPrettyPrinting().create().toJson(BackupUtils.exportSettings()))
            binding!!.tvBackupPath.text = file.absolutePath
            XToastUtils.success(R.string.export_succeeded)
        } catch (e: Exception) {
            Log.e(TAG, "exportBackup failed: ${e.message}")
            XToastUtils.error(R.string.export_failed)
        }
    }

    private fun importBackup() {
        val file = backupFile()
        if (!file.exists()) {
            XToastUtils.error(R.string.import_failed_file_not_exist)
            return
        }
        try {
            val cloneInfo = GsonBuilder().create().fromJson(file.readText(), CloneInfo::class.java)
                ?: throw IllegalArgumentException("empty backup")
            BackupUtils.restoreSettings(cloneInfo)
            XToastUtils.success(R.string.import_succeeded)
            CommonUtils.restartApplication()
        } catch (e: Exception) {
            Log.e(TAG, "importBackup failed: ${e.message}")
            XToastUtils.error(getString(R.string.import_failed) + (e.message ?: ""))
        }
    }
}
