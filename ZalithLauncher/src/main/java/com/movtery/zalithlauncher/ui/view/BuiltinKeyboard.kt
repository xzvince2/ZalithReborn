package com.movtery.zalithlauncher.ui.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import net.kdt.pojavlaunch.LwjglGlfwKeycode
import org.lwjgl.glfw.CallbackBridge

/** A small in-game keyboard, so no keyboard app has to be loaded while playing */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class BuiltinKeyboard(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val keyHeight = (minOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) * 0.085f).toInt()
    private val textColor = ContextCompat.getColor(context, R.color.black_or_white)
    private val keys = LinearLayout(context).apply { orientation = VERTICAL }
    private var shift = false
    private var symbols = false

    init {
        orientation = VERTICAL
        isClickable = true
        setBackgroundResource(R.drawable.dialog_background)
        val padding = dp(6)
        setPadding(padding, padding, padding, padding)
        addView(createHeader())
        addView(keys)
        alpha = AllSettings.builtinKeyboardOpacity.getValue() / 100f
        build()
    }

    private fun dp(value: Int) = (value * density).toInt()

    private fun createHeader(): View {
        val header = LinearLayout(context)
        val handle = TextView(context).apply {
            text = "⠿"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(textColor)
        }
        var lastX = 0f
        var lastY = 0f
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { lastX = event.rawX; lastY = event.rawY }
                MotionEvent.ACTION_MOVE -> {
                    move(translationX + event.rawX - lastX, translationY + event.rawY - lastY)
                    lastX = event.rawX
                    lastY = event.rawY
                }
                MotionEvent.ACTION_UP -> {
                    AllSettings.builtinKeyboardX.put(translationX.toInt()).save()
                    AllSettings.builtinKeyboardY.put(translationY.toInt()).save()
                }
            }
            true
        }
        header.addView(headerButton("−") { changeOpacity(-10) })
        header.addView(headerButton("+") { changeOpacity(10) })
        header.addView(handle, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        header.addView(headerButton("✕") { visibility = GONE })
        return header
    }

    private fun headerButton(label: String, action: () -> Unit) = TextView(context).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(textColor)
        layoutParams = LayoutParams(dp(44), dp(28))
        setOnClickListener { action() }
    }

    private fun changeOpacity(delta: Int) {
        val value = (AllSettings.builtinKeyboardOpacity.getValue() + delta).coerceIn(30, 100)
        AllSettings.builtinKeyboardOpacity.put(value).save()
        alpha = value / 100f
    }

    /** Keeps the keyboard inside the screen */
    private fun move(x: Float, y: Float) {
        val parent = parent as? ViewGroup ?: return
        val maxX = maxOf(0, parent.width - width) / 2f
        val maxY = maxOf(0, parent.height - height).toFloat()
        translationX = x.coerceIn(-maxX, maxX)
        translationY = y.coerceIn(0f, maxY)
    }

    fun toggle() {
        visibility = if (visibility == VISIBLE) GONE else VISIBLE
        if (visibility == VISIBLE) post {
            move(AllSettings.builtinKeyboardX.getValue().toFloat(), AllSettings.builtinKeyboardY.getValue().toFloat())
        }
    }

    private fun build() {
        keys.removeAllViews()
        val rows = if (symbols) SYMBOL_ROWS else LETTER_ROWS
        row { rows[0].forEach { char(it) } }
        row { rows[1].forEach { char(it) } }
        row {
            key("Tab", 1.3f) { press(LwjglGlfwKeycode.GLFW_KEY_TAB) }
            rows[2].forEach { char(it) }
            key("⌫", 1.6f, repeat = true) { press(LwjglGlfwKeycode.GLFW_KEY_BACKSPACE, '\u0008') }
        }
        row {
            key("⇧", 1.6f, active = shift) { shift = !shift; build() }
            rows[3].forEach { char(it) }
            key("↑", 1f, repeat = true) { press(LwjglGlfwKeycode.GLFW_KEY_UP) }
        }
        row {
            key(if (symbols) "ABC" else "?123", 1.5f) { symbols = !symbols; build() }
            key("Esc", 1.2f) { press(LwjglGlfwKeycode.GLFW_KEY_ESCAPE) }
            char('/')
            key("␣", 3f) { type(' ') }
            key("←", 1f, repeat = true) { press(LwjglGlfwKeycode.GLFW_KEY_LEFT) }
            key("↓", 1f, repeat = true) { press(LwjglGlfwKeycode.GLFW_KEY_DOWN) }
            key("→", 1f, repeat = true) { press(LwjglGlfwKeycode.GLFW_KEY_RIGHT) }
            key("⏎", 1.5f) { press(LwjglGlfwKeycode.GLFW_KEY_ENTER) }
        }
    }

    private fun row(content: LinearLayout.() -> Unit) {
        keys.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            content()
        }, LayoutParams(LayoutParams.MATCH_PARENT, keyHeight))
    }

    private fun LinearLayout.char(char: Char) {
        val value = if (shift) char.uppercaseChar() else char
        key(value.toString(), 1f) { type(value) }
    }

    private fun LinearLayout.key(label: String, weight: Float, repeat: Boolean = false, active: Boolean = false, action: () -> Unit) {
        val view = TextView(context).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = GradientDrawable().apply {
                cornerRadius = dp(if (active) 18 else 8).toFloat()
                setColor(ContextCompat.getColor(context, R.color.background_item))
                if (active) setStroke(dp(2), textColor)
            }
        }
        val repeater = object : Runnable {
            override fun run() {
                action()
                view.postDelayed(this, 60)
            }
        }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.alpha = 0.5f
                    if (repeat) {
                        action()
                        view.postDelayed(repeater, 400)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    view.alpha = 1f
                    view.removeCallbacks(repeater)
                    if (!repeat) action()
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.alpha = 1f
                    view.removeCallbacks(repeater)
                }
            }
            true
        }
        addView(view, LayoutParams(0, LayoutParams.MATCH_PARENT, weight).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        })
    }

    /** Text goes into an open screen; while playing it acts as a key press, such as T or / */
    private fun type(char: Char) {
        val keycode = when (val upper = char.uppercaseChar()) {
            in 'A'..'Z', in '0'..'9', ' ', '/' -> upper.code
            else -> 0
        }
        if (CallbackBridge.isGrabbing()) {
            if (keycode != 0) CallbackBridge.sendKeyPress(keycode)
        } else CallbackBridge.sendChar(char, 0)
        if (shift) {
            shift = false
            post { build() }
        }
    }

    private fun press(key: Short, char: Char = '\u0000') {
        val keycode = key.toInt()
        CallbackBridge.sendKeycode(keycode, char, 0, CallbackBridge.getCurrentMods(), true)
        CallbackBridge.sendKeycode(keycode, char, 0, CallbackBridge.getCurrentMods(), false)
    }

    companion object {
        private val LETTER_ROWS = listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm,.")
        private val SYMBOL_ROWS = listOf("!@#$%^&*()", "-_=+[]{}\\|", ";:'\"<>?", "`~,.€£¥•°")

        @JvmStatic
        fun attach(container: FrameLayout): BuiltinKeyboard {
            val width = (container.resources.displayMetrics.widthPixels * 0.68f).toInt()
            return BuiltinKeyboard(container.context).also {
                it.visibility = GONE
                it.elevation = it.dp(8).toFloat()
                container.addView(it, FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            }
        }
    }
}
