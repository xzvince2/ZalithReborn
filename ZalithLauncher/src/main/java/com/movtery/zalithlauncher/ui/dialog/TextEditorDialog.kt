package com.movtery.zalithlauncher.ui.dialog

import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import androidx.core.view.ViewCompat
import android.view.Window
import android.os.Build
import com.google.android.material.button.MaterialButton
import android.widget.FrameLayout
import android.graphics.drawable.GradientDrawable
import android.content.res.ColorStateList
import android.app.Dialog
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import io.github.rosemoe.sora.event.PublishSearchResultEvent
import io.github.rosemoe.sora.widget.EditorSearcher
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.movtery.zalithlauncher.R
import io.github.rosemoe.sora.widget.CodeEditor
import java.io.File

/**
 * Editor for config files, backed by sora-editor
 */
class TextEditorDialog(context: Context, private val file: File) : Dialog(context, R.style.CustomDialogStyle) {
    private lateinit var editor: CodeEditor
    private var savedText = ""
    private lateinit var root: LinearLayout
    private lateinit var editorCard: FrameLayout
    private lateinit var toolbar: LinearLayout
    private lateinit var searchBar: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var matches: TextView
    private lateinit var fileName: TextView
    private lateinit var themeButton: Button
    private val preferences = context.getSharedPreferences("text_editor", Context.MODE_PRIVATE)
    private var dark = true
    private var query = ""
    private var jumpPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        savedText = runCatching { file.readText() }.getOrElse { e ->
            Toast.makeText(context, e.toString(), Toast.LENGTH_LONG).show()
            dismiss()
            return
        }

        editor = CodeEditor(context).apply {
            typefaceText = Typeface.MONOSPACE
            setTextSize(14f)
        }
        val extension = file.extension.lowercase()
        // Logs and plain text would only be coloured at random
        if (extension != "txt" && extension != "log") editor.setEditorLanguage(ConfigLanguage(extension))
        editor.setText(savedText)

        fileName = TextView(context).apply {
            text = file.name
            setSingleLine()
            setPadding(24, 0, 24, 0)
        }
        toolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(fileName, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addButton(R.string.file_editor_search) { toggleSearch() }
            addButton(R.string.file_editor_go_to_line) { goToLine() }
            themeButton = addButton(R.string.file_editor_light) { applyTheme(!dark) }
            addButton(R.string.file_editor_undo) { editor.undo() }
            addButton(R.string.file_editor_redo) { editor.redo() }
            addButton(R.string.file_editor_save) { save() }
            addButton(R.string.generic_close) { close() }
        }

        searchInput = EditText(context).apply {
            setHint(R.string.file_editor_search)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setOnEditorActionListener { _, _, _ -> find(true); true }
        }
        matches = TextView(context).apply { setPadding(16, 0, 16, 0) }
        searchBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            addView(searchInput, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(matches)
            addButton(R.string.file_editor_previous) { find(false) }
            addButton(R.string.file_editor_next) { find(true) }
            addButton(R.string.generic_close) { toggleSearch() }
        }
        // Results arrive a moment after searching
        editor.subscribeEvent(PublishSearchResultEvent::class.java) { _, _ ->
            editor.post {
                if (query.isEmpty()) return@post
                matches.text = editor.searcher.matchedPositionCount.toString()
                if (jumpPending && editor.searcher.matchedPositionCount > 0) {
                    jumpPending = false
                    editor.searcher.gotoNext()
                }
            }
        }

        editorCard = FrameLayout(context).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            clipToOutline = true
            addView(editor, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }

        root = LinearLayout(context).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            orientation = LinearLayout.VERTICAL
            addView(toolbar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(searchBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(editorCard, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(6) })
        }
        setContentView(root)
        applyTheme(preferences.getBoolean(KEY_DARK, true))

