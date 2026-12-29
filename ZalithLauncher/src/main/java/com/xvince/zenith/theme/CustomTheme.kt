package com.xvince.zenith.theme

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import com.google.android.material.color.ColorResourcesOverride
import com.google.android.material.color.utilities.Hct
import com.xvince.zenith.R
import com.xvince.zenith.feature.log.Logging
import com.xvince.zenith.setting.AllSettings

/** Replaces the launcher's colors at runtime with ones made from three chosen colors (Android 11+) */
@SuppressLint("RestrictedApi")
object CustomTheme {
    const val ACCENT = "custom"
    val STYLES = listOf("tonal", "vibrant", "neutral", "exact")

    @JvmStatic
    val isSupported get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** Call in onCreate, before any view is inflated */
    @JvmStatic
    fun apply(activity: Activity) {
        if (!isSupported || AllSettings.launcherAccent.getValue() != ACCENT) return
        runCatching {
            val colors = colors(
                AllSettings.themePrimary.getValue(), AllSettings.themeSecondary.getValue(),
                AllSettings.themeTertiary.getValue(), AllSettings.themeStyle.getValue()
            )
            val applied = ColorResourcesOverride.getInstance()?.applyIfPossible(activity, colors) == true
            Logging.i("CustomTheme", "Custom colors applied: $applied")
            if (applied) {
                //The override also lays Material's own palette over the theme, so put ours back on top
                val theme = activity.packageManager.getActivityInfo(activity.componentName, 0).themeResource
                activity.theme.applyStyle(theme, true)
            }
        }.onFailure { Logging.e("CustomTheme", "Could not apply the custom colors", it) }
    }

    //Same order as the list palette() returns
    private val lightIds = listOf(
        R.color.light_background_app,
        R.color.light_background_status_bar,
        R.color.light_dialog_background,
        R.color.light_menu_overlay,
        R.color.light_menu_bar,
        R.color.light_background_item,
        R.color.light_background_menu_top,
        R.color.light_background_menu_element,
        R.color.light_menu_progress,
        R.color.light_settings_category,
        R.color.light_button_background,
        R.color.light_button_background_selected,
        R.color.light_background_item_selected,
        R.color.light_edit_box_fill,
        R.color.light_edit_box_fill_selected,
        R.color.light_icon_container
    )
    private val darkIds = listOf(
        R.color.dark_background_app,
        R.color.dark_background_status_bar,
        R.color.dark_dialog_background,
        R.color.dark_menu_overlay,
        R.color.dark_menu_bar,
        R.color.dark_background_item,
        R.color.dark_background_menu_top,
        R.color.dark_background_menu_element,
        R.color.dark_menu_progress,
        R.color.dark_settings_category,
        R.color.dark_button_background,
        R.color.dark_button_background_selected,
        R.color.dark_background_item_selected,
        R.color.dark_edit_box_fill,
        R.color.dark_edit_box_fill_selected,
        R.color.dark_icon_container
    )

    fun colors(primary: Int, secondary: Int, tertiary: Int, style: String): Map<Int, Int> =
        lightIds.zip(palette(primary, secondary, tertiary, style, false)).toMap() +
            darkIds.zip(palette(primary, secondary, tertiary, style, true))

    private fun palette(primary: Int, secondary: Int, tertiary: Int, style: String, night: Boolean): List<Int> {
        val p = Hct.fromInt(primary)
        val s = Hct.fromInt(secondary)
        val t = Hct.fromInt(tertiary)

        /** A color of the seed's hue at the given lightness */
        fun accent(seed: Hct, lightness: Double): Int = when (style) {
            "vibrant" -> Hct.from(seed.hue, maxOf(seed.chroma, 72.0), lightness).toInt()
            "neutral" -> Hct.from(seed.hue, minOf(seed.chroma, 16.0), lightness).toInt()
            "exact" -> Hct.from(seed.hue, seed.chroma, lightness).toInt()
            else -> Hct.from(seed.hue, minOf(maxOf(seed.chroma, 24.0), 48.0), lightness).toInt()
        }

        val tint = when (style) { "vibrant" -> 14.0; "neutral" -> 2.0; else -> 7.0 }
        fun surface(lightness: Double, alpha: Int = 0xFF): Int =
            (Hct.from(p.hue, minOf(p.chroma, tint), lightness).toInt() and 0x00FFFFFF) or (alpha shl 24)

        fun pick(light: Int, dark: Int) = if (night) dark else light
        fun tone(light: Int, dark: Int) = pick(light, dark).toDouble()
        //"exact" shows the chosen color itself on the main accents
        fun main(seed: Int, hct: Hct, light: Double, dark: Double) =
            if (style == "exact") seed else accent(hct, if (night) dark else light)

        val menuElement = main(primary, p, 48.0, 42.0)
        //White text sits on these, so very light picks are darkened
        val onDarkText = if (Hct.fromInt(menuElement).tone > 60.0) accent(p, 50.0) else menuElement

        return listOf(
            surface(tone(88, 8)),
            surface(tone(94, 14)),
            surface(tone(96, 14)),
            surface(tone(98, 14), 0xBE),
            surface(tone(95, 35)),
            surface(tone(99, 19), pick(0xCC, 0xBF)),
            if (night) surface(14.0) else onDarkText,
            onDarkText,
            accent(t, tone(52, 70)),
            accent(p, tone(45, 80)),
            accent(s, tone(87, 27)),
            accent(s, tone(79, 39)),
            accent(s, tone(90, 30)),
            accent(s, tone(92, 31)),
            accent(s, tone(87, 40)),
            accent(t, tone(88, 30))
        )
    }
}
