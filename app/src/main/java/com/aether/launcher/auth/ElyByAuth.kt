package com.aether.launcher.auth

import com.aether.launcher.model.AccountType
import com.aether.launcher.model.PlayerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Login Ely.by lewat Authserver API (protokol Yggdrasil) + skin/cape dari skinsystem.ely.by. */
class ElyByAuth {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val json = "application/json".toMediaType()
    private val authBase = "https://authserver.ely.by/auth"

    private class HttpResult(val code: Int, val body: String)

    private fun post(url: String, body: JSONObject): HttpResult {
        val req = Request.Builder().url(url)
            .post(body.toString().toRequestBody(json))
            .header("Accept", "application/json")
            .header("User-Agent", "AetherLauncher/0.6.0")
            .build()
        client.newCall(req).execute().use { resp ->
            return HttpResult(resp.code, resp.body?.string().orEmpty())
        }
    }

    private fun errorMessage(res: HttpResult): String {
        val text = try {
            JSONObject(res.body).optString("errorMessage", "")
        } catch (_: Exception) {
            ""
        }
        return when {
            text.contains("two factor", ignoreCase = true) ->
                "Akun ini pakai 2FA. Isi kolom password dengan format: password:kode_2FA"
            text.contains("Invalid credentials", ignoreCase = true) -> "Username/email atau password salah."
            text.isNotBlank() -> text
            else -> "Login Ely.by gagal (HTTP ${res.code})"
        }
    }

    suspend fun login(username: String, password: String): Result<PlayerProfile> = withContext(Dispatchers.IO) {
        try {
            val clientToken = UUID.randomUUID().toString().replace("-", "")
            val res = post(
                "$authBase/authenticate",
                JSONObject()
                    .put("username", username.trim())
                    .put("password", password)
                    .put("clientToken", clientToken)
                    .put("requestUser", true)
            )
            if (res.code != 200) return@withContext Result.failure(IOException(errorMessage(res)))

            val root = JSONObject(res.body)
            val selected = root.optJSONObject("selectedProfile")
                ?: return@withContext Result.failure(IOException("Akun Ely.by belum punya profil Minecraft."))
            val name = selected.getString("name")
            val textures = fetchTextures(name)
            Result.success(
                PlayerProfile(
                    username = name,
                    accountType = AccountType.ELY_BY,
                    uuid = selected.getString("id"),
                    accessToken = root.getString("accessToken"),
                    clientToken = root.optString("clientToken", clientToken),
                    skinUrl = textures.first,
                    capeUrl = textures.second
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Pastikan token masih berlaku; kalau tidak, refresh. Hasilnya profil yang sudah diperbarui. */
    suspend fun ensureValid(profile: PlayerProfile): Result<PlayerProfile> = withContext(Dispatchers.IO) {
        try {
            val validate = post("$authBase/validate", JSONObject().put("accessToken", profile.accessToken))
            if (validate.code == 200 || validate.code == 204) return@withContext Result.success(profile)

            val refresh = post(
                "$authBase/refresh",
                JSONObject()
                    .put("accessToken", profile.accessToken)
                    .put("clientToken", profile.clientToken)
            )
            if (refresh.code != 200) {
                return@withContext Result.failure(IOException("Sesi Ely.by kedaluwarsa, login ulang di Account Manager."))
            }
            val root = JSONObject(refresh.body)
            Result.success(profile.copy(accessToken = root.getString("accessToken")))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Return (skinUrl, capeUrl) dari skinsystem.ely.by. Null kalau tidak ada. */
    suspend fun fetchTexturesFor(username: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        fetchTextures(username)
    }

    private fun fetchTextures(username: String): Pair<String?, String?> {
        return try {
            val req = Request.Builder()
                .url("https://skinsystem.ely.by/textures/$username")
                .header("User-Agent", "AetherLauncher/0.6.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return Pair(null, null)
                val obj = JSONObject(resp.body?.string().orEmpty())
                val skin = obj.optJSONObject("SKIN")?.optString("url", "")?.ifBlank { null }
                val cape = obj.optJSONObject("CAPE")?.optString("url", "")?.ifBlank { null }
                Pair(skin?.replace("http://", "https://"), cape?.replace("http://", "https://"))
            }
        } catch (_: Exception) {
            Pair(null, null)
        }
    }

    /** Unduh authlib-injector (java agent) supaya skin Ely.by tampil di dalam game. */
    suspend fun ensureAuthlibInjector(target: File, onLog: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        if (target.exists() && target.length() > 10_000L) return@withContext true
        try {
            target.parentFile?.mkdirs()
            val metaReq = Request.Builder()
                .url("https://authlib-injector.yushi.moe/artifact/latest.json")
                .header("User-Agent", "AetherLauncher/0.6.0")
                .build()
            val downloadUrl = client.newCall(metaReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                JSONObject(resp.body?.string().orEmpty()).getString("download_url")
            }
            onLog("[Auth] Mengunduh authlib-injector...")
            val part = File(target.parentFile, target.name + ".part")
            val req = Request.Builder().url(downloadUrl).header("User-Agent", "AetherLauncher/0.6.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("Respons kosong")
                part.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            if (target.exists()) target.delete()
            part.renameTo(target)
        } catch (e: Exception) {
            onLog("[Auth] authlib-injector gagal diunduh: ${e.message}")
            false
        }
    }
}
