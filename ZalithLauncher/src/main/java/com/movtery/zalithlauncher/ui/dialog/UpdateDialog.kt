package com.movtery.zalithlauncher.ui.dialog

import android.webkit.WebViewClient
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.graphics.Color
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.Window
import android.widget.Toast
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.databinding.DialogUpdateBinding
import com.movtery.zalithlauncher.feature.update.LauncherVersion
import com.movtery.zalithlauncher.feature.update.UpdateLauncher
import com.movtery.zalithlauncher.setting.AllSettings.Companion.ignoreUpdate
import com.movtery.zalithlauncher.task.TaskExecutors.Companion.runInUIThread
import com.movtery.zalithlauncher.ui.dialog.DraggableDialog.DialogInitializationListener
import com.movtery.zalithlauncher.utils.ZHTools
import com.movtery.zalithlauncher.utils.file.FileTools.Companion.formatFileSize
import com.movtery.zalithlauncher.utils.stringutils.StringUtils

class UpdateDialog(context: Context, private val launcherVersion: LauncherVersion) :
    FullScreenDialog(context), DialogInitializationListener {
    private val binding = DialogUpdateBinding.inflate(
        layoutInflater
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        this.setCancelable(false)
        this.setContentView(binding.root)

        init()
        DraggableDialog.initDialog(this)
    }

    private fun init() {
        binding.apply {
            versionName.text = StringUtils.insertSpace(context.getString(R.string.update_dialog_version), launcherVersion.versionName)
            updateTime.text = StringUtils.insertSpace(context.getString(R.string.update_dialog_time), StringUtils.formattingTime(launcherVersion.publishedAt))
            fileSize.text = StringUtils.insertSpace(context.getString(R.string.update_dialog_file_size), formatFileSize(launcherVersion.fileSize))
            versionType.text = StringUtils.insertSpace(context.getString(R.string.about_version_status), getVersionType())

            description.settings.javaScriptEnabled = false
            description.setBackgroundColor(Color.TRANSPARENT)
            //Links in the notes are not followed
            description.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            }
            description.loadDataWithBaseURL(null, notesPage(), "text/html", "UTF-8", null)

            updateButton.setOnClickListener {
                dismiss()
                runInUIThread {
                    Toast.makeText(context, context.getString(R.string.update_downloading_tip, "Github Release"), Toast.LENGTH_SHORT).show()
                }
                val updateLauncher = UpdateLauncher(context, launcherVersion)
                updateLauncher.start()
            }
            cancelButton.setOnClickListener { dismiss() }
            ignoreButton.setOnClickListener {
                ignoreUpdate.put(launcherVersion.versionName).save()
                dismiss()
            }
        }
    }

    /** The release notes as a page in the launcher's theme, with images and videos */
    private fun notesPage(): String {
        //GitHub shows a video link standing on its own line as a player, do the same
        val notes = VIDEO_LINE.replace(launcherVersion.notes) {
            "<video controls preload=\"metadata\" src=\"${it.groupValues[1]}\"></video>"
        }
        val text = if (ZHTools.isDarkMode(context)) "#E3E3E3" else "#1B1B1B"
        return "<html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><style>" +
                "body { background: transparent; color: $text; font-size: 14px; margin: 4px; word-wrap: break-word; }" +
                "img, video { max-width: 100%; height: auto; border-radius: 12px; }" +
                "video { width: 100%; }" +
                "a { color: $text; }" +
                "pre { white-space: pre-wrap; }" +
                "</style></head><body>" + StringUtils.markdownToHtml(notes) + "</body></html>"
    }

    private fun getVersionType(): String {
        return context.getString(if (launcherVersion.isPreRelease) R.string.generic_pre_release else R.string.generic_release)
    }

    override fun onInit(): Window? {
        return window
    }

    private companion object {
        val VIDEO_LINE = Regex(
            """^[ \t]*(https://github\.com/user-attachments/assets/[\w-]+|https://\S+\.(?:mp4|webm))[ \t]*\r?$""",
            RegexOption.MULTILINE
        )
    }
}
