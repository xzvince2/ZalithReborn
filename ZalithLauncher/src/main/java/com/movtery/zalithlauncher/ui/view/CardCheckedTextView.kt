package com.movtery.zalithlauncher.ui.view

import android.content.Context
import android.graphics.drawable.InsetDrawable
import android.util.AttributeSet
import android.widget.AbsListView
import androidx.appcompat.widget.AppCompatCheckedTextView
import androidx.core.content.ContextCompat
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.layout.SegmentedCards

/** A choice in a Material list dialog, drawn as one card of a group */
class CardCheckedTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : AppCompatCheckedTextView(context, attrs) {
    private var card = 0

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val list = parent as? AbsListView ?: return
        val background = SegmentedCards.background(list.getPositionForView(this), list.adapter.count)
        if (background == card) return
        card = background

        val side = resources.getDimensionPixelSize(R.dimen._14sdp)
        val gap = resources.getDimensionPixelSize(R.dimen._1sdp)
        val inner = resources.getDimensionPixelSize(R.dimen._12sdp)
        post {
            setBackground(InsetDrawable(ContextCompat.getDrawable(context, background), side, gap, side, gap))
            setPadding(side + inner, 0, side + inner, 0)
        }
    }
}
