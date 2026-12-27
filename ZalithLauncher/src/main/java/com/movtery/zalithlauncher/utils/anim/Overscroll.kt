package com.movtery.zalithlauncher.utils.anim

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ScrollView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.movtery.zalithlauncher.R
import kotlin.math.abs

/** MIUI style overscroll: the content follows the finger with resistance, then glides back. Also hides scrollbars. */
object Overscroll {
    @JvmStatic
    fun install(view: View) {
        if (view is RecyclerView || view is ScrollView || view is NestedScrollView) {
            attach(view as ViewGroup)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) install(view.getChildAt(i))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attach(view: ViewGroup) {
        view.isVerticalScrollBarEnabled = false
        if (view.getTag(R.id.tag_overscroll) != null) return
        view.setTag(R.id.tag_overscroll, true)
        view.overScrollMode = View.OVER_SCROLL_NEVER

        var lastY = Float.NaN
        var pulled = 0f

        fun move(offset: Float) {
            for (i in 0 until view.childCount) view.getChildAt(i).translationY = offset
        }

        view.setOnTouchListener { _, event ->
            // Sideways lists keep their normal behaviour
            if (view is RecyclerView && (view.layoutManager as? LinearLayoutManager)?.orientation == RecyclerView.HORIZONTAL) {
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    for (i in 0 until view.childCount) view.getChildAt(i).animate().cancel()
                    lastY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = if (lastY.isNaN()) 0f else event.rawY - lastY
                    lastY = event.rawY
                    val atEdge = (delta > 0 && !view.canScrollVertically(-1)) || (delta < 0 && !view.canScrollVertically(1))
                    if (pulled == 0f && !atEdge) return@setOnTouchListener false
                    val resistance = 1f - (abs(pulled) / view.height.coerceAtLeast(1)).coerceAtMost(0.8f)
                    val next = pulled + delta * 0.5f * resistance
                    // Coming back past the resting place hands the gesture back to scrolling
                    pulled = if (pulled != 0f && next * pulled <= 0f) 0f else next
                    move(pulled)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    lastY = Float.NaN
                    if (pulled != 0f) {
                        pulled = 0f
                        for (i in 0 until view.childCount) {
                            view.getChildAt(i).animate().translationY(0f).setDuration(400)
                                .setInterpolator(DecelerateInterpolator(2f)).start()
                        }
                    }
                    false
                }
                else -> false
            }
        }
    }
}
