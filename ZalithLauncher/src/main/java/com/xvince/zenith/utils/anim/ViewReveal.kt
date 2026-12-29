package com.xvince.zenith.utils.anim

import android.view.View
import com.xvince.anim.AnimPlayer
import com.xvince.anim.animations.Animations
import java.util.WeakHashMap

/** Shows and hides a view with the animation style the user picked */
object ViewReveal {
    private val running = WeakHashMap<View, AnimPlayer>()
    private val target = WeakHashMap<View, Boolean>()

    /** Where the view is heading: it stays visible while it animates out */
    fun isShown(view: View) = target[view] ?: (view.visibility == View.VISIBLE)

    fun set(view: View, show: Boolean, enter: Animations, exit: Animations) {
        if (isShown(view) == show) return
        running.remove(view)?.stop()
        target[view] = show
        reset(view)
        if (show) view.visibility = View.VISIBLE
        running[view] = AnimPlayer.play()
            .apply(AnimPlayer.Entry(view, if (show) enter else exit))
            .setOnEnd {
                if (target[view] == false) {
                    view.visibility = View.GONE
                    reset(view)
                }
            }
            .also { it.start() }
    }

    private fun reset(view: View) {
        view.alpha = 1f
        view.translationX = 0f
        view.translationY = 0f
        view.scaleX = 1f
        view.scaleY = 1f
    }
}
