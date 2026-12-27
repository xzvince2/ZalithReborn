package com.movtery.zalithlauncher.terracotta

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import net.burningtnt.terracotta.TerracottaAndroidAPI
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

/** Multiplayer through [Terracotta](https://github.com/burningtnt/Terracotta), ported from Zalith Launcher 2 */
object Terracotta {
    private const val TAG = "Terracotta"
    private const val NODE_LIST_URL = "https://terracotta.glavo.site/nodes"

    class Profile(
        val name: String?,
        val vendor: String?,
        val kind: String?
    )

    class State(
        val index: Int = -1,
        val state: String = "",
        /** Invite code of a hosted room */
        val room: String? = null,
        /** Server address for a guest */
        val url: String? = null,
        val profiles: List<Profile>? = null,
        @SerializedName("type") val errorType: Int = 0
    )

    private class Node(val url: String?, val region: String?)

    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var initialized = false

    @Volatile
    private var nodes: List<String>? = null

    @Volatile
    var state = State()
        private set

    /** Called on the main thread whenever the state changes */
    var listener: ((State) -> Unit)? = null

    fun isStarted() = initialized

    /**
     * Starts the native backend once per process
     * @param onVpnRequest called from a native thread when a VPN tunnel is needed
     */
    @Synchronized
    fun initialize(context: Context, onVpnRequest: Runnable) {
        if (initialized) return
        TerracottaAndroidAPI.initialize(context.applicationContext) { onVpnRequest.run() }
        TerracottaAndroidAPI.setWaiting()
        initialized = true

        val gson = Gson()
        thread(name = "TerracottaState", isDaemon = true) {
            while (true) {
                runCatching {
                    val json = gson.fromJson(TerracottaAndroidAPI.getState(), JsonObject::class.java)
                    val next = gson.fromJson(json, State::class.java)
                    if (next.index > state.index) {
                        state = next
                        main.post { listener?.invoke(next) }
                    }
                }.onFailure { Log.w(TAG, "Failed to read the state", it) }
                Thread.sleep(200)
            }
        }
    }

    fun setWaiting() {
        if (initialized) TerracottaAndroidAPI.setWaiting()
    }

    /** Hosts the world that gets opened to LAN */
    fun host(player: String?) {
        thread {
            val extra = fetchNodes()
            TerracottaAndroidAPI.setScanning(null, player, extra)
        }
    }

    /** @return false if the invite code is not valid */
    fun join(code: String, player: String?): Boolean {
        if (!initialized || TerracottaAndroidAPI.parseRoomCode(code) == null) return false
        thread {
            val extra = fetchNodes()
            TerracottaAndroidAPI.setGuesting(code, player, extra)
        }
        return true
    }

    /** Extra public relay nodes, the same list Zalith Launcher 2 uses */
    private fun fetchNodes(): List<String> {
        nodes?.let { return it }
        val china = Locale.getDefault().country.equals("CN", true)
        return runCatching {
            val connection = URL(NODE_LIST_URL).openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            Gson().fromJson(text, Array<Node>::class.java)
                .filter { it.region.isNullOrBlank() || (china && it.region.equals("CN", true)) }
                .mapNotNull { it.url }
                .also { nodes = it }
        }.getOrElse {
            Log.w(TAG, "Failed to fetch the node list", it)
            emptyList()
        }
    }
}
