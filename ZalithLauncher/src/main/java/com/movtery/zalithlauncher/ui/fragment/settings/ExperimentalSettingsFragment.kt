package com.movtery.zalithlauncher.ui.fragment.settings

import com.movtery.zalithlauncher.ui.fragment.settings.wrapper.ListSettingsWrapper
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.movtery.zalithlauncher.feature.FrameGenTest
import java.io.File
import kotlin.concurrent.thread
import com.movtery.anim.AnimPlayer
import com.movtery.anim.animations.Animations
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.databinding.SettingsFragmentExperimentalBinding
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.fragment.settings.wrapper.SeekBarSettingsWrapper
import com.movtery.zalithlauncher.ui.fragment.settings.wrapper.SwitchSettingsWrapper

class ExperimentalSettingsFragment :
    AbstractSettingsFragment(R.layout.settings_fragment_experimental, SettingCategory.EXPERIMENTAL) {
    private lateinit var binding: SettingsFragmentExperimentalBinding

    private val pickDll = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { runFrameGenTest(it) }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = SettingsFragmentExperimentalBinding.inflate(layoutInflater)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val context = requireContext()

        binding.frameGenTest.setOnClickListener { onFrameGenTestClicked() }

        SwitchSettingsWrapper(
            context,
            AllSettings.frameGeneration,
            binding.frameGenerationLayout,
            binding.frameGeneration
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.dumpShaders,
            binding.dumpShadersLayout,
            binding.dumpShaders
        )

        SwitchSettingsWrapper(
            context,
            AllSettings.mesaGlThread,
            binding.mesaGlthreadLayout,
            binding.mesaGlthread
        )

        ListSettingsWrapper(
            context,
            AllSettings.jvmProfile,
            binding.jvmProfileLayout,
            binding.jvmProfileTitle,
            binding.jvmProfileValue,
            arrayOf(
                getString(R.string.generic_default),
                getString(R.string.jvm_profile_smooth),
                getString(R.string.jvm_profile_low_memory)
            ),
            arrayOf("default", "smooth", "low_memory")
        )

        ListSettingsWrapper(
            context,
            AllSettings.coreAffinity,
            binding.coreAffinityLayout,
            binding.coreAffinityTitle,
            binding.coreAffinityValue,
            arrayOf(
                getString(R.string.core_affinity_off),
                getString(R.string.core_affinity_fastest),
                getString(R.string.core_affinity_big),
                getString(R.string.core_affinity_all)
            ),
            arrayOf("off", "fastest", "big", "all")
        )

        val threads = (1..Runtime.getRuntime().availableProcessors()).map { it.toString() }
        ListSettingsWrapper(
            context,
            AllSettings.javaThreads,
            binding.javaThreadsLayout,
            binding.javaThreadsTitle,
            binding.javaThreadsValue,
            (listOf(getString(R.string.java_threads_auto)) + threads).toTypedArray(),
            (listOf("auto") + threads).toTypedArray()
        )

        SeekBarSettingsWrapper(
            context,
            AllSettings.tcVibrateDuration,
            binding.tcVibrateDurationLayout,
            binding.tcVibrateDurationTitle,
            binding.tcVibrateDurationSummary,
            binding.tcVibrateDurationValue,
            binding.tcVibrateDuration,
            "ms"
        )
    }

    private fun testFolder(context: Context) = File(context.filesDir, "framegen").apply { mkdirs() }

    private fun onFrameGenTestClicked() {
        val report = File(testFolder(requireContext()), "report.txt")
        val last = report.takeIf { it.exists() }?.readText()
        //Show an unfinished report first: it tells where a crash happened
        if (last != null && !last.trimEnd().endsWith("DONE")) {
            report.delete()
            showReport(last)
        } else {
            pickDll.launch(arrayOf("*/*"))
        }
    }

    private fun runFrameGenTest(uri: Uri) {
        val context = requireContext().applicationContext
        val folder = testFolder(context)
        binding.frameGenTest.isEnabled = false
        thread(name = "FrameGenTest") {
            val result = runCatching {
                val dll = File(folder, "Lossless.dll")
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    dll.outputStream().use { input.copyTo(it) }
                }
                val report = File(folder, "report.txt")
                FrameGenTest.load()
                FrameGenTest.run(dll.absolutePath, report.absolutePath)
                report.readText()
            }.getOrElse { "Test failed: $it" }

            activity?.runOnUiThread {
                if (isAdded) {
                    binding.frameGenTest.isEnabled = true
                    showReport(result)
                }
            }
        }
    }

    private fun showReport(text: String) {
        val context = requireContext()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.frame_gen_test)
            .setMessage(text)
            .setPositiveButton(android.R.string.copy) { _, _ ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("framegen", text))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun slideIn(animPlayer: AnimPlayer) {
        animPlayer.apply(AnimPlayer.Entry(binding.root, Animations.BounceInDown))
    }
}