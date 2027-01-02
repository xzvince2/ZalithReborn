package com.xvince.zenith.feature.version

import androidx.annotation.StringRes
import com.xvince.zenith.R
import net.kdt.pojavlaunch.multirt.MultiRTUtils
import net.kdt.pojavlaunch.multirt.Runtime
import java.io.File

/** The garbage collectors the player can choose, offered only when a Java runtime really has them */
enum class GarbageCollector(val id: String, @StringRes val title: Int) {
    DEFAULT("default", R.string.gc_default),
    G1("g1", R.string.gc_g1),
    SHENANDOAH("shenandoah", R.string.gc_shenandoah),
    ZGC("zgc", R.string.gc_zgc),
    ZGC_GENERATIONAL("zgc_generational", R.string.gc_zgc_generational);

    fun args(javaVersion: Int): List<String> {
        //Shenandoah and ZGC were experimental before Java 15
        val unlock = if (javaVersion < 15) listOf("-XX:+UnlockExperimentalVMOptions") else emptyList()
        //Java 21 to 23 have both kinds of ZGC and pick with this flag
        fun generational(on: Boolean) =
            if (javaVersion in 21..23) listOf("-XX:${if (on) "+" else "-"}ZGenerational") else emptyList()
        return when (this) {
            DEFAULT -> emptyList()
            G1 -> listOf("-XX:+UseG1GC")
            SHENANDOAH -> unlock + "-XX:+UseShenandoahGC"
            ZGC -> unlock + "-XX:+UseZGC" + generational(false)
            ZGC_GENERATIONAL -> listOf("-XX:+UseZGC") + generational(true)
        }
    }

    companion object {
        @JvmStatic
        fun fromId(id: String?): GarbageCollector = entries.find { it.id == id } ?: DEFAULT

        private val cache = HashMap<String, Set<GarbageCollector>>()

        /**
         * A collector that was left out of a Java build has no flags in its libjvm.so,
         * so the names of its own flags are looked for there
         */
        @Synchronized
        fun availableIn(runtime: Runtime): Set<GarbageCollector> {
            val libjvm = File(MultiRTUtils.getRuntimeHome(runtime.name).absolutePath)
                .walkTopDown().maxDepth(5).find { it.name == "libjvm.so" } ?: return setOf(DEFAULT)
            return cache.getOrPut("${libjvm.absolutePath}:${libjvm.length()}") {
                val found = findMarkers(libjvm, listOf(
                    "G1NewSizePercent", "ShenandoahGCHeuristics", "ZUncommitDelay", "ZYoungCompactionLimit"
                ))
                buildSet {
                    add(DEFAULT)
                    if ("G1NewSizePercent" in found) add(G1)
                    if ("ShenandoahGCHeuristics" in found) add(SHENANDOAH)
                    //Java 24 dropped the old kind
                    if ("ZUncommitDelay" in found && runtime.javaVersion < 24) add(ZGC)
                    if ("ZYoungCompactionLimit" in found && runtime.javaVersion >= 21) add(ZGC_GENERATIONAL)
                }
            }
        }

        private fun findMarkers(file: File, markers: List<String>): Set<String> = runCatching {
            val found = HashSet<String>()
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 20)
                var tail = ""
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    val text = tail + String(buffer, 0, read, Charsets.ISO_8859_1)
                    markers.forEach { if (it in text) found.add(it) }
                    tail = text.takeLast(64)
                }
            }
            found
        }.getOrDefault(emptySet())
    }
}
