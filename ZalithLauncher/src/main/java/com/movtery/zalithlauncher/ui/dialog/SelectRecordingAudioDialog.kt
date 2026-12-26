package com.movtery.zalithlauncher.ui.dialog

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.recyclerview.widget.RecyclerView
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.subassembly.filelist.FileItemBean
import com.movtery.zalithlauncher.ui.subassembly.filelist.FileRecyclerViewCreator

class SelectRecordingAudioDialog(
    context: Context,
    private val listener: Listener
) : AbstractSelectDialog(context) {

    override fun initDialog(recyclerView: RecyclerView) {
        setTitleText(R.string.record_audio_title)
        val items = mutableListOf(
            FileItemBean(context.getString(R.string.record_audio_internal), null as Drawable?),
            FileItemBean(context.getString(R.string.record_audio_mic), null as Drawable?)
        )

        FileRecyclerViewCreator(
            context,
            recyclerView,
            { position: Int, _: FileItemBean ->
                listener.onSelected(position == 1)
                dismiss()
            },
            null,
            items
        )
    }

    fun interface Listener {
        fun onSelected(withMic: Boolean)
    }
}
