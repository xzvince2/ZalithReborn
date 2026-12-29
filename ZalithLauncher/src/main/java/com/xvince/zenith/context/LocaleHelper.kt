package com.xvince.zenith.context

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import com.xvince.zenith.setting.AllSettings
import com.xvince.zenith.setting.Settings
import com.xvince.zenith.utils.path.PathManager
import net.kdt.pojavlaunch.prefs.LauncherPreferences

class LocaleHelper(context: Context) : ContextWrapper(context) {
    companion object {
        fun setLocale(context: Context): ContextWrapper {
            //初始化路径
            PathManager.initContextConstants(context)
            //刷新启动器设置
            Settings.refreshSettings()

            LauncherPreferences.loadPreferences()
            //The order matches the values-mnc99x folders
            val accent = listOf("dynamic", "velvet", "amethyst", "ocean", "forest", "sunset").indexOf(AllSettings.launcherAccent.getValue())
            val scale = AllSettings.uiScale.getValue().coerceIn(70, 130)
            if (accent < 0 && scale == 100) return LocaleHelper(context)
            //Only the overridden fields are set, everything else follows the system
            val override = Configuration().apply {
                fontScale = 0f
                if (accent >= 0) mnc = 990 + accent
                //Changes density only: the dp screen size stays, so layouts keep their dimensions and just scale
                if (scale != 100) densityDpi = context.resources.configuration.densityDpi * scale / 100
            }
            return LocaleHelper(context.createConfigurationContext(override))
        }
    }
}