        window?.let { fillScreen(it) }
        setCancelable(false)
        setOnDismissListener { editor.release() }
    }

    /** Covers the whole display, including the status bar, navigation bar and cutout */
    private fun fillScreen(window: Window) {
        window.setBackgroundDrawable(null)
        window.decorView.setPadding(0, 0, 0, 0)
        window.setLayout(MATCH_PARENT, MATCH_PARENT)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        // Keep the buttons clear of the cutout, and the text above the keyboard
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(
                dp(8) + cutout.left, dp(8) + cutout.top,
                dp(8) + cutout.right, dp(8) + maxOf(cutout.bottom, keyboard.bottom)
            )
            insets
        }
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun LinearLayout.addButton(textId: Int, onClick: () -> Unit): Button {
        val button = MaterialButton(context).apply {
            setText(textId)
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            insetTop = 0
            insetBottom = 0
            setPadding(dp(14), 0, dp(14), 0)
            setOnClickListener { onClick() }
        }
        addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, dp(40)).apply { marginStart = dp(4) })
        return button
    }

    private fun applyTheme(useDark: Boolean) {
        dark = useDark
        preferences.edit().putBoolean(KEY_DARK, useDark).apply()

        val background = color(useDark, 0xff16181d, 0xffeef0f6)
        val surface = color(useDark, 0xff1e2128, 0xffffffff)
        val tonal = color(useDark, 0xff323845, 0xffdde3f2)
        val foreground = color(useDark, 0xffe6e8ee, 0xff1a1c22)

        editor.colorScheme = (if (useDark) SchemeDarcula() else EditorColorScheme()).apply {
            setColor(EditorColorScheme.WHOLE_BACKGROUND, surface)
            setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, surface)
            setColor(EditorColorScheme.TEXT_NORMAL, foreground)
            // Keys, strings, constants and punctuation each get their own colour
            setColor(EditorColorScheme.ATTRIBUTE_NAME, color(useDark, 0xffff7a85, 0xffc4183c))
            setColor(EditorColorScheme.LITERAL, color(useDark, 0xff98e06f, 0xff1b7f2a))
            setColor(EditorColorScheme.KEYWORD, color(useDark, 0xffffb454, 0xffb35c00))
            setColor(EditorColorScheme.FUNCTION_NAME, color(useDark, 0xff61c8ff, 0xff0b5fd0))
            setColor(EditorColorScheme.COMMENT, color(useDark, 0xff7f8796, 0xff6b7280))
            setColor(EditorColorScheme.OPERATOR, color(useDark, 0xffd18cff, 0xff7b2cbf))
        }

        root.setBackgroundColor(background)
        editorCard.background = rounded(surface, 24)
        listOf(toolbar, searchBar).forEach { bar ->
            bar.background = rounded(background, 28)
            for (index in 0 until bar.childCount) {
                val child = bar.getChildAt(index)
                if (child is MaterialButton) {
                    child.backgroundTintList = ColorStateList.valueOf(tonal)
                    child.setTextColor(foreground)
                } else (child as? TextView)?.setTextColor(foreground)
            }
        }
        searchInput.setHintTextColor(color(useDark, 0xff909090, 0xff707070))
        themeButton.setText(if (useDark) R.string.file_editor_light else R.string.file_editor_dark)
    }

    private fun color(dark: Boolean, darkColor: Long, lightColor: Long) =
        (if (dark) darkColor else lightColor).toInt()

    private fun toggleSearch() {
        if (searchBar.visibility == View.VISIBLE) {
            searchBar.visibility = View.GONE
            query = ""
            editor.searcher.stopSearch()
        } else {
            searchBar.visibility = View.VISIBLE
            searchInput.requestFocus()
        }
    }

    private fun find(forward: Boolean) {
        val wanted = searchInput.text.toString()
        if (wanted.isEmpty()) return
        if (wanted != query) {
            query = wanted
            jumpPending = true
            matches.text = ""
            editor.searcher.search(wanted, EditorSearcher.SearchOptions(true, false))
            return
        }
        runCatching {
            if (forward) editor.searcher.gotoNext() else editor.searcher.gotoPrevious()
        }
    }

    private fun goToLine() {
        val lines = editor.text.lineCount
        EditTextDialog.Builder(context)
            .setTitle(R.string.file_editor_go_to_line)
            .setHintText("1 - $lines")
            .setInputType(InputType.TYPE_CLASS_NUMBER)
            .setConfirmListener { input, _ ->
                val line = input.text.toString().toIntOrNull()
                if (line != null) editor.jumpToLine(line.coerceIn(1, lines) - 1)
                line != null
            }
            .showDialog()
    }

    private fun save() {
        val text = editor.text.toString()
        runCatching { file.writeText(text) }
            .onSuccess {
                savedText = text
                Toast.makeText(context, R.string.file_editor_saved, Toast.LENGTH_SHORT).show()
            }
            .onFailure { e -> Toast.makeText(context, e.toString(), Toast.LENGTH_LONG).show() }
    }

    private fun close() {
        if (editor.text.toString() == savedText) {
            dismiss()
            return
        }
        TipDialog.Builder(context)
            .setTitle(R.string.generic_close)
            .setMessage(R.string.file_editor_discard)
            .setConfirmClickListener { dismiss() }
            .showDialog()
    }

    companion object {
        private const val KEY_DARK = "dark"
        private const val MAX_SIZE = 2L * 1024 * 1024
        private val EXTENSIONS = setOf("json", "json5", "toml", "mcmeta", "txt", "cfg", "conf", "properties", "yml", "yaml", "ini", "log")

        fun canEdit(file: File) = file.isFile && file.extension.lowercase() in EXTENSIONS && file.length() <= MAX_SIZE
    }
}
