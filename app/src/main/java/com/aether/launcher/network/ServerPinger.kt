package com.aether.launcher.network

import com.aether.launcher.model.ServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Server List Ping (protokol status Minecraft Java 1.7+), tanpa perlu masuk game. */
object ServerPinger {
    private val dohClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    private val colorCodes = Regex("§[0-9a-fk-orA-FK-OR]")

    suspend fun ping(host: String, port: Int): ServerStatus = withContext(Dispatchers.IO) {
        try {
            val target = resolveSrv(host, port)
            query(host, port, target.first, target.second)
        } catch (e: SocketTimeoutException) {
            ServerStatus(online = false, error = "Timeout")
        } catch (e: UnknownHostException) {
            ServerStatus(online = false, error = "Host tidak ditemukan")
        } catch (e: ConnectException) {
            ServerStatus(online = false, error = "Server tidak merespons")
        } catch (e: Exception) {
            ServerStatus(online = false, error = e.message ?: "Gagal ping")
        }
    }

    private fun query(origHost: String, origPort: Int, host: String, port: Int): ServerStatus {
        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, port), 4000)
            socket.soTimeout = 4000
            val out = DataOutputStream(socket.getOutputStream())
            val inp = DataInputStream(socket.getInputStream())

            // Handshake (next state = status)
            val hsBytes = ByteArrayOutputStream()
            DataOutputStream(hsBytes).apply {
                writeVarInt(this, 0x00)
                writeVarInt(this, 767)
                val hb = origHost.toByteArray(Charsets.UTF_8)
                writeVarInt(this, hb.size)
                write(hb)
                writeShort(origPort)
                writeVarInt(this, 1)
            }
            writeVarInt(out, hsBytes.size())
            out.write(hsBytes.toByteArray())

            // Status request
            writeVarInt(out, 1)
            writeVarInt(out, 0x00)
            out.flush()
            val statusStart = System.nanoTime()

            readVarInt(inp) // panjang paket
            val packetId = readVarInt(inp)
            if (packetId != 0x00) throw IOException("Respons status tidak valid")
            val jsonLen = readVarInt(inp)
            if (jsonLen <= 0 || jsonLen > 4_000_000) throw IOException("Respons status terlalu besar")
            val jsonBytes = ByteArray(jsonLen)
            inp.readFully(jsonBytes)
            val statusRtt = (System.nanoTime() - statusStart) / 1_000_000L

            // Ping/pong untuk latensi yang lebih akurat
            var pingMs = statusRtt
            try {
                val sent = System.nanoTime()
                writeVarInt(out, 9)
                writeVarInt(out, 0x01)
                out.writeLong(sent)
                out.flush()
                readVarInt(inp)
                readVarInt(inp)
                inp.readLong()
                pingMs = (System.nanoTime() - sent) / 1_000_000L
            } catch (_: Exception) {
            }

            return parseStatus(String(jsonBytes, Charsets.UTF_8), pingMs)
        }
    }

    private fun parseStatus(raw: String, pingMs: Long): ServerStatus {
        val obj = JSONObject(raw)
        val players = obj.optJSONObject("players")
        val version = obj.optJSONObject("version")
        val favicon = obj.optString("favicon", "")
            .removePrefix("data:image/png;base64,")
            .ifBlank { null }
        val motd = colorCodes.replace(flatten(obj.opt("description")), "").trim()

        return ServerStatus(
            online = true,
            motd = motd,
            playersOnline = players?.optInt("online", 0) ?: 0,
            playersMax = players?.optInt("max", 0) ?: 0,
            pingMs = pingMs,
            versionName = version?.optString("name", "") ?: "",
            faviconBase64 = favicon
        )
    }

    private fun flatten(node: Any?): String = when (node) {
        is String -> node
        is JSONObject -> {
            val sb = StringBuilder(node.optString("text", ""))
            val extra = node.optJSONArray("extra")
            if (extra != null) {
                for (i in 0 until extra.length()) sb.append(flatten(extra.opt(i)))
            }
            sb.toString()
        }
        is JSONArray -> buildString { for (i in 0 until node.length()) append(flatten(node.opt(i))) }
        else -> ""
    }

    /** Cari record SRV (_minecraft._tcp) lewat DNS-over-HTTPS karena Android tidak punya JNDI. */
    private fun resolveSrv(host: String, port: Int): Pair<String, Int> {
        if (port != 25565) return Pair(host, port)
        if (host.contains(":") || host.matches(Regex("""^[0-9.]+$"""))) return Pair(host, port)
        return try {
            val req = Request.Builder()
                .url("https://cloudflare-dns.com/dns-query?name=_minecraft._tcp.$host&type=SRV")
                .header("Accept", "application/dns-json")
                .build()
            dohClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return Pair(host, port)
                val answers = JSONObject(resp.body?.string().orEmpty()).optJSONArray("Answer") ?: return Pair(host, port)
                for (i in 0 until answers.length()) {
                    val data = answers.getJSONObject(i).optString("data", "")
                    val parts = data.trim().split(" ")
                    if (parts.size >= 4) {
                        val srvPort = parts[2].toIntOrNull() ?: continue
                        val target = parts[3].trimEnd('.')
                        if (target.isNotBlank()) return Pair(target, srvPort)
                    }
                }
                Pair(host, port)
            }
        } catch (_: Exception) {
            Pair(host, port)
        }
    }

    private fun writeVarInt(out: DataOutputStream, value: Int) {
        var v = value
        while (true) {
            if (v and 0x7F.inv() == 0) {
                out.writeByte(v)
                return
            }
            out.writeByte((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    private fun readVarInt(inp: DataInputStream): Int {
        var result = 0
        var shift = 0
        while (true) {
            val b = inp.readUnsignedByte()
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 35) throw IOException("VarInt terlalu panjang")
        }
    }
}
