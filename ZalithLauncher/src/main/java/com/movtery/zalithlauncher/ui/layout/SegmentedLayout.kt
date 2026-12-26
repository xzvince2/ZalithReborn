package com.movtery.zalithlauncher.ui.layout

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.LinearLayoutCompat
import com.movtery.zalithlauncher.R

/**
 * A grouped list: every row is its own card, with large corners at the two ends of a group.
 * A TextView that can't be clicked is a heading: it stays bare and starts a new group.
 * Rows that are hidden are skipped.
 */
class SegmentedLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayoutCompat(context, attrs, defStyleAttr) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val group = mutableListOf<View>()
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == View.GONE) continue
            if (child is TextView && !child.isClickable) {
                applyGroup(group)
                group.clear()
            } else group.add(child)
        }
        applyGroup(group)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun applyGroup(rows: List<View>) {
        rows.forEachIndexed { index, row -> SegmentedCards.apply(row, index, rows.size) }
    }
}
