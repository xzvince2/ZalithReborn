package com.xvince.anim.animations.bounce

import android.animation.Animator
import android.animation.ObjectAnimator
import android.view.View
import com.xvince.anim.animations.BaseAnimator

class BounceEnlargeAnimator: BaseAnimator() {
    override fun getAnimators(target: View): Array<Animator> {
        return arrayOf(
            ObjectAnimator.ofFloat(target, "alpha", 0f, 1f),
            ObjectAnimator.ofFloat(target, "scaleX", 0.92f, 1f),
            ObjectAnimator.ofFloat(target, "scaleY", 0.92f, 1f))
    }
}