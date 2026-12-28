package com.movtery.zalithlauncher.ui.fragment.settings

import com.movtery.zalithlauncher.ui.fragment.settings.wrapper.ListSettingsWrapper
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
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
        uri?.let { importDll(it) }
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

        refreshFrameGen()
        binding.frameGenImport.setOnClickListener { pickDll.launch(arrayOf("*/*")) }
        binding.frameGenType.setOnClickListener { showFrameGenTypes() }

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

    private fun dllFile(context: Context) = File(context.filesDir, "framegen/Lossless.dll")

    /** LSFG can't be chosen without the DLL */
    private fun frameGenEngine(): String =
        if (dllFile(requireContext()).exists()) AllSettings.frameGenEngine.getValue() else "winfg"

    private fun refreshFrameGen() {
        val hasDll = dllFile(requireContext()).exists()
        val lsfg = frameGenEngine() == "lsfg"
        binding.frameGenType.text = getString(R.string.frame_gen_type, if (lsfg) "LSFG" else "Win-FG")
        binding.frameGenImport.setText(if (hasDll) R.string.frame_gen_reinstall else R.string.frame_gen_import)
        //Without a DLL the button stays usable, otherwise LSFG could never be unlocked
        binding.frameGenImport.isEnabled = lsfg || !hasDll
    }

    private fun showFrameGenTypes() {
        val hasDll = dllFile(requireContext()).exists()
        PopupMenu(requireContext(), binding.frameGenType).apply {
            menu.add(0, 0, 0, if (hasDll) "LSFG" else getString(R.string.frame_gen_lsfg_needs_dll)).isEnabled = hasDll
            menu.add(0, 1, 1, "Win-FG")
            setOnMenuItemClickListener {
                AllSettings.frameGenEngine.put(if (it.itemId == 0) "lsfg" else "winfg").save()
                refreshFrameGen()
                true
            }
        }.show()
    }

    private fun importDll(uri: Uri) {
        val context = requireContext().applicationContext
        val target = dllFile(context).apply { parentFile?.mkdirs() }
        binding.frameGenImport.isEnabled = false
        thread(name = "ImportLosslessDll") {
            //Copied aside first, so a wrong file doesn't replace a working one
            val temp = File(target.path + ".tmp")
            val result = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    temp.outputStream().use { input.copyTo(it) }
                }
                //Every Windows DLL starts with "MZ"
                val header = temp.inputStream().use { byteArrayOf(it.read().toByte(), it.read().toByte()) }
                check(header.contentEquals("MZ".toByteArray()) && temp.renameTo(target))
                AllSettings.frameGenEngine.put("lsfg").save()
            }
            temp.delete()

            activity?.runOnUiThread {
                if (isAdded) {
                    refreshFrameGen()
                    Toast.makeText(
                        context,
                        if (result.isSuccess) R.string.frame_gen_imported else R.string.frame_gen_invalid,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    override fun slideIn(animPlayer: AnimPlayer) {
        animPlayer.apply(AnimPlayer.Entry(binding.root, Animations.BounceInDown))
    }
}