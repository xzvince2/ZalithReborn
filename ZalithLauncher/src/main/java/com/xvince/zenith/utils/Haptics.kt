package com.xvince.zenith.utils

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import com.xvince.zenith.setting.AllSettings

/** A short tick when an on-screen game button is pressed, if the player turned it on */
object Haptics {
    @JvmStatic
    fun press(context: Context) {
        if (AllSettings.controlHaptics.getValue()) tick(context)
    }

    /** The tick itself, for things with their own on/off setting */
    fun tick(context: Context) {
        val vibrator = context.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() } ?: return
        val strength = AllSettings.controlHapticStrength.getValue().coerceIn(1, 100)
        //Motors without amplitude control only get stronger with a longer pulse
        val effect = if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createOneShot(18, (strength * 255 / 100).coerceIn(1, 255))
        } else {
            VibrationEffect.createOneShot(5L + strength / 4, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        runCatching { vibrator.vibrate(effect) }
    }
}
