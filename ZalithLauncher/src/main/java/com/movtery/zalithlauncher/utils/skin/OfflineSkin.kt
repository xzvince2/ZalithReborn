package com.movtery.zalithlauncher.utils.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.movtery.zalithlauncher.utils.path.PathManager
import net.kdt.pojavlaunch.value.MinecraftAccount
import java.io.File
import java.util.UUID

/** Skin and cape files of an account; offline accounts import their own */
object OfflineSkin {
    @JvmStatic
    fun skinFile(account: MinecraftAccount) = File(PathManager.DIR_USER_SKIN, "${account.uniqueUUID}.png")

    @JvmStatic
    fun capeFile(account: MinecraftAccount) = File(PathManager.DIR_USER_SKIN, "${account.uniqueUUID}.cape.png")

    fun loadSkin(context: Context, account: MinecraftAccount?): Bitmap =
        account?.let { load(skinFile(it)) }?.takeIf { isSkin(it) }
            ?: context.assets.open("steve.png").use { BitmapFactory.decodeStream(it) }

    fun loadCape(account: MinecraftAccount?): Bitmap? =
        account?.let { load(capeFile(it)) }?.takeIf { isCape(it) }

    private fun load(file: File): Bitmap? = if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null

    fun isSkin(bitmap: Bitmap) =
        bitmap.width % 64 == 0 && (bitmap.height == bitmap.width || bitmap.height * 2 == bitmap.width)

    fun isCape(bitmap: Bitmap) = bitmap.width % 64 == 0 && bitmap.height * 2 == bitmap.width

    /** Slim skins leave the last columns of the right arm empty */
    fun isSlim(skin: Bitmap): Boolean {
        if (skin.width != skin.height) return false
        val scale = skin.width / 64
        return skin.getPixel(54 * scale, 20 * scale) ushr 24 == 0
    }

    /** The UUID an offline server gives this name */
    fun offlineUuid(name: String): String =
        UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray()).toString().replace("-", "")
}
