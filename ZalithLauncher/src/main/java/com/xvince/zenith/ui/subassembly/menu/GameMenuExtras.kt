package com.xvince.zenith.ui.subassembly.menu

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.xvince.zenith.R
import com.xvince.zenith.databinding.ViewGameMenuBinding
import com.xvince.zenith.setting.AllSettings
import com.xvince.zenith.setting.unit.BooleanSettingUnit
import com.xvince.zenith.setting.unit.IntSettingUnit
import com.xvince.zenith.setting.unit.StringSettingUnit
import com.xvince.zenith.ui.dialog.SelectOptionDialog

/** The rest of the launcher's in-game settings, so they can be changed without leaving the game */
object GameMenuExtras {
    /** Applies a changed setting to the running game */
    interface Host {
        fun refreshPerfHud()
        fun refreshFloatingButton()
        fun reloadControls()
        fun refreshMouse()
        fun restartGyro()
    }

    @JvmStatic
    fun bind(binding: ViewGameMenuBinding, host: Host) {
        binding.tabDisplay.run {
            slider(R.string.overlay_perf_size, AllSettings.perfHudSize, 60, 200, "%") { host.refreshPerfHud() }
            slider(R.string.overlay_perf_text, AllSettings.perfHudTextOpacity, 20, 100, "%") { host.refreshPerfHud() }

            header(R.string.overlay_floating_title)
            val button = { host.refreshFloatingButton() }
            switch(R.string.overlay_floating_title, AllSettings.gameMenuFloating, button)
            choice(R.string.overlay_tap, AllSettings.gameMenuTap,
                R.array.game_menu_tap_names, R.array.game_menu_tap_values, button)
            choice(R.string.setting_game_menu_style_title, AllSettings.gameMenuStyle,
                R.array.game_menu_style_names, R.array.game_menu_style_values, button)
            choice(R.string.setting_game_menu_location_title, AllSettings.gameMenuLocation,
                R.array.game_menu_location_names, R.array.game_menu_location_values, button)
            slider(R.string.setting_game_menu_alpha_title, AllSettings.gameMenuAlpha, 20, 100, "%", button)
            slider(R.string.overlay_info_size, AllSettings.gameInfoSize, 60, 200, "%", button)
            slider(R.string.overlay_info_opacity, AllSettings.gameInfoTextOpacity, 20, 100, "%", button)
            slider(R.string.setting_game_menu_info_refresh_rate_title, AllSettings.gameMenuInfoRefreshRate, 500, 5000, "ms") {
                host.refreshFloatingButton()
                host.refreshPerfHud()
            }
        }

        binding.tabControls.run {
            header(R.string.setting_category_control)
            slider(R.string.setting_button_scale_title, AllSettings.buttonScale, 80, 250, "%") { host.reloadControls() }
            switch(R.string.setting_button_allcaps_title, AllSettings.buttonAllCaps) { host.reloadControls() }
            header(R.string.setting_category_controller_settings)
            //Read when a controller is connected
            slider(R.string.setting_deadzone_scale_title, AllSettings.deadZoneScale, 50, 200, "%") {}
        }

        binding.tabMouse.run {
            slider(R.string.mouse_settings_scale_name, AllSettings.mouseScale, 25, 300, "%") { host.refreshMouse() }
            //Only matters when the next game starts
            switch(R.string.setting_mouse_start_title, AllSettings.virtualMouseStart) {}
        }

        binding.tabGyro.run {
            slider(R.string.setting_gyro_sample_rate_title, AllSettings.gyroSampleRate, 5, 50, "ms") { host.restartGyro() }
            switch(R.string.setting_gyro_smoothing_title, AllSettings.gyroSmoothing) { host.restartGyro() }
        }
    }

    private fun ViewGroup.dimen(id: Int) = resources.getDimensionPixelSize(id)

    private fun ViewGroup.label(context: Context) = TextView(context).apply {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, this@label.dimen(R.dimen._13ssp).toFloat())
        setTextColor(ContextCompat.getColor(context, R.color.black_or_white))
    }

    private fun ViewGroup.header(text: Int) {
        addView(TextView(context).apply {
            setText(text)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.background_menu_element))
        }, rowParams(R.dimen._12sdp))
    }

    private fun ViewGroup.rowParams(top: Int = R.dimen._8sdp) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dimen(top) }

    private fun ViewGroup.card(orientation: Int): LinearLayout {
        val card = LinearLayout(context)
        card.orientation = orientation
        card.gravity = android.view.Gravity.CENTER_VERTICAL
        val pad = dimen(R.dimen._14sdp)
        card.setPadding(pad, pad, pad, pad)
        addView(card, rowParams())
        return card
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun ViewGroup.switch(title: Int, unit: BooleanSettingUnit, changed: () -> Unit) {
        val card = card(LinearLayout.HORIZONTAL)
        card.addView(label(context).apply { setText(title) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val toggle = Switch(context)
        toggle.isChecked = unit.getValue()
        card.addView(toggle)
        card.setOnClickListener { MenuUtils.toggleSwitchState(toggle) }
        toggle.setOnCheckedChangeListener { _, checked ->
            unit.put(checked).save()
            changed()
        }
    }

    private fun ViewGroup.slider(title: Int, unit: IntSettingUnit, min: Int, max: Int, suffix: String, changed: () -> Unit) {
        val card = card(LinearLayout.VERTICAL)
        val name = context.getString(title)
        val text = label(context)
        val bar = SeekBar(context)
        bar.min = min
        bar.max = max
        bar.progress = unit.getValue()
        text.text = "$name: ${bar.progress}$suffix"
        card.addView(text)
        card.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                text.text = "$name: $progress$suffix"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {
                unit.put(seekBar.progress).save()
                changed()
            }
        })
    }

    private fun ViewGroup.choice(title: Int, unit: StringSettingUnit, names: Int, values: Int, changed: () -> Unit) {
        val card = card(LinearLayout.VERTICAL)
        val options = resources.getStringArray(names)
        val keys = resources.getStringArray(values)
        val name = context.getString(title)
        val text = label(context)
        fun show() {
            text.text = "$name: ${options.getOrElse(keys.indexOf(unit.getValue())) { options[0] }}"
        }
        show()
        card.addView(text)
        card.setOnClickListener { _: View ->
            SelectOptionDialog(context, title, Array<CharSequence>(options.size) { options[it] }, { which ->
                unit.put(keys[which]).save()
                show()
                changed()
            }).show()
        }
    }
}
