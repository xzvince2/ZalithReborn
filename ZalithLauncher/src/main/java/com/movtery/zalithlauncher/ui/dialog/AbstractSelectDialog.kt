package com.movtery.zalithlauncher.ui.dialog

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.movtery.zalithlauncher.R
import androidx.recyclerview.widget.RecyclerView
import com.movtery.zalithlauncher.databinding.DialogSelectItemBinding
import com.movtery.zalithlauncher.ui.layout.SegmentedCards

abstract class AbstractSelectDialog(context: Context) : FullScreenDialog(context) {
    protected val binding = DialogSelectItemBinding.inflate(layoutInflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        binding.closeButton.setOnClickListener { this.dismiss() }
        //Rows are grouped cards, so they look tappable
        binding.recyclerView.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = styleRow(view)
            override fun onChildViewDetachedFromWindow(view: View) {}
        })
        initDialog(binding.recyclerView)
    }

    protected open fun styleRow(view: View) {
        val count = binding.recyclerView.adapter?.itemCount ?: 1
        SegmentedCards.apply(view, binding.recyclerView.getChildAdapterPosition(view).coerceAtLeast(0), count)
        //Tall rows with large text
        view.findViewById<TextView>(R.id.name)?.let { name ->
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, context.resources.getDimension(R.dimen._13ssp))
            view.layoutParams = view.layoutParams.apply { height = context.resources.getDimensionPixelSize(R.dimen._50sdp) }
        }
        //Plain choices have no icon, don't leave a gap for one
        view.findViewById<ImageView>(R.id.image)?.takeIf { it.drawable == null }?.let { image ->
            image.layoutParams = image.layoutParams.apply { width = 0 }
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
