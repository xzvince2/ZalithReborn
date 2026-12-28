package com.xvince.anim.animations.bounce

import android.animation.Animator
import android.animation.ObjectAnimator
import android.view.View
import com.xvince.anim.animations.BaseAnimator

class BounceShrinkAnimator: BaseAnimator() {
    override fun getAnimators(target: View): Array<Animator> {
        return arrayOf(
            ObjectAnimator.ofFloat(target, "alpha", 1f, 0f),
            ObjectAnimator.ofFloat(target, "scaleX", 1f, 0.92f),
            ObjectAnimator.ofFloat(target, "scaleY", 1f, 0.92f))
    }
}