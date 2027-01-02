package com.xvince.zenith.setting

import com.xvince.zenith.setting.unit.FloatSettingUnit
import com.xvince.zenith.InfoDistributor
import com.xvince.zenith.context.ContextExecutor
import com.xvince.zenith.setting.unit.BooleanSettingUnit
import com.xvince.zenith.setting.unit.IntSettingUnit
import com.xvince.zenith.setting.unit.LongSettingUnit
import com.xvince.zenith.setting.unit.StringSettingUnit
import com.xvince.zenith.utils.path.PathManager
import net.kdt.pojavlaunch.Tools
import net.kdt.pojavlaunch.prefs.LauncherPreferences

class AllSettings {
    companion object {
        // Video
        @JvmStatic
        val recordFps = IntSettingUnit("recordFps", 30)
        @JvmStatic
        val recordQuality = IntSettingUnit("recordQuality", 1)
        @JvmStatic
        val recordMic = BooleanSettingUnit("recordMic", false)
        @JvmStatic
        val controlOpacity = IntSettingUnit("controlOpacity", 100)

        /** "800x600", or empty to follow the resolution ratio */
        @JvmStatic
        val customResolution = StringSettingUnit("customResolution", "")

        /** Black bars around a custom resolution instead of stretching it */
        @JvmStatic
        val keepAspectRatio = BooleanSettingUnit("keepAspectRatio", false)

        @JvmStatic
        val performancePreset = StringSettingUnit("performancePreset", "default")

        @JvmStatic
        val renderer = StringSettingUnit("renderer", "opengles2")

        @JvmStatic
        val driver = StringSettingUnit("driver", "Turnip")

        @JvmStatic
        val ignoreNotch = BooleanSettingUnit("ignoreNotch", true)

        @JvmStatic
        val ignoreNotchLauncher = BooleanSettingUnit("ignoreNotchLauncher", true)

        @JvmStatic
        val resolutionRatio = IntSettingUnit("resolutionRatio", 100)

        @JvmStatic
        val sustainedPerformance = BooleanSettingUnit("sustainedPerformance", false)
        @JvmStatic
        val sfpewLayer = BooleanSettingUnit("sfpewLayer", false)

        @JvmStatic
        val alternateSurface = BooleanSettingUnit("alternate_surface", false)

        @JvmStatic
        val graphicsBackend = StringSettingUnit("graphics_backend", "default")

        @JvmStatic
        val forceVsync = BooleanSettingUnit("force_vsync", false)

        @JvmStatic
        val vsyncInZink = BooleanSettingUnit("vsync_in_zink", false)

        @JvmStatic
        val zinkPreferSystemDriver = BooleanSettingUnit("zinkPreferSystemDriver", false)

        // Control
        @JvmStatic
        val disableGestures = BooleanSettingUnit("disableGestures", false)

        @JvmStatic
        val disableDoubleTap = BooleanSettingUnit("disableDoubleTap", false)
        @JvmStatic
        val controlHaptics = BooleanSettingUnit("controlHaptics", false)
        val controlHapticStrength = IntSettingUnit("controlHapticStrength", 50)

        @JvmStatic
        val timeLongPressTrigger = IntSettingUnit("timeLongPressTrigger", 300)

        @JvmStatic
        val buttonScale = IntSettingUnit("buttonscale", 100)

        @JvmStatic
        val buttonAllCaps = BooleanSettingUnit("buttonAllCaps", false)

        @JvmStatic
        val mouseScale = IntSettingUnit("mousescale", 100)

        @JvmStatic
        val mouseSpeed = IntSettingUnit("mousespeed", 100)

        @JvmStatic
        val cameraSensitivity = IntSettingUnit("cameraSensitivity", 100)

        @JvmStatic
        val virtualMouseStart = BooleanSettingUnit("mouse_start", true)

        @JvmStatic
        val customMouse = StringSettingUnit("custom_mouse", "")

        @JvmStatic
        val enableGyro = BooleanSettingUnit("enableGyro", false)

        @JvmStatic
        val gyroSensitivity = IntSettingUnit("gyroSensitivity", 100)

        @JvmStatic
        val gyroSampleRate = IntSettingUnit("gyroSampleRate", 16)

        @JvmStatic
        val gyroSmoothing = BooleanSettingUnit("gyroSmoothing", true)

        @JvmStatic
        val gyroInvertX = BooleanSettingUnit("gyroInvertX", false)

        @JvmStatic
        val gyroInvertY = BooleanSettingUnit("gyroInvertY", false)

        @JvmStatic
        val deadZoneScale = IntSettingUnit("gamepad_deadzone_scale", 100)

        // Game
        @JvmStatic
        val versionIsolation = BooleanSettingUnit("versionIsolation", true)

        @JvmStatic
        val versionCustomInfo = StringSettingUnit("versionCustomInfo", "${InfoDistributor.LAUNCHER_NAME}[zl_version]")

        @JvmStatic
        val autoSetGameLanguage = BooleanSettingUnit("autoSetGameLanguage", true)

        @JvmStatic
        val gameLanguageOverridden = BooleanSettingUnit("gameLanguageOverridden", false)

        @JvmStatic
        val setGameLanguage = StringSettingUnit("setGameLanguage", "system")

        @JvmStatic
        val selectRuntimeMode = StringSettingUnit("selectRuntimeMode", "auto")

        @JvmStatic
        val javaArgs = StringSettingUnit("javaArgs", "")

        @JvmStatic
        val environmentVariables = StringSettingUnit("environmentVariables", "")

        @JvmStatic
        val garbageCollector = StringSettingUnit("garbageCollector", "default")

        @JvmStatic
        val ramAllocation = lazy {
            //涉及到Context初始化，需要进行懒加载
            IntSettingUnit("allocation", LauncherPreferences.findBestRAMAllocation(ContextExecutor.getApplication()))
        }

        @JvmStatic
        val ramAllocationLock = BooleanSettingUnit("allocation_lock", true)

        @JvmStatic
        val javaSandbox = BooleanSettingUnit("java_sandbox", true)

        @JvmStatic
        val gameMenuShowMemory = BooleanSettingUnit("gameMenuShowMemory", false)

        @JvmStatic
        val gameMenuShowFPS = BooleanSettingUnit("gameMenuShowFPS", false)

        @JvmStatic
        val gameMenuMemoryText = StringSettingUnit("gameMenuMemoryText", "M:")

        @JvmStatic
        val gameMenuLocation = StringSettingUnit("gameMenuLocation", "center")

        @JvmStatic
        val gameMenuInfoRefreshRate = IntSettingUnit("gameMenuInfoRefreshRate", 1000)

        @JvmStatic
        val gameMenuAlpha = IntSettingUnit("gameMenuAlpha", 100)

        @JvmStatic
        val gameMenuStyle = StringSettingUnit("gameMenuStyle", "logo")

        @JvmStatic
        val gameMenuFloating = BooleanSettingUnit("gameMenuFloating", true)

        /** What tapping the floating button does: "panel" or "menu" */
        @JvmStatic
        val gameMenuTap = StringSettingUnit("gameMenuTap", "panel")

        @JvmStatic
        val gameInfoSize = IntSettingUnit("gameInfoSize", 100)

        @JvmStatic
        val gameInfoTextOpacity = IntSettingUnit("gameInfoTextOpacity", 100)

        @JvmStatic
        val perfHudSize = IntSettingUnit("perfHudSize", 100)

        @JvmStatic
        val perfHudTextOpacity = IntSettingUnit("perfHudTextOpacity", 100)

        @JvmStatic
        val animationStyle = StringSettingUnit("animationStyle", "bounce")

        /** Floating button shortcuts: key indices joined by ",", shortcuts by ";" */
        @JvmStatic
        val gameMenuShortcuts = StringSettingUnit("gameMenuShortcuts", "")

        /** Where the FPS and memory label was dragged to */
        @JvmStatic
        val gameInfoX = IntSettingUnit("gameInfoX", 0)

        @JvmStatic
        val gameInfoY = IntSettingUnit("gameInfoY", 0)

        @JvmStatic
        val perfHud = BooleanSettingUnit("perfHud", false)

        //Names of the PerfHud items the user turned off, comma separated
        @JvmStatic
        val perfHudHidden = StringSettingUnit("perfHudHidden", "")

        @JvmStatic
        val perfHudOpacity = IntSettingUnit("perfHudOpacity", 60)

        //Position as a fraction of the free space, so it survives a change of width
        @JvmStatic
        val perfHudX = FloatSettingUnit("perfHudX", 0.5f)

        @JvmStatic
        val perfHudY = FloatSettingUnit("perfHudY", 0f)

        // Launcher
        @JvmStatic
        val checkLibraries = BooleanSettingUnit("checkLibraries", true)

        @JvmStatic
        val verifyManifest = BooleanSettingUnit("verifyManifest", true)

        @JvmStatic
        val resourceImageCache = BooleanSettingUnit("resourceImageCache", false)

        @JvmStatic
        val addFullResourceName = BooleanSettingUnit("addFullResourceName", true)

        @JvmStatic
        val downloadSource = StringSettingUnit("downloadSource", "default")

        @JvmStatic
        val maxDownloadThreads = IntSettingUnit("maxDownloadThreads", 64)

        @JvmStatic
        val launcherTheme = StringSettingUnit("launcherTheme", "system")

        val launcherAccent = StringSettingUnit("launcherAccent", "default")

        @JvmStatic
        val uiScale = IntSettingUnit("uiScale", 100)

        @JvmStatic
        val themePrimary = IntSettingUnit("themePrimary", 0xFF14B8A6.toInt())

        @JvmStatic
        val themeSecondary = IntSettingUnit("themeSecondary", 0xFF4F7C8A.toInt())

        @JvmStatic
        val themeTertiary = IntSettingUnit("themeTertiary", 0xFFE0A93B.toInt())

        @JvmStatic
        val themeStyle = StringSettingUnit("themeStyle", "tonal")

        @JvmStatic
        val animation = BooleanSettingUnit("animation", true)

        @JvmStatic
        val animationSpeed = IntSettingUnit("animationSpeed", 600)

        @JvmStatic
        val pageOpacity = IntSettingUnit("pageOpacity", 100)

        @JvmStatic
        val builtinKeyboard = BooleanSettingUnit("builtinKeyboard", false)

        @JvmStatic
        val builtinKeyboardOpacity = IntSettingUnit("builtinKeyboardOpacity", 90)

        @JvmStatic
        val builtinKeyboardX = IntSettingUnit("builtinKeyboardX", 0)

        @JvmStatic
        val builtinKeyboardY = IntSettingUnit("builtinKeyboardY", 0)

        @JvmStatic
        val builtinKeyboardPopup = BooleanSettingUnit("builtinKeyboardPopup", true)

        @JvmStatic
        val builtinKeyboardLongPress = BooleanSettingUnit("builtinKeyboardLongPress", true)

        @JvmStatic
        val builtinKeyboardAnimation = BooleanSettingUnit("builtinKeyboardAnimation", true)

        @JvmStatic
        val builtinKeyboardVibrate = BooleanSettingUnit("builtinKeyboardVibrate", false)

        @JvmStatic
        val builtinKeyboardDelay = IntSettingUnit("builtinKeyboardDelay", 350)

        @JvmStatic
        val builtinKeyboardHeight = IntSettingUnit("builtinKeyboardHeight", 100)

        @JvmStatic
        val builtinKeyboardWidth = IntSettingUnit("builtinKeyboardWidth", 68)

        @JvmStatic
        val enableLogOutput = BooleanSettingUnit("enableLogOutput", false)

        @JvmStatic
        val quitLauncher = BooleanSettingUnit("quitLauncher", true)

        @JvmStatic
        val discordActivity = BooleanSettingUnit("discordActivity", true)
        @JvmStatic
        val acceptPreReleaseUpdates = BooleanSettingUnit("acceptPreReleaseUpdates", false)

        // Experimental
        @JvmStatic
        val dumpShaders = BooleanSettingUnit("dump_shaders", false)

        @JvmStatic
        val coreAffinity = StringSettingUnit("coreAffinity", "off")

        @JvmStatic
        val mesaGlThread = BooleanSettingUnit("mesaGlThread", false)

        @JvmStatic
        val frameGeneration = BooleanSettingUnit("frameGeneration", false)

        @JvmStatic
        val frameGenEngine = StringSettingUnit("frameGenEngine", "lsfg")

        @JvmStatic
        val frameGenMultiplier = IntSettingUnit("frameGenMultiplier", 2)

        @JvmStatic
        val frameGenFlow = IntSettingUnit("frameGenFlow", 50)

        @JvmStatic
        val frameGenFpsCap = IntSettingUnit("frameGenFpsCap", 60)

        @JvmStatic
        val frameGenResolution = IntSettingUnit("frameGenResolution", 0)

        @JvmStatic
        val jvmProfile = StringSettingUnit("jvmProfile", "default")

        @JvmStatic
        val javaThreads = StringSettingUnit("javaThreads", "auto")

        @JvmStatic
        val tcVibrateDuration = IntSettingUnit("tcVibrateDuration", 100)

        // Other
        @JvmStatic
        val currentAccount = StringSettingUnit("currentAccount", "")

        @JvmStatic
        val launcherProfile = StringSettingUnit("launcherProfile", "default")

        @JvmStatic
        val defaultCtrl = StringSettingUnit("defaultCtrl", PathManager.FILE_CTRLDEF_FILE)

        @JvmStatic
        val defaultRuntime = StringSettingUnit("defaultRuntime", "")

        @JvmStatic
        val notificationPermissionRequest = BooleanSettingUnit("notification_permission_request", false)

        @JvmStatic
        val skipNotificationPermissionCheck = BooleanSettingUnit("skipNotificationPermissionCheck", false)

        @JvmStatic
        val localAccountReminders = BooleanSettingUnit("localAccountReminders", true)

        @JvmStatic
        val updateCheck = LongSettingUnit("updateCheck", 0L)

        @JvmStatic
        val ignoreUpdate = StringSettingUnit("ignoreUpdate", "")

        @JvmStatic
        val noticeCheck = LongSettingUnit("noticeCheck", 0L)

        @JvmStatic
        val noticeNumbering = IntSettingUnit("noticeNumbering", 0)

        @JvmStatic
        val noticeDefault = BooleanSettingUnit("noticeDefault", false)

        @JvmStatic
        val buttonSnapping = BooleanSettingUnit("buttonSnapping", true)

        @JvmStatic
        val buttonSnappingDistance = IntSettingUnit("buttonSnappingDistance", 8)

        @JvmStatic
        val hotbarType = StringSettingUnit("hotbarType", "auto")

        @JvmStatic
        val hotbarWidth = lazy {
            IntSettingUnit("hotbarWidth", Tools.currentDisplayMetrics.widthPixels / 3)
        }

        @JvmStatic
        val hotbarHeight = lazy {
            IntSettingUnit("hotbarHeight", Tools.currentDisplayMetrics.heightPixels / 4)
        }
    }
}