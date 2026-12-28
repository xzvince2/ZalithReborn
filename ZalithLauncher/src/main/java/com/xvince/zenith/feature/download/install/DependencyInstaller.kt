package com.xvince.zenith.feature.download.install

import android.content.Context
import android.widget.Toast
import com.xvince.zenith.feature.download.enums.Classify
import com.xvince.zenith.feature.download.enums.DependencyType
import com.xvince.zenith.feature.download.enums.VersionType
import com.xvince.zenith.feature.download.item.DependenciesInfoItem
import com.xvince.zenith.feature.download.item.ModVersionItem
import com.xvince.zenith.feature.download.platform.AbstractPlatformHelper
import com.xvince.zenith.feature.log.Logging
import com.xvince.zenith.feature.version.VersionsManager
import com.xvince.zenith.task.Task
import com.xvince.zenith.task.TaskExecutors
import java.io.File

/**
 * Downloads the dependencies ticked in the dependency dialog, plus whatever those require
 */
object DependencyInstaller {
    @JvmStatic
    fun install(context: Context, helper: AbstractPlatformHelper, parent: ModVersionItem, selected: List<DependenciesInfoItem>) {
        if (selected.isEmpty()) return

        Task.runTask {
            val current = VersionsManager.getCurrentVersion()?.getVersionInfo()
            val mcVersions = current?.minecraftVersion
                ?.takeIf { it in parent.mcVersions }
                ?.let { listOf(it) }
                ?: parent.mcVersions
            val currentLoaders = current?.loaderInfo?.map { it.name.lowercase() } ?: emptyList()
            val loaders = parent.modloaders.filter { it.loaderName.lowercase() in currentLoaders }
                .ifEmpty { parent.modloaders }

            val modsDir = AbstractPlatformHelper.getModsPath()
            val queue = ArrayDeque(selected)
            val visited = hashSetOf(parent.projectId)
            val failed = mutableListOf<String>()
            val installedMods = InstalledFiles.installedKeys(Classify.MOD)

            while (queue.isNotEmpty()) {
                val dependency = queue.removeFirst()
                if (!visited.add(dependency.projectId)) continue
                //Required by a dependency, but already there in some version
                if (dependency !in selected && InstalledFiles.isProjectInstalled(dependency, installedMods)) continue

                runCatching {
                    val best = helper.getVersions(dependency, false)
                        ?.filterIsInstance<ModVersionItem>()
                        ?.filter { version ->
                            version.mcVersions.any { it in mcVersions } &&
                                    (loaders.isEmpty() || version.modloaders.isEmpty() || version.modloaders.any { it in loaders })
                        }
                        ?.sortedWith(
                            compareByDescending<ModVersionItem> { it.versionType == VersionType.RELEASE }
                                .thenByDescending { it.uploadDate }
                        )
                        ?.firstOrNull() ?: error("No compatible version")

                    queue.addAll(best.dependencies.filter { it.dependencyType == DependencyType.REQUIRED })

                    val target = File(modsDir, File(best.fileName).name)
                    if (InstalledFiles.find(modsDir, best.fileName) == null) {
                        InstalledFiles.record(dependency, target.name)
                        helper.installMod(dependency, best, target, target.absolutePath)
                    }
                }.onFailure { e ->
                    Logging.e("DependencyInstaller", "Failed to install ${dependency.title}", e)
                    failed.add(dependency.title)
                }
            }

            if (failed.isNotEmpty()) {
                TaskExecutors.runInUIThread {
                    Toast.makeText(context, "No compatible version: ${failed.joinToString()}", Toast.LENGTH_LONG).show()
                }
            }
        }.onThrowable { e ->
            Logging.e("DependencyInstaller", "Failed to install dependencies", e)
        }.execute()
    }
}
