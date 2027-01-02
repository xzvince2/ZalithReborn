package com.xvince.zenith.ui.fragment.settings

import com.xvince.zenith.utils.anim.ViewReveal
import com.xvince.zenith.ui.dialog.EditTextDialog
import net.kdt.pojavlaunch.MinecraftGLSurface
import android.content.Context
import com.xvince.zenith.ui.dialog.SelectOptionDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import com.xvince.anim.AnimPlayer
import com.xvince.anim.animations.Animations
import com.xvince.zenith.R
import com.xvince.zenith.databinding.SettingsFragmentVideoBinding
import com.xvince.zenith.event.single.LauncherIgnoreNotchEvent
import com.xvince.zenith.feature.log.Logging
import com.xvince.zenith.plugins.driver.DriverPluginManager
import com.xvince.zenith.plugins.renderer.ApkRendererPlugin
import com.xvince.zenith.plugins.renderer.RendererPluginManager
import com.xvince.zenith.renderer.Renderers
import com.xvince.zenith.setting.AllSettings
import com.xvince.zenith.setting.AllStaticSettings
import com.xvince.zenith.task.Task
import com.xvince.zenith.task.TaskExecutors
import com.xvince.zenith.ui.dialog.LocalRendererPluginDialog
import com.xvince.zenith.ui.dialog.RendererOptionsDialog
import com.xvince.zenith.ui.dialog.TipDialog
import com.xvince.zenith.ui.fragment.settings.wrapper.BaseSettingsWrapper
import com.xvince.zenith.ui.fragment.settings.wrapper.ListSettingsWrapper
import com.xvince.zenith.ui.fragment.settings.wrapper.SeekBarSettingsWrapper
import com.xvince.zenith.ui.fragment.settings.wrapper.SwitchSettingsWrapper
import com.xvince.zenith.utils.ZHTools
import com.xvince.zenith.utils.file.FileTools
import com.xvince.zenith.utils.path.PathManager
import com.xvince.zenith.utils.path.UrlManager
import net.kdt.pojavlaunch.Tools
import net.kdt.pojavlaunch.contracts.OpenDocumentWithExtension
import org.apache.commons.io.FileUtils
import org.greenrobot.eventbus.EventBus
import java.io.File

