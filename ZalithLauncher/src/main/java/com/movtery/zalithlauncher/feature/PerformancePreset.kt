package com.movtery.zalithlauncher.feature

import com.movtery.zalithlauncher.setting.AllSettings

/** Ready-made Minecraft video options, written to options.txt each time a game starts */
object PerformancePreset {
    private val KEYS = listOf(
        "renderDistance", "simulationDistance", "graphicsMode", "fancyGraphics", "renderClouds", "particles",
        "entityShadows", "ao", "mipmapLevels", "entityDistanceScaling", "biomeBlendRadius"
    )

    private val PRESETS = mapOf(
        "very_low" to listOf("4", "5", "0", "false", "false", "2", "false", "false", "0", "0.5", "0"),
        "low" to listOf("6", "5", "0", "false", "false", "1", "false", "false", "1", "0.75", "0"),
        "mid" to listOf("8", "6", "0", "false", "\"fast\"", "1", "true", "true", "2", "1.0", "1"),
        "high" to listOf("12", "8", "1", "true", "true", "0", "true", "true", "4", "1.0", "2"),
        "very_high" to listOf("16", "12", "1", "true", "true", "0", "true", "true", "4", "1.25", "3")
    )

    @JvmStatic
    fun apply() {
        val values = PRESETS[AllSettings.performancePreset.getValue()] ?: return
        KEYS.zip(values).forEach { (key, value) -> MCOptions.set(key, value) }
        MCOptions.save()
    }
}
