package com.movtery.zalithlauncher.feature

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.unit.StringSettingUnit
import com.movtery.zalithlauncher.utils.path.PathManager
import java.io.File

/**
 * The cursor types Minecraft asks for (1.21.11+), each with its own optional custom image.
 * [hotX] and [hotY] are the click point, as a fraction of the image size.
 */
enum class CursorShape(
    key: String,
    val nameRes: Int,
    private val iconRes: Int,
    val hotX: Float,
    val hotY: Float
) {
    ARROW("", R.string.cursor_arrow, R.drawable.ic_mouse_pointer, 0f, 0f),
    IBEAM("_ibeam", R.string.cursor_ibeam, R.drawable.ic_cursor_ibeam, 0.5f, 0.5f),
    CROSSHAIR("_crosshair", R.string.cursor_crosshair, R.drawable.ic_cursor_crosshair, 0.5f, 0.5f),
    HAND("_hand", R.string.cursor_hand, R.drawable.ic_cursor_hand, 0.4f, 0.1f),
    RESIZE_EW("_resize_ew", R.string.cursor_resize_ew, R.drawable.ic_cursor_resize_ew, 0.5f, 0.5f),
    RESIZE_NS("_resize_ns", R.string.cursor_resize_ns, R.drawable.ic_cursor_resize_ns, 0.5f, 0.5f),
    RESIZE_ALL("_resize_all", R.string.cursor_resize_all, R.drawable.ic_cursor_resize_all, 0.5f, 0.5f),
    NOT_ALLOWED("_not_allowed", R.string.cursor_not_allowed, R.drawable.ic_cursor_not_allowed, 0.5f, 0.5f);

    val setting = StringSettingUnit("custom_mouse$key", "")

    fun customFile(): File? = setting.getValue().takeIf { it.isNotEmpty() }
        ?.let { File(PathManager.DIR_CUSTOM_MOUSE, it) }
        ?.takeIf { it.exists() }

    fun defaultDrawable(context: Context): Drawable = ContextCompat.getDrawable(context, iconRes)!!

    fun drawable(context: Context): Drawable =
        customFile()?.let { Drawable.createFromPath(it.absolutePath) } ?: defaultDrawable(context)

    companion object {
        @JvmStatic
        fun fromGlfw(shape: Int): CursorShape = when (shape) {
            0x36002 -> IBEAM
            0x36003 -> CROSSHAIR
            0x36004 -> HAND
            0x36005 -> RESIZE_EW
            0x36006 -> RESIZE_NS
            0x36007, 0x36008, 0x36009 -> RESIZE_ALL
            0x3600A -> NOT_ALLOWED
            else -> ARROW
        }
    }
}
