package com.movtery.zalithlauncher.ui.layout

import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import com.movtery.zalithlauncher.R

object SegmentedCards {
    /** The card for a row at this position of a group */
    fun background(index: Int, count: Int): Int = when {
        count <= 1 -> R.drawable.background_card_item
        index == 0 -> R.drawable.background_segment_top
        index == count - 1 -> R.drawable.background_segment_bottom
        else -> R.drawable.background_segment_middle
    }

    @JvmStatic
    fun apply(row: View, index: Int, count: Int) {
        val background = background(index, count)
        if (row.getTag(R.id.segment_background) == background) return
        row.setTag(R.id.segment_background, background)
        row.setBackgroundResource(background)
        (row.layoutParams as? MarginLayoutParams)?.let { params ->
            val gap = row.resources.getDimensionPixelSize(R.dimen._2sdp)
            params.topMargin = if (index == 0) gap * 4 else gap
            params.bottomMargin = 0
        }
    }
}