class VideoSettingsFragment : AbstractSettingsFragment(R.layout.settings_fragment_video, SettingCategory.VIDEO) {
    private lateinit var binding: SettingsFragmentVideoBinding
    private lateinit var openDocumentLauncher: ActivityResultLauncher<Any>
    private lateinit var openDriverLauncher: ActivityResultLauncher<Any>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openDriverLauncher = registerForActivityResult(OpenDocumentWithExtension("zip", false)) { uris: List<Uri>? ->
            val uri = uris?.firstOrNull() ?: return@registerForActivityResult
            val context = requireContext().applicationContext
            Task.runTask {
                val file = FileTools.copyFileInBackground(context, uri, PathManager.DIR_CACHE.absolutePath)
                DriverPluginManager.importDriver(context, file).also { FileUtils.deleteQuietly(file) }
            }.ended(TaskExecutors.getAndroidUI()) { success ->
                val message = if (success == true) R.string.setting_driver_imported else R.string.setting_driver_import_failed
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }.execute()
        }
        openDocumentLauncher = registerForActivityResult(OpenDocumentWithExtension("zip", true)) { uris: List<Uri>? ->
            uris?.let { uriList ->
                val dialog = ZHTools.showTaskRunningDialog(requireActivity())
                Task.runTask {
                    val pluginFiles = mutableListOf<File>()
                    uriList.forEach { uri ->
                        val file = FileTools.copyFileInBackground(requireActivity(), uri, PathManager.DIR_CACHE.absolutePath)
                        pluginFiles.add(file)
                    }
                    pluginFiles.takeIf { it.isNotEmpty() }
                }.beforeStart(TaskExecutors.getAndroidUI()) {
                    dialog.show()
                }.ended { pluginFiles ->
                    pluginFiles?.let { files ->
                        var requiresRestart = false
                        files.forEach { pluginFile ->
                            val info = if (RendererPluginManager.importLocalRendererPlugin(pluginFile)) {
                                requiresRestart = true
                                "The renderer plugin has been successfully imported!"
                            } else {
                                "The renderer plugin import failed!"
                            }
                            Logging.i("VideoSettings", info)
                            FileUtils.deleteQuietly(pluginFile)
                        }
                        TaskExecutors.runInUIThread {
                            if (requiresRestart) {
                                TipDialog.Builder(requireActivity())
                                    .setTitle(R.string.generic_warning)
                                    .setMessage(R.string.setting_renderer_local_import_restart)
                                    .setWarning()
                                    .setConfirmClickListener { ZHTools.killProcess() }
                                    .showDialog()
                            } else {
                                TipDialog.Builder(requireActivity())
                                    .setTitle(R.string.generic_tip)
                                    .setMessage(R.string.setting_renderer_local_import_failed)
                                    .showDialog()
                            }
                        }
                    }
                }.onThrowable { e ->
                    Tools.showErrorRemote(e)
                }.finallyTask(TaskExecutors.getAndroidUI()) {
                    dialog.dismiss()
                }.execute()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = SettingsFragmentVideoBinding.inflate(layoutInflater)
        return binding.root
    }

    private fun reveal(view: View, show: Boolean, animate: Boolean) {
        if (animate) ViewReveal.set(view, show, Animations.BounceInDown, Animations.FadeOutUp)
        else view.visibility = if (show) View.VISIBLE else View.GONE
    }

    /** Only MobileGL has its options shown here */
    private fun updateRendererOptionsVisibility(animate: Boolean = false) {
        val selected = AllSettings.renderer.getValue()
        val isMobileGL = RendererPluginManager.getRendererList()
            .filterIsInstance<ApkRendererPlugin>()
            .any { it.uniqueIdentifier == selected && it.packageName.startsWith("top.mobilegl") && it.options.isNotEmpty() }
        reveal(binding.rendererOptionsLayout, isMobileGL, animate)
        val isPlugin = RendererPluginManager.getRendererList().any { it.uniqueIdentifier == selected }
        reveal(binding.sfpewLayout, isPlugin, animate)
    }

    private fun showResolution() {
        val value = AllSettings.customResolution.getValue()
        binding.customResolutionValue.text = value.ifEmpty { getString(R.string.custom_resolution_off) }
        //A custom size replaces the scale, so the slider does nothing while one is set
        val custom = value.isNotEmpty()
        binding.resolutionRatio.isEnabled = !custom
        listOf(binding.resolutionRatio, binding.resolutionRatioPreview, binding.resolutionRatioValue)
            .forEach { it.alpha = if (custom) 0.4f else 1f }
        binding.keepAspectRatioLayout.visibility = if (custom) View.VISIBLE else View.GONE
    }

    private fun chooseResolution() {
        val presets = listOf("", "640x480", "800x600", "1024x768", "1280x720")
        val names = listOf(getString(R.string.custom_resolution_off)) + presets.drop(1) + getString(R.string.custom_resolution_enter)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.custom_resolution)
            .setItems(names.toTypedArray()) { _, which ->
                if (which < presets.size) saveResolution(presets[which]) else enterResolution()
            }
            .show()
    }

    private fun enterResolution() {
        EditTextDialog.Builder(requireActivity())
            .setTitle(R.string.custom_resolution)
            .setHintText("800x600")
            .setEditText(AllSettings.customResolution.getValue())
            .setConfirmListener { input, _ ->
                val size = MinecraftGLSurface.parseResolution(input.text.toString())
                if (size == null) {
                    input.error = getString(R.string.custom_resolution_invalid)
                    false
                } else {
                    saveResolution("${size[0]}x${size[1]}")
                    true
                }
            }
            .showDialog()
    }

