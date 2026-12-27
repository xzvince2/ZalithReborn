package com.movtery.zalithlauncher.ui.dialog

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.movtery.zalithlauncher.R
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper
import net.kdt.pojavlaunch.progresskeeper.TaskCancel

/** Shows every running task. It can be hidden and brought back while the tasks run. */
class TaskProgressDialog(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var dialog: AlertDialog? = null
    private var list: LinearLayout? = null

    private val refresh = object : Runnable {
        override fun run() {
            val rows = list ?: return
            val states = ProgressKeeper.snapshot()
            if (states.isEmpty()) {
                dismiss()
                return
            }
            while (rows.childCount > states.size) rows.removeViewAt(rows.childCount - 1)
            while (rows.childCount < states.size) {
                LayoutInflater.from(rows.context).inflate(R.layout.item_task_progress, rows, true)
            }
            states.values.forEachIndexed { index, state ->
                val row = rows.getChildAt(index)
                row.findViewById<TextView>(R.id.task_text).text = state.getText(context)
                val bar = row.findViewById<LinearProgressIndicator>(R.id.task_bar)
                val progress = state.progress
                if ((progress <= 0) != bar.isIndeterminate) {
                    // The mode can only change while the bar is hidden
                    bar.visibility = View.INVISIBLE
                    bar.isIndeterminate = progress <= 0
                    bar.visibility = View.VISIBLE
                }
                if (progress > 0) bar.setProgressCompat(progress.coerceAtMost(100), true)
            }
            handler.postDelayed(this, 250)
        }
    }

    fun show() {
        if (dialog?.isShowing == true || !ProgressKeeper.hasOngoingTasks()) return
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_task_progress, null)
        list = view.findViewById(R.id.task_list)
        dialog = MaterialAlertDialogBuilder(context)
            .setView(view)
            .setPositiveButton(R.string.task_hide, null)
            .setNegativeButton(android.R.string.cancel) { _, _ -> TaskCancel.request() }
            .show()
        handler.post(refresh)
    }

    fun dismiss() {
        handler.removeCallbacks(refresh)
        list = null
        runCatching { dialog?.dismiss() }
        dialog = null
    }
}
