package com.xvince.zenith.ui.fragment.settings

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.xvince.zenith.feature.backup.BackupManager
import com.xvince.zenith.task.Task
import com.xvince.zenith.theme.CustomTheme
import com.xvince.zenith.theme.CustomThemeDialog
import com.xvince.zenith.task.TaskExecutors
import com.xvince.zenith.ui.dialog.TipDialog
import net.kdt.pojavlaunch.Tools
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.xvince.anim.AnimPlayer
import com.xvince.anim.animations.Animations
import com.xvince.zenith.R
import com.xvince.zenith.databinding.SettingsFragmentLauncherBinding
import com.xvince.zenith.event.single.PageOpacityChangeEvent
import com.xvince.zenith.feature.update.UpdateUtils
import com.xvince.zenith.setting.AllSettings
import com.xvince.zenith.ui.fragment.CustomBackgroundFragment
import com.xvince.zenith.ui.fragment.FragmentWithAnim
import com.xvince.zenith.ui.fragment.settings.wrapper.BaseSettingsWrapper
import com.xvince.zenith.ui.fragment.settings.wrapper.ListSettingsWrapper
import com.xvince.zenith.ui.fragment.settings.wrapper.SeekBarSettingsWrapper
import com.xvince.zenith.ui.fragment.settings.wrapper.SwitchSettingsWrapper
import com.xvince.zenith.utils.CleanUpCache.Companion.start
import com.xvince.zenith.utils.ZHTools
import net.kdt.pojavlaunch.LauncherActivity
import org.greenrobot.eventbus.EventBus

class LauncherSettingsFragment() : AbstractSettingsFragment(R.layout.settings_fragment_launcher, SettingCategory.LAUNCHER) {
    private lateinit var binding: SettingsFragmentLauncherBinding
    private var parentFragment: FragmentWithAnim? = null

    constructor(parentFragment: FragmentWithAnim?) : this() {
        this.parentFragment = parentFragment
    }

