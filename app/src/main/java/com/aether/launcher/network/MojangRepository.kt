package com.aether.launcher.network

import com.aether.launcher.model.MinecraftVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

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

                for (i in 0 until minOf(versionsArray.length(), 120)) {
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
}
