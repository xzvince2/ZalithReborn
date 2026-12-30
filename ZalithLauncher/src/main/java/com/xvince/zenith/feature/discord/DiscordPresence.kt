package com.xvince.zenith.feature.discord

import android.app.Activity
import android.os.Handler
import android.os.Looper
import com.xvince.zenith.feature.log.Logging
import com.xvince.zenith.setting.AllSettings

/** "Playing Zenith Launcher" on the player's Discord profile while the game runs */
object DiscordPresence {
    private var started = false

    @JvmStatic
    fun start(activity: Activity, instanceName: String) {
        if (started || !AllSettings.discordActivity.getValue()) return
        runCatching {
            //Both are missing from builds made without the Discord SDK
            System.loadLibrary("discord_presence")
            Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                .getMethod("setEngineActivity", Activity::class.java)
                .invoke(null, activity)
            started = true

            val since = System.currentTimeMillis()
            val handler = Handler(Looper.getMainLooper())
            var ticks = 0
            handler.post(object : Runnable {
                override fun run() {
                    //Sent again every minute, in case Discord was opened after the game
                    if (ticks++ % 120 == 0) nativeUpdate("Minecraft: Java Edition", instanceName, since)
                    nativeTick()
                    handler.postDelayed(this, 500)
                }
            })
        }.onFailure { Logging.i("DiscordPresence", "Unavailable: $it") }
    }

    @JvmStatic
    private external fun nativeUpdate(details: String, state: String, start: Long)

    @JvmStatic
    private external fun nativeTick()
}
