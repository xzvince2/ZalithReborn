package com.xvince.zenith.ui.subassembly.view

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.xvince.zenith.R
import com.xvince.zenith.setting.AllSettings
import com.xvince.zenith.ui.dialog.KeyboardDialog
import net.kdt.pojavlaunch.EfficientAndroidLWJGLKeycode
import net.kdt.pojavlaunch.Tools

/** The small menu under the floating button: game menu, send key and the user's own shortcuts */
class ShortcutPanel(
    private val activity: Activity,
    private val openMenu: () -> Unit,
    private val sendKeys: (List<Int>) -> Unit
) {
    private var popup: PopupWindow? = null

    //Building the hundred-key keyboard takes a moment: keep one, and build it while the app is idle
    private val keyboard by lazy { KeyboardDialog(activity).setShowSpecialButtons(false) }

    init {
        Looper.myQueue().addIdleHandler {
            if (!activity.isFinishing) keyboard.create()
            false
        }
    }

    private fun dp(value: Float) = Tools.dpToPx(value).toInt()

    fun toggle(anchor: View) {
        if (popup?.isShowing == true) return dismiss()
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
        }
        list.addView(row(activity.getString(R.string.shortcut_game_menu)) { openMenu() })
        list.addView(row(activity.getString(R.string.shortcut_send_key)) { pickKeys(sendKeys) })
        shortcuts().forEach { keys ->
            list.addView(row(label(keys)) { sendKeys(keys) }.apply {
                setOnLongClickListener { confirmRemove(keys); true }
            })
        }
        list.addView(row(activity.getString(R.string.shortcut_add)) {
            pickKeys { keys -> save(shortcuts() + listOf(keys)) }
        })

        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(activity, R.color.dialog_background))
                cornerRadius = Tools.dpToPx(16f)
            }
            addView(list)
        }
        //Not focusable, so the game stays fullscreen
        popup = PopupWindow(scroll, dp(160f), ViewGroup.LayoutParams.WRAP_CONTENT, false).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(0))
            showAsDropDown(anchor, 0, dp(4f))
        }
    }

    fun dismiss() {
        popup?.dismiss()
        popup = null
    }

    private fun row(text: String, action: () -> Unit) = TextView(activity).apply {
        this.text = text
        textSize = 13f
        gravity = Gravity.CENTER_VERTICAL
        setTextColor(ContextCompat.getColor(activity, R.color.black_or_white))
        setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
        background = GradientDrawable().apply {
            setColor(ContextCompat.getColor(activity, R.color.button_background))
            cornerRadius = Tools.dpToPx(10f)
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(2f); bottomMargin = dp(2f) }
        setOnClickListener {
            dismiss()
            action()
        }
    }

    private fun pickKeys(picked: (List<Int>) -> Unit) {
        keyboard.setOnMultiKeycodeSelectListener { picked(it) }.show()
    }

    private fun label(keys: List<Int>): String {
        val names = EfficientAndroidLWJGLKeycode.generateKeyName()
        return keys.joinToString(" + ") { names.getOrNull(it) ?: "?" }
    }

    private fun shortcuts(): List<List<Int>> = AllSettings.gameMenuShortcuts.getValue().split(";")
        .map { keys -> keys.split(",").mapNotNull { it.toIntOrNull() } }
        .filter { it.isNotEmpty() }

    private fun save(shortcuts: List<List<Int>>) {
        AllSettings.gameMenuShortcuts.put(shortcuts.joinToString(";") { it.joinToString(",") }).save()
    }

    private fun confirmRemove(keys: List<Int>) {
        dismiss()
        MaterialAlertDialogBuilder(activity)
            .setMessage(activity.getString(R.string.shortcut_remove, label(keys)))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.generic_confirm) { _, _ -> save(shortcuts() - listOf(keys).toSet()) }
            .show()
    }
}