    private fun saveResolution(value: String) {
        AllSettings.customResolution.put(value).save()
        showResolution()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val context = requireActivity()

        val renderers = Renderers.getCompatibleRenderers(context).first
        val rendererWrapper = ListSettingsWrapper(
            context,
            AllSettings.renderer,
            binding.rendererLayout,
            binding.rendererTitle,
            binding.rendererValue,
            renderers.rendererNames.toTypedArray(),
            renderers.rendererIdentifier.toTypedArray()
        )

        ListSettingsWrapper(
            context,
            AllSettings.performancePreset,
            binding.performancePresetLayout,
            binding.performancePresetTitle,
            binding.performancePresetValue,
            arrayOf(
                getString(R.string.generic_default),
                getString(R.string.performance_preset_very_low),
                getString(R.string.performance_preset_low),
                getString(R.string.performance_preset_mid),
                getString(R.string.performance_preset_high),
                getString(R.string.performance_preset_very_high)
            ),
            arrayOf("default", "very_low", "low", "mid", "high", "very_high")
        )

        binding.rendererDownload.setOnClickListener { ZHTools.openLink(context, UrlManager.URL_FCL_RENDERER_PLUGIN) }

        rendererWrapper.onValueChanged = { updateRendererOptionsVisibility(true) }

        BaseSettingsWrapper(context, binding.rendererOptionsLayout) {
            val selected = AllSettings.renderer.getValue()
            val plugin = RendererPluginManager.getRendererList()
                .filterIsInstance<ApkRendererPlugin>()
                .find { it.uniqueIdentifier == selected }
            plugin?.let { RendererOptionsDialog(context, it).show() }
        }
        SwitchSettingsWrapper(context, AllSettings.sfpewLayer, binding.sfpewLayout, binding.sfpew)
        updateRendererOptionsVisibility()

        BaseSettingsWrapper(
            context,
            binding.rendererLocalImportLayout
        ) {
            openDocumentLauncher.launch("zip")
        }

        binding.rendererLocalImportManage.setOnClickListener {
            if (RendererPluginManager.getAllLocalRendererList().isNotEmpty()) {
                LocalRendererPluginDialog(requireActivity()).show()
            }
        }

        binding.driverImport.setOnClickListener { openDriverLauncher.launch("zip") }

        bindDriverList(context)
        binding.driverRemove.setOnClickListener { showRemoveDriverDialog(context) }

        binding.driverDownload.setOnClickListener { ZHTools.openLink(context, UrlManager.URL_FCL_DRIVER_PLUGIN) }

        BaseSettingsWrapper(context, binding.customResolutionLayout) { chooseResolution() }
        SwitchSettingsWrapper(
            context,
            AllSettings.keepAspectRatio,
            binding.keepAspectRatioLayout,
            binding.keepAspectRatio
        )

        val ignoreNotch = SwitchSettingsWrapper(
            context,
            AllSettings.ignoreNotch,
            binding.ignoreNotchLayout,
            binding.ignoreNotch
        )

        val ignoreNotchLauncher = SwitchSettingsWrapper(
            context,
            AllSettings.ignoreNotchLauncher,
            binding.ignoreNotchLauncherLayout,
            binding.ignoreNotchLauncher
        ).setOnCheckedChangeListener { _, _, listener ->
            listener.onSave()
            EventBus.getDefault().post(LauncherIgnoreNotchEvent())
        }

        if (!(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && AllStaticSettings.notchSize > 0)) {
            ignoreNotch.setGone()
            ignoreNotchLauncher.setGone()
        }

        SeekBarSettingsWrapper(
            context,
            AllSettings.resolutionRatio,
            binding.resolutionRatioLayout,
            binding.resolutionRatioTitle,
            binding.resolutionRatioSummary,
            binding.resolutionRatioValue,
            binding.resolutionRatio,
            "%"
        ).setOnSeekBarProgressChangeListener { progress ->
            changeResolutionRatioPreview(progress)
        }

        SwitchSettingsWrapper(
            context,
            AllSettings.sustainedPerformance,
            binding.sustainedPerformanceLayout,
            binding.sustainedPerformance
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.alternateSurface,
            binding.alternateSurfaceLayout,
            binding.alternateSurface
        )

        ListSettingsWrapper(
            context,
            AllSettings.graphicsBackend,
            binding.graphicsBackendLayout,
            binding.graphicsBackendTitle,
            binding.graphicsBackendValue,
            arrayOf(getString(R.string.setting_graphics_backend_default), "OpenGL", "Vulkan"),
            arrayOf("default", "opengl", "vulkan")
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.forceVsync,
            binding.forceVsyncLayout,
            binding.forceVsync
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.vsyncInZink,
            binding.vsyncInZinkLayout,
            binding.vsyncInZink
        )

        val zinkPreferSystemDriver = SwitchSettingsWrapper(
            context,
            AllSettings.zinkPreferSystemDriver,
            binding.zinkPreferSystemDriverLayout,
            binding.zinkPreferSystemDriver
        )
        if (!Tools.checkVulkanSupport(context.packageManager)) {
            zinkPreferSystemDriver.setGone()
        } else {
            zinkPreferSystemDriver.setOnCheckedChangeListener { buttonView, isChecked, listener ->
                if (isChecked and ZHTools.isAdrenoGPU()) {
                    TipDialog.Builder(requireActivity())
                        .setTitle(R.string.generic_warning)
                        .setMessage(R.string.setting_zink_driver_adreno)
                        .setWarning()
                        .setCancelable(false)
                        .setConfirmClickListener { listener.onSave() }
                        .setCancelClickListener { buttonView.isChecked = false }
                        .showDialog()
                } else {
                    listener.onSave()
                }
            }
        }

        changeResolutionRatioPreview(AllSettings.resolutionRatio.getValue())
        //After the slider is set up
        showResolution()
        computeVisibility()
    }

