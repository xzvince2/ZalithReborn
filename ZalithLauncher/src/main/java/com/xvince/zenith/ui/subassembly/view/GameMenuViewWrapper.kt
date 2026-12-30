package com.xvince.zenith.ui.subassembly.view

import android.app.Activity
import android.view.View
import android.widget.TextView
import com.getkeepsafe.taptargetview.TapTargetView
import com.xvince.zenith.R
import com.xvince.zenith.setting.AllSettings
import com.xvince.zenith.task.TaskExecutors
import com.xvince.zenith.utils.NewbieGuideUtils
import com.xvince.zenith.utils.file.FileTools.Companion.formatFileSize
import com.xvince.zenith.utils.platform.MemoryUtils
import com.petterp.floatingx.assist.FxGravity
import com.petterp.floatingx.assist.helper.FxScopeHelper
import com.petterp.floatingx.listener.IFxViewLifecycle
import com.petterp.floatingx.listener.control.IFxScopeControl
import com.petterp.floatingx.view.FxViewHolder
import org.lwjgl.glfw.CallbackBridge
import java.util.Timer
import java.util.TimerTask

class GameMenuViewWrapper @JvmOverloads constructor(
    private val activity: Activity,
    private val listener: View.OnClickListener,
    private val showInfo: Boolean,
    /** When set, a tap opens the shortcut panel instead of the game menu */
    private val sendKeys: ((List<Int>) -> Unit)? = null
) {
    companion object {
        private const val TAG = "GameMenuViewWrapper"
    }

    private var timer: Timer? = null
    private val memoryText: String = AllSettings.gameMenuMemoryText.getValue()
    private var showMemory: Boolean = false
    private var showFPS: Boolean = false
    private var visible: Boolean = false

    private var scopeFx: IFxScopeControl? = null

    private val shortcuts = sendKeys?.let { send ->
        ShortcutPanel(activity, { listener.onClick(View(activity)) }, send)
    }
    private val infoLabel = if (showInfo) InfoLabel(activity) else null

    init {
        refreshState()
    }

    private fun getWindow(): IFxScopeControl {
        return FxScopeHelper.Builder().apply {
            setLayout(R.layout.view_game_menu_window)
            setOnClickListener(0L) { view ->
                val panel = shortcuts?.takeIf { AllSettings.gameMenuTap.getValue() == "panel" }
                panel?.toggle(view) ?: listener.onClick(view)
            }
            //The tab lives on the side of the screen
            setEnableEdgeAdsorption(FloatingButtonStyle.isTab)
            addViewLifecycle(object : IFxViewLifecycle {
                override fun initView(holder: FxViewHolder) {
                    //Each look draws its own shape
                    holder.view.background = null
                    FloatingButtonStyle.apply(holder.view.findViewById(R.id.settings_button))
                    holder.view.alpha = AllSettings.gameMenuAlpha.getValue().toFloat() / 100f
                }
            })
            setGravity(getCurrentGravity().let {
                if (FloatingButtonStyle.isTab && it == FxGravity.CENTER) FxGravity.LEFT_OR_CENTER else it
            })
        }.build().toControl(activity)
    }

    private fun startNewbieGuide(mainView: View) {
        if (NewbieGuideUtils.showOnlyOne(TAG)) return
        TapTargetView.showFor(
            activity,
            NewbieGuideUtils.getSimpleTarget(activity, mainView,
                activity.getString(R.string.setting_category_game_menu),
                activity.getString(R.string.newbie_guide_game_menu)
            )
        )
    }

    fun setVisibility(visible: Boolean) {
        this.visible = visible
        thinkForVisibility()
    }

    fun refreshSettingsState() {
        refreshState()
        infoLabel?.applyStyle()
        thinkForVisibility()
    }

    /**
     * 根据三个条件判断是否显示悬浮窗（是否想要显示、是否展示内存信息、是否展示FPS）
     */
    private fun thinkForVisibility() {
        //The editor (no key sender) always keeps its button
        if (visible && (sendKeys == null || AllSettings.gameMenuFloating.getValue())) {
            if (scopeFx == null) {
                scopeFx = getWindow().apply {
                    show()
                    getView()?.let { startNewbieGuide(it) }
                }
            }
        } else {
            shortcuts?.dismiss()
            scopeFx?.cancel()
            scopeFx = null
        }
        updateInfoText()
    }

    private fun refreshState() {
        showMemory = AllSettings.gameMenuShowMemory.getValue()
        showFPS = AllSettings.gameMenuShowFPS.getValue()
    }

    private fun updateInfoText() {
        cancelInfoTimer()
        val label = infoLabel ?: return
        if (!showMemory && !showFPS) return label.show("")

        timer = Timer().apply {
            schedule(object : TimerTask() {
                override fun run() {
                    val parts = mutableListOf<String>()
                    if (showFPS) parts.add("FPS: ${CallbackBridge.getCurrentFps()}")
                    if (showMemory) {
                        parts.add("$memoryText ${getUsedDeviceMemory()}/${getTotalDeviceMemory()}".take(40))
                    }
                    TaskExecutors.runInUIThread { label.show(parts.joinToString("  ")) }
                }
            }, 0, AllSettings.gameMenuInfoRefreshRate.getValue().toLong())
        }
    }

    private fun getUsedDeviceMemory(): String = formatFileSize(MemoryUtils.getUsedDeviceMemory(activity))

    private fun getTotalDeviceMemory(): String = formatFileSize(MemoryUtils.getTotalDeviceMemory(activity))

    private fun cancelInfoTimer() {
        timer?.cancel()
        timer = null
    }

    private fun getCurrentGravity(): FxGravity {
        return when(AllSettings.gameMenuLocation.getValue()) {
            "left_or_top" -> FxGravity.LEFT_OR_TOP
            "left_or_bottom" -> FxGravity.LEFT_OR_BOTTOM
            "right_or_top" -> FxGravity.RIGHT_OR_TOP
            "right_or_bottom" -> FxGravity.RIGHT_OR_BOTTOM
            "top_or_center" -> FxGravity.TOP_OR_CENTER
            "bottom_or_center" -> FxGravity.BOTTOM_OR_CENTER
            "center" -> FxGravity.CENTER
            else -> FxGravity.CENTER
        }
    }
}