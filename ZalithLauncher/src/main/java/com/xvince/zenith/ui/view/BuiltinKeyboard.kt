package com.xvince.zenith.ui.view

import android.annotation.SuppressLint
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.xvince.zenith.R
import com.xvince.zenith.setting.AllSettings
import com.xvince.zenith.setting.unit.BooleanSettingUnit
import com.xvince.zenith.setting.unit.IntSettingUnit
import com.xvince.zenith.utils.Haptics
import net.kdt.pojavlaunch.LwjglGlfwKeycode
import org.lwjgl.glfw.CallbackBridge

/** A small in-game keyboard, so no keyboard app has to be loaded while playing */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class BuiltinKeyboard(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val keyHeight: Int
        get() = (minOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) *
                0.085f * AllSettings.builtinKeyboardHeight.getValue() / 100f).toInt()
    private val animated: Boolean get() = AllSettings.builtinKeyboardAnimation.getValue()
    private var popup: LinearLayout? = null
    private var capsLock = false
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
        header.addView(headerButton("⚙") { showSettings() })
        header.addView(headerButton("✕") { close() })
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
        if (visibility == VISIBLE) close() else open()
    }

    private fun open() {
        animate().cancel()
        alpha = 0f
        visibility = VISIBLE
        post {
            val x = AllSettings.builtinKeyboardX.getValue().toFloat()
            move(x, AllSettings.builtinKeyboardY.getValue().toFloat())
            val opacity = AllSettings.builtinKeyboardOpacity.getValue() / 100f
            if (animated) {
                val restingY = translationY
                translationY = restingY + dp(40)
                animate().alpha(opacity).translationY(restingY).setDuration(160).start()
            } else alpha = opacity
        }
    }

    private fun close() {
        hidePopup()
        if (!animated) {
            visibility = GONE
            return
        }
        val restingY = translationY
        animate().alpha(0f).translationY(restingY + dp(40)).setDuration(120).withEndAction {
            visibility = GONE
            translationY = restingY
        }.start()
    }

    override fun onDetachedFromWindow() {
        hidePopup()
        super.onDetachedFromWindow()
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
            key(if (capsLock) "⇪" else "⇧", 1.6f, active = shift || capsLock,
                onHold = { capsLock = !capsLock; shift = false; post { build() } }
            ) {
                if (capsLock) capsLock = false else shift = !shift
                build()
            }
            rows[3].forEach { char(it) }
            key("↑", 1f, repeat = true) { press(LwjglGlfwKeycode.GLFW_KEY_UP) }
        }
        row {
            key(if (symbols) "ABC" else "?123", 1.5f) { symbols = !symbols; build() }
            key("Esc", 1.2f) { press(LwjglGlfwKeycode.GLFW_KEY_ESCAPE) }
            key("/", 1f, choices = COMMANDS.map { command -> Choice(command.trim()) { command(command) } }) { type('/') }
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

    private class Choice(val label: String, val action: () -> Unit)

    private fun LinearLayout.char(char: Char) {
        val value = if (shift || capsLock) char.uppercaseChar() else char
        key(value.toString(), 1f, preview = true, choices = extras(char)) { type(value) }
    }

    /** What holding a letter, number or symbol offers */
    private fun extras(char: Char): List<Choice> {
        NUMBER_SYMBOLS[char]?.let { symbol -> return listOf(Choice(symbol.toString()) { type(symbol) }) }
        val function = "qwertyuiop".indexOf(char)
        if (function >= 0) {
            val code = LwjglGlfwKeycode.GLFW_KEY_F1 + function
            return listOf(Choice("F${function + 1}") { press(code.toShort()) })
        }
        return ACCENTS[char].orEmpty().map { accent ->
            val value = if (shift || capsLock) accent.uppercaseChar() else accent
            Choice(value.toString()) { type(value) }
        }
    }

    private fun LinearLayout.key(
        label: String,
        weight: Float,
        repeat: Boolean = false,
        active: Boolean = false,
        preview: Boolean = false,
        choices: List<Choice> = emptyList(),
        onHold: (() -> Unit)? = null,
        action: () -> Unit
    ) {
        val view = TextView(context).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = keyBackground(active)
        }
        val repeater = object : Runnable {
            override fun run() {
                action()
                view.postDelayed(this, 60)
            }
        }
        var held = false
        var selected = -1
        val holder = Runnable {
            if (onHold != null) {
                held = true
                onHold()
            } else if (choices.isNotEmpty()) {
                held = true
                selected = 0
                showPopup(view, choices.map { it.label })
                highlight(selected)
            }
        }
        fun release() {
            view.removeCallbacks(repeater)
            view.removeCallbacks(holder)
            if (animated) view.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
            view.alpha = 1f
            hidePopup()
        }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    held = false
                    selected = -1
                    view.alpha = 0.6f
                    if (animated) view.animate().scaleX(0.88f).scaleY(0.88f).setDuration(60).start()
                    if (AllSettings.builtinKeyboardVibrate.getValue()) Haptics.tick(context)
                    if (preview && AllSettings.builtinKeyboardPopup.getValue()) showPopup(view, listOf(label))
                    if (repeat) {
                        action()
                        view.postDelayed(repeater, 400)
                    } else if (AllSettings.builtinKeyboardLongPress.getValue()) {
                        view.postDelayed(holder, AllSettings.builtinKeyboardDelay.getValue().toLong())
                    }
                }
                MotionEvent.ACTION_MOVE -> if (selected >= 0) {
                    selected = choiceAt(event.rawX, event.rawY)
                    highlight(selected)
                }
                MotionEvent.ACTION_UP -> {
                    val choice = choices.getOrNull(selected)
                    release()
                    when {
                        held -> choice?.action?.invoke()
                        !repeat -> action()
                    }
                }
                MotionEvent.ACTION_CANCEL -> release()
            }
            true
        }
        addView(view, LayoutParams(0, LayoutParams.MATCH_PARENT, weight).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        })
    }

    private fun keyBackground(active: Boolean) = GradientDrawable().apply {
        cornerRadius = dp(if (active) 18 else 8).toFloat()
        setColor(ContextCompat.getColor(context, R.color.background_item))
        if (active) setStroke(dp(2), textColor)
    }

    /** A bubble above [anchor]; it takes no touches, the key keeps tracking the finger */
    private fun showPopup(anchor: View, labels: List<String>) {
        hidePopup()
        val container = parent as? FrameLayout ?: return
        val bubble = LinearLayout(context).apply {
            setBackgroundResource(R.drawable.dialog_background)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            elevation = this@BuiltinKeyboard.elevation + dp(4)
        }
        labels.forEach { label ->
            bubble.addView(TextView(context).apply {
                text = label
                textSize = if (label.length > 3) 13f else 20f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(textColor)
                minWidth = maxOf(anchor.width, dp(40))
                setPadding(dp(8), 0, dp(8), 0)
            }, LayoutParams(LayoutParams.WRAP_CONTENT, maxOf(anchor.height, dp(40))))
        }
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        bubble.measure(unspecified, unspecified)
        val anchorPosition = IntArray(2).also { anchor.getLocationInWindow(it) }
        val containerPosition = IntArray(2).also { container.getLocationInWindow(it) }
        val x = anchorPosition[0] - containerPosition[0] + (anchor.width - bubble.measuredWidth) / 2
        val y = anchorPosition[1] - containerPosition[1] - bubble.measuredHeight - dp(6)
        container.addView(bubble, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.LEFT
        ))
        bubble.translationX = x.coerceIn(0, maxOf(0, container.width - bubble.measuredWidth)).toFloat()
        bubble.translationY = maxOf(0, y).toFloat()
        if (animated) {
            bubble.scaleX = 0.7f
            bubble.scaleY = 0.7f
            bubble.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
        }
        popup = bubble
    }

    private fun hidePopup() {
        popup?.let { (it.parent as? ViewGroup)?.removeView(it) }
        popup = null
    }

    /** The choice under the finger, by column; sliding well below the key cancels */
    private fun choiceAt(rawX: Float, rawY: Float): Int {
        val bubble = popup ?: return -1
        val position = IntArray(2).also { bubble.getLocationOnScreen(it) }
        if (rawY > position[1] + bubble.height + keyHeight * 2) return -1
        val x = rawX - position[0]
        for (i in 0 until bubble.childCount) {
            if (x < bubble.getChildAt(i).right) return i
        }
        return bubble.childCount - 1
    }

    private fun highlight(index: Int) {
        val bubble = popup ?: return
        for (i in 0 until bubble.childCount) {
            bubble.getChildAt(i).background = if (i == index) keyBackground(true) else null
        }
    }

    /** Opens the chat with the command typed, ready to finish and send */
    private fun command(text: String) {
        if (CallbackBridge.isGrabbing()) {
            CallbackBridge.sendKeyPress('/'.code)
            postDelayed({ text.drop(1).forEach { CallbackBridge.sendChar(it, 0) } }, 150)
        } else text.forEach { CallbackBridge.sendChar(it, 0) }
    }

    private fun showSettings() {
        val content = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        fun toggle(title: Int, setting: BooleanSettingUnit) {
            content.addView(Switch(context).apply {
                setText(title)
                isChecked = setting.getValue()
                setPadding(0, dp(6), 0, dp(6))
                setOnCheckedChangeListener { _, checked -> setting.put(checked).save() }
            })
        }
        fun slider(title: Int, unit: String, setting: IntSettingUnit, min: Int, max: Int) {
            val label = TextView(context)
            fun describe(value: Int) {
                label.text = "${context.getString(title)}: $value$unit"
            }
            describe(setting.getValue())
            content.addView(label)
            content.addView(SeekBar(context).apply {
                this.max = max - min
                progress = setting.getValue() - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        setting.put(progress + min).save()
                        describe(progress + min)
                        applySize()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) {}
                    override fun onStopTrackingTouch(bar: SeekBar) {}
                })
            })
        }
        toggle(R.string.keyboard_popup, AllSettings.builtinKeyboardPopup)
        toggle(R.string.keyboard_long_press, AllSettings.builtinKeyboardLongPress)
        toggle(R.string.keyboard_animation, AllSettings.builtinKeyboardAnimation)
        toggle(R.string.keyboard_vibrate, AllSettings.builtinKeyboardVibrate)
        slider(R.string.keyboard_delay, " ms", AllSettings.builtinKeyboardDelay, 150, 800)
        slider(R.string.keyboard_height, "%", AllSettings.builtinKeyboardHeight, 70, 140)
        slider(R.string.keyboard_width, "%", AllSettings.builtinKeyboardWidth, 45, 100)
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.setting_builtin_keyboard_title)
            .setView(ScrollView(context).apply { addView(content) })
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun applySize() {
        layoutParams = layoutParams.apply {
            width = (resources.displayMetrics.widthPixels * AllSettings.builtinKeyboardWidth.getValue() / 100f).toInt()
        }
        build()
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
        if (shift && !capsLock) {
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

        private val NUMBER_SYMBOLS = "1234567890".zip("!@#$%^&*()").toMap()
        private val ACCENTS = mapOf('a' to "áàâä", 's' to "ß", 'c' to "ç", 'n' to "ñ")
        private val COMMANDS = listOf("/gamemode ", "/tp ", "/time set day", "/weather clear", "/give @s ")

        @JvmStatic
        fun attach(container: FrameLayout): BuiltinKeyboard {
            val width = (container.resources.displayMetrics.widthPixels *
                    AllSettings.builtinKeyboardWidth.getValue() / 100f).toInt()
            return BuiltinKeyboard(container.context).also {
                it.visibility = GONE
                it.elevation = it.dp(8).toFloat()
                container.addView(it, FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            }
        }
    }
}
