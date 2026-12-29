package com.xvince.anim

import android.animation.Animator
import android.animation.AnimatorSet
import android.view.View
import android.view.animation.PathInterpolator
import com.xvince.anim.animations.Animations
import com.xvince.zenith.setting.AllSettings

class AnimPlayer {
    private var mAnimatorSet: AnimatorSet = AnimatorSet()
    private var mAnimators: MutableList<Animator> = ArrayList()
    private var mOnStartCallback: AnimCallback? = null
    private var mOnEndCallback: AnimCallback? = null
    private var mDuration: Long? = null
    private var mDelay: Long? = null

    fun clearEntries() {
        mAnimators.clear()
    }

    fun apply(entry: Entry): AnimPlayer {
        mAnimators.addAll(styled(entry.animations).animator.getAnimators(entry.target))
        return this
    }

    /** The same movement in the style the user picked */
    private fun styled(animation: Animations): Animations {
        val name = animation.name
        val incoming = "In" in name
        return when (AllSettings.animationStyle.getValue()) {
            "fade" -> when {
                name.startsWith("Bounce") || name.startsWith("Fade") || name.startsWith("Slide") ->
                    if (incoming || name == "BounceEnlarge") Animations.FadeIn else Animations.FadeOut
                else -> animation
            }
            "slide" -> Animations.entries.firstOrNull {
                it.name == name.replace("BounceIn", "SlideIn").replace("FadeOut", "SlideOut")
            } ?: animation
            else -> animation
        }
    }

    fun duration(long: Long): AnimPlayer {
        mDuration = long
        return this
    }

    fun delay(long: Long): AnimPlayer {
        mDelay = long
        return this
    }

    fun setOnStart(callback: AnimCallback): AnimPlayer {
        mOnStartCallback = callback
        return this
    }

    fun setOnEnd(callback: AnimCallback): AnimPlayer {
        mOnEndCallback = callback
        return this
    }

    fun start() {
        if (mAnimatorSet.isStarted || mAnimatorSet.isRunning) {
            stop()
        }

        mAnimatorSet.apply {
            val off = AllSettings.animationStyle.getValue() == "none"
            duration = if (off) 0 else mDuration ?: AllSettings.animationSpeed.getValue().toLong()
            startDelay = mDelay ?: 0
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

            removeAllListeners()
            addListener(object : Animator.AnimatorListener {
                override fun onAnimationStart(animation: Animator) {
                    mOnStartCallback?.call()
                }

                override fun onAnimationEnd(animation: Animator) {
                    mOnEndCallback?.call()
                    clearState()
                }

                override fun onAnimationCancel(animation: Animator) {
                    clearState()
                }

                override fun onAnimationRepeat(animation: Animator) {
                }
            })
            playTogether(mAnimators)
            start()
        }
    }

    fun stop() {
        if (mAnimatorSet.isRunning) {
            mAnimatorSet.cancel()
            clearState()
        }
    }

    private fun clearState() {
        mAnimatorSet = AnimatorSet()
    }

    companion object {
        fun play(): AnimPlayer {
            return AnimPlayer()
        }
    }

    data class Entry(val target: View, val animations: Animations)
}