    private var backupCategories: Set<BackupManager.Category> = emptySet()
    private val createBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@registerForActivityResult
        val categories = backupCategories
        runBackupTask(R.string.backup_done, restart = false) { context ->
            context.contentResolver.openOutputStream(uri, "wt")!!.use { BackupManager.export(categories, it) }
        }
    }
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        runBackupTask(R.string.backup_restored, restart = true) { context ->
            context.contentResolver.openInputStream(uri)!!.use { BackupManager.restore(it) }
        }
    }

    private fun chooseBackupContents() {
        val names = arrayOf(R.string.backup_settings, R.string.backup_controls, R.string.backup_instances,
            R.string.backup_game_files, R.string.backup_accounts).map { getString(it) }.toTypedArray()
        val checked = booleanArrayOf(true, true, true, false, false)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.backup_title)
            .setMultiChoiceItems(names, checked) { _, index, isChecked -> checked[index] = isChecked }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.generic_confirm) { _, _ ->
                backupCategories = BackupManager.Category.entries.filter { checked[it.ordinal] }.toSet()
                if (backupCategories.isNotEmpty()) createBackup.launch("zenith-backup.zip")
            }
            .show()
    }

    private fun runBackupTask(doneMessage: Int, restart: Boolean, work: (Context) -> Unit) {
        val activity = requireActivity()
        val dialog = ZHTools.showTaskRunningDialog(activity)
        Task.runTask { work(activity) }
            .ended(TaskExecutors.getAndroidUI()) {
                if (restart) {
                    TipDialog.Builder(activity)
                        .setTitle(R.string.generic_tip)
                        .setMessage(doneMessage)
                        .setCancelable(false)
                        .setConfirmClickListener { ZHTools.killProcess() }
                        .showDialog()
                } else Toast.makeText(activity, doneMessage, Toast.LENGTH_LONG).show()
            }
            .finallyTask(TaskExecutors.getAndroidUI()) { dialog.dismiss() }
            .onThrowable { Tools.showErrorRemote(it) }
            .execute()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = SettingsFragmentLauncherBinding.inflate(layoutInflater)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val context = requireContext()

        SwitchSettingsWrapper(
            context,
            AllSettings.checkLibraries,
            binding.checkLibrariesLayout,
            binding.checkLibraries
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.verifyManifest,
            binding.verifyManifestLayout,
            binding.verifyManifest
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.resourceImageCache,
            binding.resourceImageCacheLayout,
            binding.resourceImageCache
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.addFullResourceName,
            binding.addFullResourceNameLayout,
            binding.addFullResourceName
        )

        ListSettingsWrapper(
            context,
            AllSettings.downloadSource,
            binding.downloadSourceLayout,
            binding.downloadSourceTitle,
            binding.downloadSourceValue,
            R.array.download_source_names, R.array.download_source_values
        )

        SeekBarSettingsWrapper(
            context,
            AllSettings.maxDownloadThreads,
            binding.maxDownloadThreadsLayout,
            binding.maxDownloadThreadsTitle,
            binding.maxDownloadThreadsSummary,
            binding.maxDownloadThreadsValue,
            binding.maxDownloadThreads,
            ""
        )

        ListSettingsWrapper(
            context,
            AllSettings.launcherTheme,
            binding.launcherThemeLayout,
            binding.launcherThemeTitle,
            binding.launcherThemeValue,
            R.array.launcher_theme_names, R.array.launcher_theme_values
        ).setRequiresReboot()

        ListSettingsWrapper(
            context,
            AllSettings.launcherAccent,
            binding.launcherAccentLayout,
            binding.launcherAccentTitle,
            binding.launcherAccentValue,
            R.array.launcher_accent_names, R.array.launcher_accent_values
        ).setRequiresReboot()

        SeekBarSettingsWrapper(
            context,
            AllSettings.uiScale,
            binding.uiScaleLayout,
            binding.uiScaleTitle,
            binding.uiScaleSummary,
            binding.uiScaleValue,
            binding.uiScale,
            "%"
        ).setRequiresReboot()

        BaseSettingsWrapper(
            context,
            binding.customBackgroundLayout
        ) {
            parentFragment?.apply {
                ZHTools.swapFragmentWithAnim(
                    this,
                    CustomBackgroundFragment::class.java,
                    CustomBackgroundFragment.TAG,
                    null
                )
            }
        }

        SwitchSettingsWrapper(
            context,
            AllSettings.animation,
            binding.animationLayout,
            binding.animation
        )

        ListSettingsWrapper(
            context, AllSettings.animationStyle, binding.animationStyleLayout, binding.animationStyleTitle,
            binding.animationStyleValue, R.array.animation_style_names, R.array.animation_style_values
        )

        SeekBarSettingsWrapper(
            context,
            AllSettings.animationSpeed,
            binding.animationSpeedLayout,
            binding.animationSpeedTitle,
            binding.animationSpeedSummary,
            binding.animationSpeedValue,
            binding.animationSpeed,
            "ms"
        )

        SeekBarSettingsWrapper(
            context,
            AllSettings.pageOpacity,
            binding.pageOpacityLayout,
            binding.pageOpacityTitle,
            binding.pageOpacitySummary,
            binding.pageOpacityValue,
            binding.pageOpacity,
            "%"
        ).setOnSeekBarProgressChangeListener {
            EventBus.getDefault().post(PageOpacityChangeEvent(it))
        }

        BaseSettingsWrapper(context, binding.customThemeLayout) {
            CustomThemeDialog(requireActivity()) {
                TipDialog.Builder(requireActivity())
                    .setTitle(R.string.generic_tip)
                    .setMessage(R.string.setting_reboot_tip)
                    .setConfirmClickListener { ZHTools.killProcess() }
                    .showDialog()
            }.show()
        }.apply { if (!CustomTheme.isSupported) setGone() }

        BaseSettingsWrapper(context, binding.backupLayout) { chooseBackupContents() }
        BaseSettingsWrapper(context, binding.restoreLayout) { openBackup.launch(arrayOf("application/zip")) }

        SwitchSettingsWrapper(
            context,
            AllSettings.enableLogOutput,
            binding.enableLogOutputLayout,
            binding.enableLogOutput
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.quitLauncher,
            binding.quitLauncherLayout,
            binding.quitLauncher
        )

        BaseSettingsWrapper(
            context,
            binding.cleanUpCacheLayout
        ) {
            start(context)
        }

        BaseSettingsWrapper(
            context,
            binding.checkUpdateLayout
        ) {
            UpdateUtils.checkDownloadedPackage(context, force = true, ignore = false)
        }

        SwitchSettingsWrapper(context, AllSettings.discordActivity, binding.discordActivityLayout, binding.discordActivity)

        SwitchSettingsWrapper(
            context,
            AllSettings.acceptPreReleaseUpdates,
            binding.acceptPreReleaseUpdatesLayout,
            binding.acceptPreReleaseUpdates
        )

        val notificationPermissionRequest = SwitchSettingsWrapper(
            context,
            AllSettings.notificationPermissionRequest,
            binding.notificationPermissionRequestLayout,
            binding.notificationPermissionRequest
        )
        setupNotificationRequestPreference(notificationPermissionRequest)
    }

    override fun slideIn(animPlayer: AnimPlayer) {
        animPlayer.apply(AnimPlayer.Entry(binding.root, Animations.BounceInDown))
    }

    private fun setupNotificationRequestPreference(notificationPermissionRequest: SwitchSettingsWrapper) {
        val activity = requireActivity()
        if (activity is LauncherActivity) {
            if (ZHTools.checkForNotificationPermission()) notificationPermissionRequest.setGone()
            notificationPermissionRequest.switchView.setOnCheckedChangeListener { _, _ ->
                activity.askForNotificationPermission {
                    notificationPermissionRequest.mainView.visibility = View.GONE
                }
            }
        } else {
            notificationPermissionRequest.mainView.visibility = View.GONE
        }
    }
}