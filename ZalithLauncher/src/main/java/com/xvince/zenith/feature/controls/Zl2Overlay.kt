package com.xvince.zenith.feature.controls

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import com.movtery.inputmap.keycodes.ControlEventKeycode
import com.movtery.layer_controller.ControlBoxLayout
import com.movtery.layer_controller.event.ClickEvent
import com.movtery.layer_controller.event.EventHandler
import com.movtery.layer_controller.layout.loadLayoutFromFile
import com.movtery.layer_controller.observable.ObservableControlLayout
import com.xvince.zenith.setting.AllSettings
import org.json.JSONObject
import org.lwjgl.glfw.CallbackBridge
import java.io.File

/**
 * Plays ZalithLauncher 2 format control layouts over the game, using its LayerController module.
 * Touches that land outside the controls are handed to [target], so the mouse, camera and
 * touchpad behave the same as with the old layouts.
 */
class Zl2Overlay(
    private val view: ComposeView,
    private val target: ViewGroup,
    private val openMenu: Runnable,
    private val toggleKeyboard: Runnable
) {
    private var layout by mutableStateOf<ObservableControlLayout?>(null)
    private var editor by mutableStateOf<Zl2EditorState?>(null)
    private var file: File? = null
    private var grabbing by mutableStateOf(CallbackBridge.isGrabbing())

    /** Pointers that a control owns, and pointers that may only move the camera */
    private val occupied = mutableSetOf<PointerId>()
    private val moveOnly = mutableSetOf<PointerId>()

    /** Pointers currently forwarded to the game, in MotionEvent order */
    private val forwarded = LinkedHashMap<PointerId, Forwarded>()
    private var downTime = 0L

    private class Forwarded(val id: Int, var x: Float, var y: Float, val toolType: Int)

    private val scrollRepeats = HashMap<String, Runnable>()

    var hasMenuButton = false
        private set

    val isActive: Boolean get() = layout != null
    val isEditing: Boolean get() = editor != null

    /** Opens the editor on the layout being played; [onExit] has to load it again */
    fun edit(onExit: Runnable) {
        val current = file ?: return
        hide()
        editor = Zl2EditorState(current) {
            editor = null
            view.visibility = android.view.View.GONE
            onExit.run()
        }
        view.visibility = android.view.View.VISIBLE
    }

    fun requestEditorExit() {
        editor?.requestExit()
    }

    init {
        CallbackBridge.addGrabListener { grabbing = it }
        view.setContent {
            editor?.let {
                Zl2Editor(it)
                return@setContent
            }
            val current = layout ?: return@setContent
            val isGrabbing by rememberUpdatedState(grabbing)
            ControlBoxLayout(
                modifier = Modifier.fillMaxSize(),
                observedLayout = current,
                eventHandler = EventHandler { event, pressed -> onEvent(event, pressed) },
                isCursorGrabbing = grabbing,
                checkOccupiedPointers = { it in occupied },
                opacity = { (AllSettings.controlOpacity.getValue() / 100f).coerceIn(0f, 1f) },
                markPointerAsMoveOnly = { moveOnly.add(it) },
                onOccupiedPointer = { occupied.add(it) },
                onReleasePointer = { occupied.remove(it) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { handlePointer(it, isGrabbing) }
                                }
                            }
                        }
                )
            }
        }
    }

    /** @return false when [file] is not a ZL2 layout, leaving the overlay hidden */
    fun show(file: File): Boolean {
        hide()
        return runCatching {
            if (!isZl2(file)) return false
            val text = file.readText()
            this.file = file
            layout = ObservableControlLayout(loadLayoutFromFile(file))
            hasMenuButton = text.contains("launcher.event.switch_menu")
            view.visibility = android.view.View.VISIBLE
            true
        }.getOrElse {
            android.util.Log.w("Zl2Overlay", "Could not load ${file.name}", it)
            android.widget.Toast.makeText(
                view.context, "Could not load this ZL2 layout: ${it.message}", android.widget.Toast.LENGTH_LONG
            ).show()
            false
        }
    }

    fun hide() {
        scrollRepeats.values.forEach { view.removeCallbacks(it) }
        scrollRepeats.clear()
        cancelForwarded()
        occupied.clear()
        moveOnly.clear()
        layout = null
        hasMenuButton = false
        view.visibility = android.view.View.GONE
    }

    private fun handlePointer(change: PointerInputChange, isGrabbing: Boolean) {
        val id = change.id
        val known = forwarded[id]
        if (id in moveOnly) {
            //Camera pass-through: moves the view, never clicks
            if (change.pressed && isGrabbing) {
                val speed = AllSettings.mouseSpeed.getValue() / 100f
                CallbackBridge.mouseX += (change.position.x - change.previousPosition.x) * speed
                CallbackBridge.mouseY += (change.position.y - change.previousPosition.y) * speed
                CallbackBridge.sendCursorPos(CallbackBridge.mouseX, CallbackBridge.mouseY)
            }
            if (!change.pressed) moveOnly.remove(id)
            return
        }
        if (known == null) {
            if (!change.pressed || change.previousPressed || change.isConsumed || id in occupied) return
            val used = forwarded.values.map { it.id }.toSet()
            val pointer = Forwarded(
                (0..31).first { it !in used },
                change.position.x, change.position.y,
                when (change.type) {
                    PointerType.Mouse -> MotionEvent.TOOL_TYPE_MOUSE
                    PointerType.Stylus -> MotionEvent.TOOL_TYPE_STYLUS
                    else -> MotionEvent.TOOL_TYPE_FINGER
                }
            )
            if (forwarded.isEmpty()) downTime = SystemClock.uptimeMillis()
            forwarded[id] = pointer
            send(if (forwarded.size == 1) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN, forwarded.size - 1)
        } else {
            known.x = change.position.x
            known.y = change.position.y
            if (change.pressed) {
                send(MotionEvent.ACTION_MOVE, 0)
            } else {
                val index = forwarded.keys.indexOf(id)
                send(if (forwarded.size == 1) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP, index)
                forwarded.remove(id)
            }
        }
    }

    private fun cancelForwarded() {
        if (forwarded.isNotEmpty()) send(MotionEvent.ACTION_CANCEL, 0)
        forwarded.clear()
    }

    private fun send(action: Int, index: Int) {
        val pointers = forwarded.values.toList()
        val properties = Array(pointers.size) { i ->
            MotionEvent.PointerProperties().also {
                it.id = pointers[i].id
                it.toolType = pointers[i].toolType
            }
        }
        val coords = Array(pointers.size) { i ->
            MotionEvent.PointerCoords().also {
                it.x = pointers[i].x
                it.y = pointers[i].y
                it.pressure = 1f
                it.size = 1f
            }
        }
        val event = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(),
            action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            pointers.size, properties, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        target.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun onEvent(event: ClickEvent, pressed: Boolean) {
        val key = event.key
        when (event.type) {
            ClickEvent.Type.Key -> sendKey(key, pressed)
            ClickEvent.Type.LauncherEvent -> when {
                key.startsWith("GLFW_MOUSE_") -> sendKey(key, pressed)
                key == "launcher.event.switch_ime" -> if (pressed) toggleKeyboard.run()
                key == "launcher.event.switch_menu" -> if (pressed) openMenu.run()
                key.startsWith("launcher.event.scroll_up") -> scroll(key, 1.0, pressed)
                key.startsWith("launcher.event.scroll_down") -> scroll(key, -1.0, pressed)
            }
            ClickEvent.Type.SendText -> if (pressed) sendText(key)
            else -> {}
        }
    }

    private fun sendKey(name: String, pressed: Boolean) {
        val code = ControlEventKeycode.getKeycodeFromEvent(name)?.toInt() ?: return
        if (name.startsWith("GLFW_MOUSE_")) {
            CallbackBridge.sendMouseButton(code, pressed)
        } else {
            CallbackBridge.sendKeyPress(code, CallbackBridge.getCurrentMods(), pressed)
            CallbackBridge.setModifiers(code, pressed)
        }
    }

    /** One notch per press; held buttons keep scrolling unless they are the ".single" kind */
    private fun scroll(key: String, direction: Double, pressed: Boolean) {
        scrollRepeats.remove(key)?.let { view.removeCallbacks(it) }
        if (!pressed) return
        CallbackBridge.sendScroll(0.0, direction)
        if (key.endsWith(".single")) return
        val repeat = object : Runnable {
            override fun run() {
                CallbackBridge.sendScroll(0.0, direction)
                view.postDelayed(this, 80)
            }
        }
        scrollRepeats[key] = repeat
        view.postDelayed(repeat, 350)
    }

    /** In game the chat is opened for the text, then sent */
    private fun sendText(text: String) {
        val inGame = CallbackBridge.isGrabbing()
        if (inGame) CallbackBridge.sendKeyPress(GLFW_KEY_T)
        view.postDelayed({
            text.forEach { CallbackBridge.sendChar(it, 0) }
            if (inGame) CallbackBridge.sendKeyPress(GLFW_KEY_ENTER)
        }, if (inGame) 100 else 0)
    }

    companion object {
        @JvmStatic
        fun isZl2(file: File): Boolean = runCatching {
            val json = JSONObject(file.readText())
            json.has("layers") && json.has("editorVersion")
        }.getOrDefault(false)

        private const val GLFW_KEY_T = 84
        private const val GLFW_KEY_ENTER = 257
    }
}
