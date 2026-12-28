package com.xvince.anim.animations

import com.xvince.anim.animations.bounce.BounceEnlargeAnimator
import com.xvince.anim.animations.bounce.BounceInDownAnimator
import com.xvince.anim.animations.bounce.BounceInLeftAnimator
import com.xvince.anim.animations.bounce.BounceInRightAnimator
import com.xvince.anim.animations.bounce.BounceInUpAnimator
import com.xvince.anim.animations.bounce.BounceShrinkAnimator
import com.xvince.anim.animations.fade.FadeInAnimator
import com.xvince.anim.animations.fade.FadeInDownAnimator
import com.xvince.anim.animations.fade.FadeInLeftAnimator
import com.xvince.anim.animations.fade.FadeInRightAnimator
import com.xvince.anim.animations.fade.FadeInUpAnimator
import com.xvince.anim.animations.fade.FadeOutAnimator
import com.xvince.anim.animations.fade.FadeOutDownAnimator
import com.xvince.anim.animations.fade.FadeOutLeftAnimator
import com.xvince.anim.animations.fade.FadeOutRightAnimator
import com.xvince.anim.animations.fade.FadeOutUpAnimator
import com.xvince.anim.animations.other.PulseAnimator
import com.xvince.anim.animations.other.ShakeAnimator
import com.xvince.anim.animations.other.WobbleAnimator
import com.xvince.anim.animations.slide.SlideInDownAnimator
import com.xvince.anim.animations.slide.SlideInLeftAnimator
import com.xvince.anim.animations.slide.SlideInRightAnimator
import com.xvince.anim.animations.slide.SlideInUpAnimator
import com.xvince.anim.animations.slide.SlideOutDownAnimator
import com.xvince.anim.animations.slide.SlideOutLeftAnimator
import com.xvince.anim.animations.slide.SlideOutRightAnimator
import com.xvince.anim.animations.slide.SlideOutUpAnimator

enum class Animations(val animator: BaseAnimator) {
    //Bounce
    BounceInDown(BounceInDownAnimator()),
    BounceInLeft(BounceInLeftAnimator()),
    BounceInRight(BounceInRightAnimator()),
    BounceInUp(BounceInUpAnimator()),
    BounceEnlarge(BounceEnlargeAnimator()),
    BounceShrink(BounceShrinkAnimator()),

    //Fade in
    FadeIn(FadeInAnimator()),
    FadeInLeft(FadeInLeftAnimator()),
    FadeInRight(FadeInRightAnimator()),
    FadeInUp(FadeInUpAnimator()),
    FadeInDown(FadeInDownAnimator()),

    //Fade out
    FadeOut(FadeOutAnimator()),
    FadeOutLeft(FadeOutLeftAnimator()),
    FadeOutRight(FadeOutRightAnimator()),
    FadeOutUp(FadeOutUpAnimator()),
    FadeOutDown(FadeOutDownAnimator()),

    //Slide in
    SlideInLeft(SlideInLeftAnimator()),
    SlideInRight(SlideInRightAnimator()),
    SlideInUp(SlideInUpAnimator()),
    SlideInDown(SlideInDownAnimator()),

    //Slide out
    SlideOutLeft(SlideOutLeftAnimator()),
    SlideOutRight(SlideOutRightAnimator()),
    SlideOutUp(SlideOutUpAnimator()),
    SlideOutDown(SlideOutDownAnimator()),

    //Other
    Pulse(PulseAnimator()),
    Wobble(WobbleAnimator()),
    Shake(ShakeAnimator())
}