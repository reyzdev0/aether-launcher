package com.aether.launcher.network

import com.aether.launcher.model.ModrinthProject
import com.aether.launcher.model.ModrinthSearchPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Klien Modrinth API v2 (https://docs.modrinth.com/api/).
 * Hanya mod Fabric yang cocok dengan versi Minecraft instance aktif.
 */
class ModrinthRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private val userAgent = "AetherLauncher/0.6.0 (Android Minecraft launcher)"
    private val apiBase = "https://api.modrinth.com/v2"

    private fun getString(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Modrinth HTTP ${resp.code}")
            resp.body?.string() ?: throw IOException("Respons kosong dari Modrinth")
        }
    }

    private fun JSONObject.strOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = getString(key)
        return if (v.isBlank()) null else v
    }

    suspend fun search(
        query: String,
        mcVersion: String,
        sort: String,
        offset: Int,
        limit: Int = 20
    ): Result<ModrinthSearchPage> = withContext(Dispatchers.IO) {
        try {
            val facets = JSONArray()
            facets.put(JSONArray().put("project_type:mod"))
            facets.put(JSONArray().put("categories:fabric"))
            facets.put(JSONArray().put("client_side:required").put("client_side:optional"))
            if (mcVersion.isNotBlank()) {
                facets.put(JSONArray().put("versions:$mcVersion"))
            }

            val url = "$apiBase/search".toHttpUrl().newBuilder()
                .addQueryParameter("query", query.trim())
                .addQueryParameter("facets", facets.toString())
                .addQueryParameter("index", sort)
                .addQueryParameter("limit", limit.toString())
                .addQueryParameter("offset", offset.toString())
                .build()

            val root = JSONObject(getString(url.toString()))
            val hits = root.optJSONArray("hits") ?: JSONArray()
            val list = ArrayList<ModrinthProject>(hits.length())
            for (i in 0 until hits.length()) {
                val h = hits.getJSONObject(i)
                list.add(
                    ModrinthProject(
                        projectId = h.getString("project_id"),
                        slug = h.optString("slug", ""),
                        title = h.optString("title", "Unknown"),
                        description = h.optString("description", ""),
                        author = h.optString("author", ""),
                        downloads = h.optLong("downloads", 0L),
                        iconUrl = h.strOrNull("icon_url")
                    )
                )
            }
            Result.success(ModrinthSearchPage(list, root.optInt("total_hits", list.size)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Unduh versi terbaru mod (loader Fabric + versi MC yang cocok) beserta dependency wajibnya.
     * Return: map projectId -> nama file untuk semua file yang BARU dipasang.
     */
    suspend fun installMod(
        projectId: String,
        mcVersion: String,
        modsDir: File,
        alreadyInstalled: Map<String, String>,
        onLog: (String) -> Unit
    ): Result<Map<String, String>> = withContext(Dispatchers.IO) {
        try {
            modsDir.mkdirs()
            val added = LinkedHashMap<String, String>()
            val visited = HashSet<String>()
            installRecursive(projectId, mcVersion, modsDir, alreadyInstalled, added, visited, onLog, depth = 0)
            Result.success(added)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun installRecursive(
        projectId: String,
        mcVersion: String,
        modsDir: File,
        alreadyInstalled: Map<String, String>,
        added: MutableMap<String, String>,
        visited: MutableSet<String>,
        onLog: (String) -> Unit,
        depth: Int
    ) {
        if (!visited.add(projectId) || depth > 4) return

        val existingName = alreadyInstalled[projectId]
        if (existingName != null &&
            (File(modsDir, existingName).exists() || File(modsDir, "$existingName.disabled").exists())
        ) {
            return
        }

        val url = "$apiBase/project/$projectId/version".toHttpUrl().newBuilder()
            .addQueryParameter("loaders", "[\"fabric\"]")
            .addQueryParameter("game_versions", "[\"$mcVersion\"]")
            .build()
        val versions = JSONArray(getString(url.toString()))
        if (versions.length() == 0) {
            if (depth == 0) throw IOException("Tidak ada versi mod untuk Fabric $mcVersion")
            onLog("[Modrinth] Dependency $projectId tidak punya build untuk $mcVersion, dilewati.")
            return
        }

        // Pilih rilis stabil terbaru; kalau tidak ada, ambil yang paling baru.
        var chosen: JSONObject = versions.getJSONObject(0)
        for (i in 0 until versions.length()) {
            val v = versions.getJSONObject(i)
            if (v.optString("version_type") == "release") {
                chosen = v
                break
            }
        }

        val files = chosen.getJSONArray("files")
        var fileObj: JSONObject = files.getJSONObject(0)
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            if (f.optBoolean("primary", false)) {
                fileObj = f
                break
            }
        }

        val fileName = fileObj.getString("filename")
        val fileUrl = fileObj.getString("url")
        val sha1 = fileObj.optJSONObject("hashes")?.optString("sha1", "").orEmpty()

        val dest = File(modsDir, fileName)
        if (!dest.exists()) {
            onLog("[Modrinth] Mengunduh $fileName...")
            downloadFile(fileUrl, dest, sha1)
        }
        added[projectId] = fileName

        val deps = chosen.optJSONArray("dependencies")
        if (deps != null) {
            for (i in 0 until deps.length()) {
                val d = deps.getJSONObject(i)
                if (d.optString("dependency_type") != "required") continue
                val depProject = d.strOrNull("project_id") ?: continue
                installRecursive(depProject, mcVersion, modsDir, alreadyInstalled, added, visited, onLog, depth + 1)
            }
        }
    }

    private fun downloadFile(url: String, dest: File, expectedSha1: String) {
        val part = File(dest.parentFile, dest.name + ".part")
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Download gagal (HTTP ${resp.code})")
            val body = resp.body ?: throw IOException("Respons download kosong")
            part.outputStream().use { out -> body.byteStream().copyTo(out) }
        }
        if (expectedSha1.isNotBlank() && !sha1Of(part).equals(expectedSha1, ignoreCase = true)) {
            part.delete()
            throw IOException("Checksum ${dest.name} tidak cocok")
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) {
            part.delete()
            throw IOException("Gagal menyimpan ${dest.name}")
        }
    }

    private fun sha1Of(file: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    // ---- Index sederhana: projectId -> nama file, supaya UI tahu mod mana yang sudah terpasang ----

    fun loadIndex(indexFile: File): Map<String, String> {
        if (!indexFile.exists()) return emptyMap()
        return try {
            val obj = JSONObject(indexFile.readText())
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.getString(k)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveIndex(indexFile: File, map: Map<String, String>) {
        try {
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            indexFile.writeText(obj.toString())
        } catch (_: Exception) {
        }
    }
}
