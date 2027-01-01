package com.xvince.zenith.feature.controls

import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import java.io.File

/** The ZalithLauncher 2 layout editor as the whole content of an activity */
object Zl2EditorScreen {
    @JvmStatic
    fun open(activity: AppCompatActivity, file: File) {
        val state = runCatching { Zl2EditorState(file) { activity.finish() } }.getOrElse {
            Toast.makeText(activity, "Could not open this layout: ${it.message}", Toast.LENGTH_LONG).show()
            activity.finish()
            return
        }
        activity.setContentView(ComposeView(activity).apply { setContent { Zl2Editor(state) } })
        activity.onBackPressedDispatcher.addCallback(activity, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = state.requestExit()
        })
    }
}
