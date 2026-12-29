package com.xvince.zenith.feature.backup

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.xvince.zenith.utils.path.PathManager
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup files are zips: a manifest first, then entries under "home/" (the game folder)
 * and "files/" or "data/" (the app's private folders)
 */
object BackupManager {
    private const val MANIFEST = "zenith-backup.json"
    private val GAME_FILES = listOf("home/.minecraft/libraries", "home/.minecraft/assets")

    enum class Category { SETTINGS, CONTROLS, INSTANCES, GAME_FILES, ACCOUNTS }

    private fun roots() = mapOf(
        "home" to File(PathManager.DIR_GAME_HOME),
        "files" to PathManager.DIR_FILE,
        "data" to File(PathManager.DIR_DATA)
    )

    private fun entriesOf(category: Category): List<String> = when (category) {
        Category.SETTINGS -> listOf("files/launcher_settings.json", "data/profile_path.json", "home/mouse", "home/background")
        Category.CONTROLS -> listOf("home/controlmap")
        Category.INSTANCES -> listOf("home/.minecraft")
        Category.GAME_FILES -> GAME_FILES
        Category.ACCOUNTS -> listOf("files/accounts", "files/user_skin")
    }

    private fun resolve(name: String): File? {
        val root = roots()[name.substringBefore('/')] ?: return null
        return File(root, name.substringAfter('/'))
    }

    private fun String.isUnder(path: String) = this == path || startsWith("$path/")

    fun export(categories: Set<Category>, output: OutputStream) {
        ZipOutputStream(output.buffered()).use { zip ->
            val manifest = JsonObject().apply {
                addProperty("version", 1)
                addProperty("gameHome", PathManager.DIR_GAME_HOME)
                addProperty("filesDir", PathManager.DIR_FILE.absolutePath)
            }
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest.toString().toByteArray())
            zip.closeEntry()

            fun add(file: File, name: String) {
                //Libraries and assets have their own choice
                if (Category.GAME_FILES !in categories && GAME_FILES.any { name.isUnder(it) }) return
                if (file.isDirectory) {
                    file.listFiles()?.forEach { add(it, "$name/${it.name}") }
                } else if (file.isFile && file.canRead()) {
                    zip.putNextEntry(ZipEntry(name))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            //Game files are inside the instances folder, don't add them twice
            val names = categories.flatMap { entriesOf(it) }.filterNot {
                Category.INSTANCES in categories && it in GAME_FILES
            }
            names.forEach { name -> resolve(name)?.let { add(it, name) } }
        }
    }

    /** Restores every file in the backup, overwriting files with the same name */
    fun restore(input: InputStream) {
        ZipInputStream(input.buffered()).use { zip ->
            require(zip.nextEntry?.name == MANIFEST) { "This is not a Zenith Launcher backup" }
            val manifest = JsonParser.parseString(zip.readBytes().decodeToString()).asJsonObject
            val allowed = Category.entries.flatMap { entriesOf(it) }
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory) {
                    //Only the places a backup writes to
                    require(".." !in name.split('/') && allowed.any { name.isUnder(it) }) { "Unexpected file in backup: $name" }
                    val target = resolve(name)!!
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                }
                entry = zip.nextEntry
            }
            //Saved paths point at the old folders if the package name changed
            listOfNotNull(resolve("files/launcher_settings.json"), resolve("data/profile_path.json"))
                .filter { it.isFile }
                .forEach { file ->
                    file.writeText(
                        file.readText()
                            .replace(manifest["gameHome"].asString, PathManager.DIR_GAME_HOME)
                            .replace(manifest["filesDir"].asString, PathManager.DIR_FILE.absolutePath)
                    )
                }
        }
    }
}
