package com.movtery.zalithlauncher.ui.fragment.settings

import com.movtery.zalithlauncher.ui.fragment.settings.wrapper.ListSettingsWrapper
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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

    override fun slideIn(animPlayer: AnimPlayer) {
        animPlayer.apply(AnimPlayer.Entry(binding.root, Animations.BounceInDown))
    }
}