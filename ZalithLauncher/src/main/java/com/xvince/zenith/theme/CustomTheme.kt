package com.xvince.zenith.theme

import android.annotation.SuppressLint
import android.app.Activity
import android.content.res.Configuration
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
            val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val colors = palette(
                AllSettings.themePrimary.getValue(), AllSettings.themeSecondary.getValue(),
                AllSettings.themeTertiary.getValue(), AllSettings.themeStyle.getValue(), night
            )
            if (ColorResourcesOverride.getInstance()?.applyIfPossible(activity, colors) == true) {
                //The override also lays Material's own palette over the theme, so put ours back on top
                val theme = activity.packageManager.getActivityInfo(activity.componentName, 0).themeResource
                activity.theme.applyStyle(theme, true)
            }
        }.onFailure { Logging.e("CustomTheme", "Could not apply the custom colors", it) }
    }

    fun palette(primary: Int, secondary: Int, tertiary: Int, style: String, night: Boolean): Map<Int, Int> {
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

        return mapOf(
            R.color.background_app to surface(tone(88, 8)),
            R.color.background_status_bar to surface(tone(94, 14)),
            R.color.dialog_background to surface(tone(96, 14)),
            R.color.menu_overlay to surface(tone(98, 14), 0xBE),
            R.color.menu_bar to surface(tone(95, 35)),
            R.color.background_item to surface(tone(99, 19), pick(0xCC, 0xBF)),
            R.color.background_menu_top to if (night) surface(14.0) else onDarkText,
            R.color.background_menu_element to onDarkText,
            R.color.menu_progress to accent(t, tone(52, 70)),
            R.color.settings_category to accent(p, tone(45, 80)),
            R.color.button_background to accent(s, tone(87, 27)),
            R.color.button_background_selected to accent(s, tone(79, 39)),
            R.color.background_item_selected to accent(s, tone(90, 30)),
            R.color.edit_box_fill to accent(s, tone(92, 31)),
            R.color.edit_box_fill_selected to accent(s, tone(87, 40)),
            R.color.icon_container to accent(t, tone(88, 30))
        )
    }
}
