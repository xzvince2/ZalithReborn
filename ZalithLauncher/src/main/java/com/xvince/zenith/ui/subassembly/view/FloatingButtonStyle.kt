package com.xvince.zenith.ui.subassembly.view

import android.widget.ImageView
import com.xvince.zenith.R
import com.xvince.zenith.setting.AllSettings

object FloatingButtonStyle {
    val isTab get() = AllSettings.gameMenuStyle.getValue() == "tab"

    /** Shows the chosen look at its natural size */
    fun apply(button: ImageView) {
        button.setImageResource(
            when (AllSettings.gameMenuStyle.getValue()) {
                "pill" -> R.drawable.ic_float_pill
                "tab" -> R.drawable.ic_float_tab
                else -> R.drawable.ic_float_logo
            }
        )
        button.layoutParams = button.layoutParams.apply {
            width = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        }
    }
}