    private fun changeResolutionRatioPreview(progress: Int) {
        binding.resolutionRatioPreview.text = getResolutionRatioPreview(resources, progress)
    }

    override fun onChange() {
        super.onChange()
        computeVisibility()
    }

    private fun computeVisibility() {
        binding.apply {
            binding.forceVsyncLayout.visibility = if (AllSettings.alternateSurface.getValue()) View.VISIBLE else View.GONE
        }
    }

    override fun slideIn(animPlayer: AnimPlayer) {
        animPlayer.apply(AnimPlayer.Entry(binding.root, Animations.BounceInDown))
    }

    companion object {
        @JvmStatic
        fun getResolutionRatioPreview(resources: Resources, progress: Int): String {
            val metrics = Tools.currentDisplayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || width > height

            val progressFloat = progress.toFloat() / 100F
            val previewWidth = Tools.getDisplayFriendlyRes((if (isLandscape) width else height), progressFloat)
            val previewHeight = Tools.getDisplayFriendlyRes((if (isLandscape) height else width), progressFloat)

            return "$previewWidth x $previewHeight"
        }
    }

    private fun bindDriverList(context: Context) {
        val driverNames = DriverPluginManager.getDriverNameList().toTypedArray()
        ListSettingsWrapper(
            context,
            AllSettings.driver,
            binding.driverLayout,
            binding.driverTitle,
            binding.driverValue,
            driverNames,
            driverNames
        )
    }

    private fun showRemoveDriverDialog(context: Context) {
        val names = DriverPluginManager.getImportedNameList()
        if (names.isEmpty()) {
            Toast.makeText(context, R.string.setting_driver_remove_none, Toast.LENGTH_SHORT).show()
            return
        }
        SelectOptionDialog(context, R.string.setting_driver_remove, names.toTypedArray<CharSequence>(), { index ->
            val name = names[index]
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.setting_driver_remove)
                .setMessage(context.getString(R.string.setting_driver_remove_confirm, name))
                .setPositiveButton(R.string.generic_delete) { _, _ ->
                    DriverPluginManager.removeImported(name)
                    if (AllSettings.driver.getValue() == name) AllSettings.driver.reset()
                    bindDriverList(context)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }).show()
    }
}