package com.aether.launcher.auth

import com.aether.launcher.model.AccountType
import com.aether.launcher.model.PlayerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Login Microsoft memakai Device Code Flow (tanpa browser tertanam / redirect URI):
 * Microsoft OAuth -> Xbox Live -> XSTS -> Minecraft Services.
 *
 * Butuh Azure App (Client ID) milik sendiri dengan "Allow public client flows" aktif.
 * Client ID itu juga harus sudah disetujui Mojang untuk Minecraft API, kalau belum
 * langkah login_with_xbox akan ditolak (HTTP 403).
 */
class MicrosoftAuth {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()
    private val tenantBase = "https://login.microsoftonline.com/consumers/oauth2/v2.0"
    private val scope = "XboxLive.signin offline_access"

    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val intervalSec: Int,
        val expiresInSec: Int
    )

    private class HttpResult(val code: Int, val body: String)

    private fun postForm(url: String, fields: Map<String, String>): HttpResult {
        val form = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        val req = Request.Builder().url(url).post(form).header("Accept", "application/json").build()
        client.newCall(req).execute().use { resp -> return HttpResult(resp.code, resp.body?.string().orEmpty()) }
    }

    private fun postJson(url: String, body: JSONObject): HttpResult {
        val req = Request.Builder().url(url)
            .post(body.toString().toRequestBody(jsonType))
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp -> return HttpResult(resp.code, resp.body?.string().orEmpty()) }
    }

    private fun getBearer(url: String, token: String): HttpResult {
        val req = Request.Builder().url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp -> return HttpResult(resp.code, resp.body?.string().orEmpty()) }
    }

    suspend fun requestDeviceCode(clientId: String): Result<DeviceCode> = withContext(Dispatchers.IO) {
        try {
            val res = postForm("$tenantBase/devicecode", mapOf("client_id" to clientId, "scope" to scope))
            val obj = JSONObject(res.body)
            if (res.code != 200) {
                return@withContext Result.failure(
                    IOException(obj.optString("error_description", "Gagal meminta kode login (HTTP ${res.code})").lineSequence().first())
                )
            }
            Result.success(
                DeviceCode(
                    deviceCode = obj.getString("device_code"),
                    userCode = obj.getString("user_code"),
                    verificationUri = obj.optString("verification_uri", "https://microsoft.com/link"),
                    intervalSec = obj.optInt("interval", 5),
                    expiresInSec = obj.optInt("expires_in", 900)
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Menunggu user selesai login di browser. Coroutine ini bisa dibatalkan kapan saja. */
    suspend fun awaitLogin(clientId: String, code: DeviceCode): Result<PlayerProfile> {
        val deadline = System.currentTimeMillis() + code.expiresInSec * 1000L
        var interval = code.intervalSec.coerceAtLeast(2)
        while (System.currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val res = withContext(Dispatchers.IO) {
                try {
                    postForm(
                        "$tenantBase/token",
                        mapOf(
                            "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                            "client_id" to clientId,
                            "device_code" to code.deviceCode
                        )
                    )
                } catch (e: Exception) {
                    return@withContext null
                }
            } ?: continue

            val obj = try { JSONObject(res.body) } catch (_: Exception) { continue }
            if (res.code == 200) {
                return exchange(obj.getString("access_token"), obj.optString("refresh_token", ""))
            }
            when (obj.optString("error")) {
                "authorization_pending" -> Unit
                "slow_down" -> interval += 5
                "authorization_declined" -> return Result.failure(IOException("Login dibatalkan di sisi Microsoft."))
                "expired_token" -> return Result.failure(IOException("Kode login kedaluwarsa, coba lagi."))
                else -> return Result.failure(
                    IOException(obj.optString("error_description", "Login gagal").lineSequence().first())
                )
            }
        }
        return Result.failure(IOException("Kode login kedaluwarsa, coba lagi."))
    }

    suspend fun refresh(clientId: String, profile: PlayerProfile): Result<PlayerProfile> = withContext(Dispatchers.IO) {
        try {
            if (profile.refreshToken.isBlank()) {
                return@withContext Result.failure(IOException("Tidak ada refresh token, login ulang akun Microsoft."))
            }
            val res = postForm(
                "$tenantBase/token",
                mapOf(
                    "grant_type" to "refresh_token",
                    "client_id" to clientId,
                    "refresh_token" to profile.refreshToken,
                    "scope" to scope
                )
            )
            if (res.code != 200) {
                return@withContext Result.failure(IOException("Sesi Microsoft kedaluwarsa, login ulang di Account Manager."))
            }
            val obj = JSONObject(res.body)
            exchange(obj.getString("access_token"), obj.optString("refresh_token", profile.refreshToken))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Microsoft access token -> Xbox Live -> XSTS -> token Minecraft -> profil. */
    private suspend fun exchange(msAccessToken: String, refreshToken: String): Result<PlayerProfile> =
        withContext(Dispatchers.IO) {
            try {
                // 1. Xbox Live
                val xbl = postJson(
                    "https://user.auth.xboxlive.com/user/authenticate",
                    JSONObject()
                        .put(
                            "Properties",
                            JSONObject()
                                .put("AuthMethod", "RPS")
                                .put("SiteName", "user.auth.xboxlive.com")
                                .put("RpsTicket", "d=$msAccessToken")
                        )
                        .put("RelyingParty", "http://auth.xboxlive.com")
                        .put("TokenType", "JWT")
                )
                if (xbl.code != 200) return@withContext Result.failure(IOException("Xbox Live menolak login (HTTP ${xbl.code})."))
                val xblObj = JSONObject(xbl.body)
                val xblToken = xblObj.getString("Token")

                // 2. XSTS
                val xsts = postJson(
                    "https://xsts.auth.xboxlive.com/xsts/authorize",
                    JSONObject()
                        .put(
                            "Properties",
                            JSONObject()
                                .put("SandboxId", "RETAIL")
                                .put("UserTokens", org.json.JSONArray().put(xblToken))
                        )
                        .put("RelyingParty", "rp://api.minecraftservices.com/")
                        .put("TokenType", "JWT")
                )
                if (xsts.code != 200) {
                    val xerr = try { JSONObject(xsts.body).optLong("XErr", 0L) } catch (_: Exception) { 0L }
                    val msg = when (xerr) {
                        2148916233L -> "Akun Microsoft ini belum punya akun Xbox."
                        2148916235L -> "Xbox Live tidak tersedia di negara akun ini."
                        2148916238L -> "Akun anak-anak harus ditambahkan ke Family oleh orang tua."
                        else -> "XSTS menolak login (HTTP ${xsts.code})."
                    }
                    return@withContext Result.failure(IOException(msg))
                }
                val xstsObj = JSONObject(xsts.body)
                val xstsToken = xstsObj.getString("Token")
                val uhs = xstsObj.getJSONObject("DisplayClaims").getJSONArray("xui").getJSONObject(0).getString("uhs")

                // 3. Minecraft Services
                val mc = postJson(
                    "https://api.minecraftservices.com/authentication/login_with_xbox",
                    JSONObject().put("identityToken", "XBL3.0 x=$uhs;$xstsToken")
                )
                if (mc.code == 403) {
                    return@withContext Result.failure(
                        IOException("Client ID belum disetujui Mojang untuk Minecraft API (HTTP 403). Ajukan app review di Mojang atau pakai Client ID yang sudah disetujui.")
                    )
                }
                if (mc.code != 200) return@withContext Result.failure(IOException("Minecraft Services menolak login (HTTP ${mc.code})."))
                val mcObj = JSONObject(mc.body)
                val mcToken = mcObj.getString("access_token")
                val expiresAt = System.currentTimeMillis() + mcObj.optLong("expires_in", 86400L) * 1000L

                // 4. Profil + skin + cape
                val prof = getBearer("https://api.minecraftservices.com/minecraft/profile", mcToken)
                if (prof.code == 404) {
                    return@withContext Result.failure(IOException("Akun ini tidak punya Minecraft Java Edition."))
                }
                if (prof.code != 200) return@withContext Result.failure(IOException("Gagal mengambil profil Minecraft (HTTP ${prof.code})."))
                val p = JSONObject(prof.body)

                Result.success(
                    PlayerProfile(
                        username = p.getString("name"),
                        accountType = AccountType.MICROSOFT,
                        uuid = p.getString("id"),
                        accessToken = mcToken,
                        refreshToken = refreshToken,
                        expiresAtMs = expiresAt,
                        skinUrl = activeUrl(p.optJSONArray("skins")),
                        capeUrl = activeUrl(p.optJSONArray("capes"))
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun activeUrl(arr: org.json.JSONArray?): String? {
        if (arr == null) return null
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("state") == "ACTIVE") {
                return o.optString("url", "").ifBlank { null }?.replace("http://", "https://")
            }
        }
        return null
    }
}
