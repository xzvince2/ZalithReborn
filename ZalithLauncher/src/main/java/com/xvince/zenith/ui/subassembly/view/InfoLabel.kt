package com.xvince.zenith.ui.subassembly.view

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.xvince.zenith.R
import com.xvince.zenith.setting.AllSettings
import net.kdt.pojavlaunch.Tools

/** The FPS and memory readout, its own small label that can be dragged anywhere */
@SuppressLint("ClickableViewAccessibility")
class InfoLabel(activity: Activity) {
    private val view = TextView(activity).apply {
        setTextColor(Color.WHITE)
        textSize = 11f * AllSettings.gameInfoSize.getValue() / 100f
        alpha = AllSettings.gameInfoTextOpacity.getValue() / 100f
        setBackgroundResource(R.drawable.background_game_menu)
        val padding = Tools.dpToPx(6f).toInt()
        setPadding(padding, padding / 2, padding, padding / 2)
        visibility = View.GONE
    }

    /** Picks up a changed size or opacity */
    fun applyStyle() {
        view.textSize = 11f * AllSettings.gameInfoSize.getValue() / 100f
        view.alpha = AllSettings.gameInfoTextOpacity.getValue() / 100f
    }

    init {
        activity.addContentView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START
        ))
        view.translationX = AllSettings.gameInfoX.getValue().toFloat()
        view.translationY = AllSettings.gameInfoY.getValue().toFloat()
        var lastX = 0f
        var lastY = 0f
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val parent = view.parent as View
                    view.translationX = (view.translationX + event.rawX - lastX).coerceIn(0f, maxOf(0, parent.width - view.width).toFloat())
                    view.translationY = (view.translationY + event.rawY - lastY).coerceIn(0f, maxOf(0, parent.height - view.height).toFloat())
                }
                MotionEvent.ACTION_UP -> {
                    AllSettings.gameInfoX.put(view.translationX.toInt()).save()
                    AllSettings.gameInfoY.put(view.translationY.toInt()).save()
                }
            }
            lastX = event.rawX
            lastY = event.rawY
            true
        }
    }

    fun show(text: String) {
        view.text = text
        view.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }
}
