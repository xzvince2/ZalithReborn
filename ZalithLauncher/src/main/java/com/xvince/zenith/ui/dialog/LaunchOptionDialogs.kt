package com.xvince.zenith.ui.dialog

import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Context
import android.content.res.ColorStateList
import android.view.inputmethod.EditorInfo
import android.widget.ImageButton
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.xvince.zenith.R
import com.xvince.zenith.feature.version.EnvironmentTable
import com.xvince.zenith.feature.version.GarbageCollector
import com.xvince.zenith.task.TaskExecutors
import net.kdt.pojavlaunch.multirt.Runtime
import kotlin.concurrent.thread

object LaunchOptionDialogs {
    private fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    fun environment(context: Context, current: String, onSave: (String) -> Unit) {
        val builder = MaterialAlertDialogBuilder(context)
        //Views made with the dialog's context pick up its Material 3 colors
        val themed = builder.context
        val rows = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
        fun addRow(name: String, value: String) {
            val row = LinearLayout(themed).apply { gravity = Gravity.CENTER_VERTICAL }
            fun field(text: String, hintId: Int, weight: Float) {
                val box = TextInputLayout(themed, null, com.google.android.material.R.attr.textInputOutlinedStyle)
                box.hint = themed.getString(hintId)
                box.addView(TextInputEditText(box.context).apply {
                    setText(text)
                    textSize = 13f
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    //The full screen editor would hide the dialog in landscape
                    imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
                })
                row.addView(box, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
                    marginEnd = themed.dp(8)
                })
            }
            field(name, R.string.env_name, 1f)
            field(value, R.string.env_value, 1.3f)
            row.addView(ImageButton(themed).apply {
                setImageResource(R.drawable.ic_menu_delete_forever)
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(themed, R.color.black_or_white))
                background = null
                contentDescription = themed.getString(R.string.generic_delete)
                setOnClickListener { rows.removeView(row) }
            }, LinearLayout.LayoutParams(themed.dp(40), themed.dp(40)))
            rows.addView(row)
        }
        EnvironmentTable.parse(current).forEach { (name, value) -> addRow(name, value) }

        val content = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(themed.dp(16), themed.dp(8), themed.dp(16), 0)
            addView(rows)
            addView(MaterialButton(themed, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                setText(R.string.env_add)
                setOnClickListener { addRow("", "") }
            })
        }
        val dialog = builder
            .setTitle(R.string.setting_env_title)
            .setView(ScrollView(themed).apply { addView(content) })
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.show()
        //With no rows yet the dialog sees no text field and would block the keyboard for rows added later
        dialog.window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        //Room for two text fields side by side
        dialog.window?.setLayout((context.resources.displayMetrics.widthPixels * 0.8f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
        //Set after showing, so a bad name keeps the dialog open
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val table = LinkedHashMap<String, String>()
            for (i in 0 until rows.childCount) {
                val row = rows.getChildAt(i) as LinearLayout
                val name = (row.getChildAt(0) as TextInputLayout).editText?.text?.toString().orEmpty().trim()
                val value = (row.getChildAt(1) as TextInputLayout).editText?.text?.toString().orEmpty()
                if (name.isEmpty() && value.isEmpty()) continue
                if (!EnvironmentTable.isValidName(name)) {
                    Toast.makeText(context, context.getString(R.string.env_bad_name, name), Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                table[name] = value
            }
            onSave(EnvironmentTable.format(table))
            dialog.dismiss()
        }
    }

    /**
     * @param runtimes the Java runtimes the game may launch with
     * @param allowFollow adds a "follow launcher setting" choice, saved as an empty string
     */
    fun garbageCollector(
        context: Context,
        runtimes: List<Runtime>,
        current: String,
        allowFollow: Boolean,
        onSelect: (String) -> Unit
    ) {
        thread {
            val found = runtimes.filter { it.versionString != null }
                .associateWith { GarbageCollector.availableIn(it) }
            TaskExecutors.runInUIThread {
                val ids = ArrayList<String>()
                val labels = ArrayList<String>()
                fun add(id: String, label: String) {
                    ids.add(id)
                    labels.add(label)
                }
                if (allowFollow) add("", context.getString(R.string.generic_default))
                GarbageCollector.entries.forEach { collector ->
                    val versions = found.filter { collector in it.value }.keys
                        .map { it.javaVersion }.distinct().sorted()
                    if (collector == GarbageCollector.DEFAULT) {
                        add(collector.id, context.getString(collector.title))
                    } else if (versions.isNotEmpty()) {
                        add(collector.id, "${context.getString(collector.title)}  (Java ${versions.joinToString()})")
                    }
                }
                //The same list dialog the other settings use
                MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.setting_gc_title)
                    .setSingleChoiceItems(labels.toTypedArray(), ids.indexOf(current)) { dialog, which ->
                        onSelect(ids[which])
                        dialog.dismiss()
                    }
                    .setPositiveButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }
}
