package com.aether.launcher.network

import com.aether.launcher.core.AetherPaths
import com.aether.launcher.model.MinecraftVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

class MojangRepository {
    private val client = OkHttpClient()
    private val manifestUrl = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

    suspend fun fetchVersions(): Result<List<MinecraftVersion>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(manifestUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}"))
                }
                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty body"))
                val json = JSONObject(body)
                val versionsArray = json.getJSONArray("versions")
                val list = mutableListOf<MinecraftVersion>()

                for (i in 0 until minOf(versionsArray.length(), 150)) {
                    val item = versionsArray.getJSONObject(i)
                    list.add(
                        MinecraftVersion(
                            id = item.getString("id"),
                            type = item.getString("type"),
                            url = item.getString("url"),
                            releaseTime = item.getString("releaseTime").take(10)
                        )
                    )
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Foundation downloader: fetches version metadata JSON & client.jar into AetherPaths.
     */
    suspend fun downloadVersionCore(
        version: MinecraftVersion,
        paths: AetherPaths,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            if (version.url.isBlank()) {
                return@withContext Result.failure(Exception("Offline mode: version URL unavailable"))
            }

            onProgress(0.15f, "Downloading ${version.id}.json...")
            val metaReq = Request.Builder().url(version.url).build()
            val metaBody = client.newCall(metaReq).execute().use { res ->
                if (!res.isSuccessful) return@withContext Result.failure(Exception("Meta HTTP ${res.code}"))
                res.body?.string() ?: return@withContext Result.failure(Exception("Empty version meta"))
            }

            val jsonFile = paths.getVersionJsonFile(version.id)
            jsonFile.writeText(metaBody)

            val metaJson = JSONObject(metaBody)
            val clientObj = metaJson.getJSONObject("downloads").getJSONObject("client")
            val clientUrl = clientObj.getString("url")
            val clientSize = clientObj.optLong("size", 1L)

            onProgress(0.35f, "Downloading ${version.id}.jar (${clientSize / (1024 * 1024)} MB)...")
            val jarFile = paths.getVersionJarFile(version.id)
            val jarReq = Request.Builder().url(clientUrl).build()

            client.newCall(jarReq).execute().use { res ->
                if (!res.isSuccessful) return@withContext Result.failure(Exception("JAR HTTP ${res.code}"))
                val input = res.body?.byteStream() ?: return@withContext Result.failure(Exception("No JAR stream"))
                jarFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    var totalRead = 0L
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalRead += bytesRead
                        val pct = 0.35f + (0.60f * (totalRead.toFloat() / clientSize.coerceAtLeast(1L)))
                        onProgress(pct.coerceIn(0.35f, 0.95f), "Downloading client.jar (${(totalRead / 1024)} KB)...")
                    }
                }
            }

            onProgress(1.0f, "Version ${version.id} core ready!")
            Result.success(jarFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
