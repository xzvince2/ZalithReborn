package com.xvince.zenith.ui.subassembly.menu

import android.view.View
import android.widget.RadioGroup
import android.widget.SeekBar
import com.xvince.zenith.R
import com.xvince.zenith.databinding.ViewGameMenuBinding
import com.xvince.zenith.feature.record.ScreenRecorder
import com.xvince.zenith.setting.AllSettings

/** The category rail of the game menu, and the settings that only need their value saved */
object GameMenuTabs {
    private var selected = 0

    @JvmStatic
    fun bind(binding: ViewGameMenuBinding) {
        bindTabs(binding)
        bindRecorder(binding)
        bindHaptics(binding)
    }

    private fun bindTabs(binding: ViewGameMenuBinding) = binding.run {
        val tabs = listOf(
            Triple(railGeneral, tabGeneral, R.string.game_menu_category_session),
            Triple(railDisplay, tabDisplay, R.string.game_menu_category_display),
            Triple(railFramegen, tabFramegen, R.string.frame_gen_title),
            Triple(railRecord, tabRecord, R.string.game_menu_category_record),
            Triple(railControls, tabControls, R.string.option_category_control),
            Triple(railTouch, tabTouch, R.string.game_menu_category_touch),
            Triple(railMouse, tabMouse, R.string.game_menu_category_mouse),
            Triple(railGyro, tabGyro, R.string.setting_category_gyro_controls)
        )
        //Frame generation is only offered when it can run on this device
        railFramegen.visibility = frameGenHeader.visibility
        //Its title is already at the top of the panel
        frameGenHeader.visibility = View.GONE

        fun select(index: Int) {
            selected = index
            tabs.forEachIndexed { i, (button, page, title) ->
                button.isSelected = i == index
                page.visibility = if (i == index) View.VISIBLE else View.GONE
                if (i == index) tabTitle.setText(title)
            }
            tabScroll.scrollTo(0, 0)
        }
        tabs.forEachIndexed { i, tab -> tab.first.setOnClickListener { select(i) } }
        select(if (tabs[selected].first.visibility == View.VISIBLE) selected else 0)
    }

    private fun bindRecorder(binding: ViewGameMenuBinding) = binding.run {
        recordFps.check(if (AllSettings.recordFps.getValue() == 60) R.id.record_fps_60 else R.id.record_fps_30)
        val quality = AllSettings.recordQuality.getValue().coerceIn(0, ScreenRecorder.QUALITIES.lastIndex)
        recordQuality.check(recordQuality.getChildAt(quality).id)
        recordAudio.check(if (AllSettings.recordMic.getValue()) R.id.record_audio_with_mic else R.id.record_audio_game)

        recordFps.setOnCheckedChangeListener { _, id ->
            AllSettings.recordFps.put(if (id == R.id.record_fps_60) 60 else 30).save()
        }
        recordQuality.setOnCheckedChangeListener { group: RadioGroup, id ->
            AllSettings.recordQuality.put(group.indexOfChild(group.findViewById(id))).save()
        }
        recordAudio.setOnCheckedChangeListener { _, id ->
            AllSettings.recordMic.put(id == R.id.record_audio_with_mic).save()
        }
    }

    private fun bindHaptics(binding: ViewGameMenuBinding) = binding.run {
        fun showStrength(value: Int) {
            hapticsStrengthLabel.text =
                "${root.context.getString(R.string.setting_haptics_strength_title)}: $value%"
        }

        haptics.isChecked = AllSettings.controlHaptics.getValue()
        hapticsStrengthLayout.visibility = if (haptics.isChecked) View.VISIBLE else View.GONE
        hapticsLayout.setOnClickListener { MenuUtils.toggleSwitchState(haptics) }
        haptics.setOnCheckedChangeListener { _, checked ->
            AllSettings.controlHaptics.put(checked).save()
            hapticsStrengthLayout.visibility = if (checked) View.VISIBLE else View.GONE
        }

        hapticsStrength.progress = AllSettings.controlHapticStrength.getValue()
        showStrength(hapticsStrength.progress)
        hapticsStrength.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) = showStrength(progress)
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar) {
                AllSettings.controlHapticStrength.put(bar.progress).save()
            }
        })
    }
}
