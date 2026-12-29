package com.xvince.zenith.theme

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.xvince.zenith.R
import com.xvince.zenith.setting.AllSettings

/** Picks the three colors and the style; [onApplied] runs after they are saved */
class CustomThemeDialog(private val activity: Activity, private val onApplied: () -> Unit) {
    private val units = listOf(AllSettings.themePrimary, AllSettings.themeSecondary, AllSettings.themeTertiary)
    private val colors = IntArray(3) { units[it].getValue() or Color.BLACK }
    private var selected = 0
    private var updating = false

    private val density = activity.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).toInt()

    private val wheel = ColorWheelView(activity)
    private val brightness = SeekBar(activity).apply { max = 100 }
    private val hex = EditText(activity).apply {
        setBackgroundResource(R.drawable.background_field)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        filters = arrayOf(InputFilter.LengthFilter(7))
        gravity = Gravity.CENTER
    }
    private val tabs = RadioGroup(activity).apply { orientation = RadioGroup.HORIZONTAL }
    private val styles = RadioGroup(activity).apply { orientation = RadioGroup.HORIZONTAL }

    fun show() {
        listOf(R.string.theme_primary, R.string.theme_secondary, R.string.theme_tertiary).forEachIndexed { index, name ->
            tabs.addView(RadioButton(activity).apply { id = index + 1; setText(name) }, weighted())
        }
        CustomTheme.STYLES.forEachIndexed { index, style ->
            val name = listOf(R.string.theme_tonal, R.string.theme_vibrant, R.string.theme_neutral, R.string.theme_exact)[index]
            styles.addView(RadioButton(activity).apply { id = 100 + index; setText(name) }, weighted())
        }
        tabs.check(1)
        styles.check(100 + CustomTheme.STYLES.indexOf(AllSettings.themeStyle.getValue()).coerceAtLeast(0))
        tabs.setOnCheckedChangeListener { _, id -> selected = id - 1; refresh() }

        wheel.onPick = { hue, saturation ->
            //A black pick stays black on the wheel, so start from full brightness
            val value = (brightness.progress / 100f).takeIf { it > 0.05f } ?: 1f
            colors[selected] = Color.HSVToColor(floatArrayOf(hue, saturation, value))
            refresh()
        }
        brightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val hsv = hsv()
                hsv[2] = progress / 100f
                colors[selected] = Color.HSVToColor(hsv)
                refresh()
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
        hex.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(text: Editable) {
                if (updating) return
                val digits = text.toString().removePrefix("#")
                if (digits.length != 6) return
                colors[selected] = (digits.toIntOrNull(16) ?: return) or Color.BLACK
                refresh(updateHex = false)
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        //Side by side, so it fits a landscape screen without scrolling
        val picker = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(wheel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(160)))
            addView(brightness)
        }
        val options = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(tabs)
            addView(hex, LinearLayout.LayoutParams(dp(160), LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8) })
            addView(styles, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        val content = LinearLayout(activity).apply {
            setPadding(dp(16), dp(4), dp(16), 0)
            addView(picker, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f))
            addView(options, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3f).apply { marginStart = dp(12) })
        }
        refresh()

        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.theme_custom_title)
            //Only scrolls on very small screens, without showing a bar
            .setView(ScrollView(activity).apply { isVerticalScrollBarEnabled = false; addView(content) })
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.generic_confirm) { _, _ ->
                units.forEachIndexed { index, unit -> unit.put(colors[index]).save() }
                AllSettings.themeStyle.put(CustomTheme.STYLES[(styles.checkedRadioButtonId - 100).coerceAtLeast(0)]).save()
                AllSettings.launcherAccent.put(CustomTheme.ACCENT).save()
                onApplied()
            }
            .show()
    }

    private fun weighted() = RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f)

    private fun hsv() = FloatArray(3).also { Color.colorToHSV(colors[selected], it) }

    private fun refresh(updateHex: Boolean = true) {
        val hsv = hsv()
        wheel.set(hsv[0], hsv[1])
        brightness.progress = (hsv[2] * 100).toInt()
        if (updateHex) {
            updating = true
            hex.setText(String.format("#%06X", colors[selected] and 0xFFFFFF))
            updating = false
        }
        //Each tab shows its color as a swatch
        for (index in 0 until 3) {
            (tabs.getChildAt(index) as RadioButton).setCompoundDrawablesRelativeWithIntrinsicBounds(
                null, null, null, GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setSize(dp(20), dp(20))
                    setColor(this@CustomThemeDialog.colors[index])
                    setStroke(dp(1), Color.GRAY)
                })
        }
    }
}
