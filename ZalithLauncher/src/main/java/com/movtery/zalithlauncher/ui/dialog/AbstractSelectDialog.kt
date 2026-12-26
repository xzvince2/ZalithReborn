package com.movtery.zalithlauncher.ui.dialog

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import com.movtery.zalithlauncher.R
import androidx.recyclerview.widget.RecyclerView
import com.movtery.zalithlauncher.databinding.DialogSelectItemBinding

abstract class AbstractSelectDialog(context: Context) : FullScreenDialog(context) {
    protected val binding = DialogSelectItemBinding.inflate(layoutInflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        binding.closeButton.setOnClickListener { this.dismiss() }
        //Rows are flat inside popups, the cards are only for full screens
        binding.recyclerView.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = styleRow(view)
            override fun onChildViewDetachedFromWindow(view: View) {}
        })
        initDialog(binding.recyclerView)
    }

    protected open fun styleRow(view: View) {
        view.background = null
        //Plain choices have no icon, don't leave a gap for one
        view.findViewById<ImageView>(R.id.image)?.let { image ->
            val width = if (image.drawable == null) 0 else context.resources.getDimensionPixelSize(R.dimen._18sdp)
            image.layoutParams = image.layoutParams.apply { this.width = width }
        }
    }

    fun setTitleText(text: Int) {
        setTitleText(context.getString(text))
    }

    fun setTitleText(text: String) {
        binding.titleView.text = text
    }

    fun setMessageText(text: Int) {
        setMessageText(context.getString(text))
    }

    fun setMessageText(text: String?) {
        binding.messageView.text = text
        binding.messageView.visibility = if (text != null) View.VISIBLE else View.GONE
    }

    abstract fun initDialog(recyclerView: RecyclerView)
}
