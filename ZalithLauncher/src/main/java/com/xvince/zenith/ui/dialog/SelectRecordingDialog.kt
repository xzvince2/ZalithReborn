package com.xvince.zenith.ui.dialog

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.recyclerview.widget.RecyclerView
import com.xvince.zenith.R
import com.xvince.zenith.feature.record.ScreenRecorder
import com.xvince.zenith.ui.subassembly.filelist.FileItemBean
import com.xvince.zenith.ui.subassembly.filelist.FileRecyclerViewCreator

class SelectRecordingDialog(
    context: Context,
    private val listener: Listener
) : AbstractSelectDialog(context) {

    override fun initDialog(recyclerView: RecyclerView) {
        setTitleText(R.string.record_start)

        val options = listOf(30, 60).flatMap { fps -> ScreenRecorder.QUALITIES.map { fps to it } }
        val items = options.map { (fps, quality) -> FileItemBean("$fps FPS - ${quality.label}", null as Drawable?) }

        FileRecyclerViewCreator(
            context,
            recyclerView,
            { position: Int, _: FileItemBean ->
                val (fps, quality) = options[position]
                listener.onSelected(fps, quality)
                dismiss()
            },
            null,
            items.toMutableList()
        )
    }

    fun interface Listener {
        fun onSelected(fps: Int, quality: ScreenRecorder.Quality)
    }
}
