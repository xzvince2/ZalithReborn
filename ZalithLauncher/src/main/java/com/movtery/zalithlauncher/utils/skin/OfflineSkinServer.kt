package com.movtery.zalithlauncher.utils.skin

import android.util.Base64
import com.movtery.zalithlauncher.feature.log.Logging
import net.kdt.pojavlaunch.value.MinecraftAccount
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import kotlin.concurrent.thread

/**
 * A tiny local Yggdrasil server, so authlib-injector can show an offline account's skin and cape in game.
 * It only listens on this device and lives as long as the game process.
 */
object OfflineSkinServer {
    private var server: ServerSocket? = null

    /** @return the address to give authlib-injector, or null if there is nothing to serve */
    fun start(account: MinecraftAccount): String? {
        val skin = OfflineSkin.skinFile(account).takeIf { it.exists() }
        val cape = OfflineSkin.capeFile(account).takeIf { it.exists() }
        if (skin == null && cape == null) return null

        return runCatching {
            server?.close()
            val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            server = socket
            val url = "http://127.0.0.1:${socket.localPort}"
            val handler = Handler(account, skin, cape, url)
            thread(isDaemon = true, name = "OfflineSkinServer") {
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: continue
                    thread(isDaemon = true) {
                        runCatching { client.use { handler.handle(it) } }
                            .onFailure { Logging.e("OfflineSkinServer", "Request failed", it) }
                    }
                }
            }
            url
        }.onFailure { Logging.e("OfflineSkinServer", "Could not start", it) }.getOrNull()
    }

    private class Handler(
        private val account: MinecraftAccount,
        skin: File?,
        cape: File?,
        private val url: String
    ) {
        private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        private val uuid = OfflineSkin.offlineUuid(account.username)
        private val textures = HashMap<String, ByteArray>()
        private val skinHash = skin?.let { add(it) }
        private val capeHash = cape?.let { add(it) }
        private val slim = skin?.let { android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
            ?.let { OfflineSkin.isSlim(it) } ?: false

        private fun add(file: File): String {
            val bytes = file.readBytes()
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            textures[hash] = bytes
            return hash
        }

        fun handle(socket: Socket) {
            socket.soTimeout = 10_000
            val input = socket.getInputStream().buffered()
            val request = readLine(input).split(" ")
            if (request.size < 2) return
            var length = 0
            while (true) {
                val header = readLine(input)
                if (header.isEmpty()) break
                if (header.startsWith("Content-Length:", true)) length = header.substringAfter(':').trim().toInt()
            }
            val body = ByteArray(length.coerceIn(0, 65536))
            var read = 0
            while (read < body.size) {
                val count = input.read(body, read, body.size - read)
                if (count < 0) break
                read += count
            }

            val path = request[1].substringBefore('?')
            var status = "200 OK"
            var type = "application/json; charset=utf-8"
            var response = ByteArray(0)
            when {
                path == "/" -> response = metadata()
                path.startsWith("/textures/") -> {
                    val texture = textures[path.substringAfterLast('/')]
                    if (texture != null) {
                        type = "image/png"
                        response = texture
                    } else status = "404 Not Found"
                }
                path.startsWith("/sessionserver/session/minecraft/profile/") -> {
                    val id = path.substringAfterLast('/').replace("-", "")
                    if (id == uuid || id == account.profileId.replace("-", "")) response = profile(id)
                    else status = "204 No Content"
                }
                path == "/api/profiles/minecraft" -> {
                    val names = JSONArray(String(body))
                    val found = JSONArray()
                    for (i in 0 until names.length()) {
                        if (names.optString(i).equals(account.username, true)) {
                            found.put(JSONObject().put("id", uuid).put("name", account.username))
                        }
                    }
                    response = found.toString().toByteArray()
                }
                path.startsWith("/sessionserver/session/minecraft/") -> status = "204 No Content"
                else -> status = "404 Not Found"
            }

            socket.getOutputStream().apply {
                write("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                write(response)
                flush()
            }
        }

        private fun readLine(input: InputStream): String {
            val line = StringBuilder()
            while (line.length < 8192) {
                val c = input.read()
                if (c < 0 || c == '\n'.code) break
                if (c != '\r'.code) line.append(c.toChar())
            }
            return line.toString()
        }

        private fun metadata(): ByteArray {
            val key = Base64.encodeToString(keys.public.encoded, Base64.NO_WRAP).chunked(64).joinToString("\n")
            return JSONObject()
                .put("meta", JSONObject().put("serverName", "Offline").put("implementationName", "offline").put("implementationVersion", "1"))
                .put("skinDomains", JSONArray().put("127.0.0.1"))
                .put("signaturePublickey", "-----BEGIN PUBLIC KEY-----\n$key\n-----END PUBLIC KEY-----\n")
                .toString().toByteArray()
        }

        private fun profile(id: String): ByteArray {
            val list = JSONObject()
            skinHash?.let {
                val entry = JSONObject().put("url", "$url/textures/$it")
                if (slim) entry.put("metadata", JSONObject().put("model", "slim"))
                list.put("SKIN", entry)
            }
            capeHash?.let { list.put("CAPE", JSONObject().put("url", "$url/textures/$it")) }
            val value = Base64.encodeToString(
                JSONObject().put("timestamp", System.currentTimeMillis()).put("profileId", id)
                    .put("profileName", account.username).put("textures", list).toString().toByteArray(),
                Base64.NO_WRAP
            )
            val signature = Signature.getInstance("SHA1withRSA").run {
                initSign(keys.private)
                update(value.toByteArray())
                Base64.encodeToString(sign(), Base64.NO_WRAP)
            }
            return JSONObject().put("id", id).put("name", account.username)
                .put("properties", JSONArray().put(JSONObject().put("name", "textures").put("value", value).put("signature", signature)))
                .toString().toByteArray()
        }
    }
}
