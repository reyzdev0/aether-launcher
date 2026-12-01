package com.aether.launcher.network

import com.aether.launcher.core.AetherPaths
import com.aether.launcher.core.RuntimeBridge
import com.aether.launcher.model.DownloadStageProgress
import com.aether.launcher.model.DownloadTaskItem
import com.aether.launcher.model.FabricGameVersion
import com.aether.launcher.model.FabricLoaderVersion
import com.aether.launcher.model.MinecraftVersion
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class MojangRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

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

                for (i in 0 until versionsArray.length()) {
                    val item = versionsArray.getJSONObject(i)
                    val type = item.getString("type")
                    if (type == "release" || type == "snapshot") {
                        list.add(
                            MinecraftVersion(
                                id = item.getString("id"),
                                type = type,
                                url = item.getString("url"),
                                releaseTime = item.getString("releaseTime").take(10)
                            )
                        )
                    }
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchFabricGameVersions(): Result<List<FabricGameVersion>> = withContext(Dispatchers.IO) {
        try {
            val url = "https://meta.fabricmc.net/v2/versions/game"
            val body = fetchString(url)
            val arr = JSONArray(body)
            val list = mutableListOf<FabricGameVersion>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    FabricGameVersion(
                        version = obj.getString("version"),
                        stable = obj.optBoolean("stable", true)
                    )
                )
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchFabricLoaders(mcVersion: String): Result<List<FabricLoaderVersion>> = withContext(Dispatchers.IO) {
        try {
            val url = "https://meta.fabricmc.net/v2/versions/loader/$mcVersion"
            val body = fetchString(url)
            val arr = JSONArray(body)
            val list = mutableListOf<FabricLoaderVersion>()
            for (i in 0 until minOf(arr.length(), 30)) {
                val loaderObj = arr.getJSONObject(i).getJSONObject("loader")
                list.add(
                    FabricLoaderVersion(
                        version = loaderObj.getString("version"),
                        stable = loaderObj.optBoolean("stable", true)
                    )
                )
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun installFabricProfile(
        mcVersion: String,
        loaderVersion: String,
        paths: AetherPaths,
        onLog: (String) -> Unit,
        onProgress: (DownloadStageProgress) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val totalBytes = AtomicLong(0L)
            val profileUrl = "https://meta.fabricmc.net/v2/versions/loader/$mcVersion/$loaderVersion/profile/json"
            onLog("[Fabric] Fetching profile JSON for MC $mcVersion + Loader $loaderVersion...")
            onProgress(DownloadStageProgress("Fabric Profile", 0.1f, "profile.json", 0, 1, 0L))

            val profileBody = fetchString(profileUrl)
            val profileJson = JSONObject(profileBody)
            val profileId = profileJson.optString("id", "fabric-loader-$loaderVersion-$mcVersion")

            val jsonFile = paths.getVersionJsonFile(profileId)
            jsonFile.writeText(profileBody)
            onLog("[Fabric] Saved profile JSON: $profileId.json")

            val libTasks = mutableListOf<DownloadTaskItem>()
            val libsArray = profileJson.optJSONArray("libraries")
            if (libsArray != null) {
                for (i in 0 until libsArray.length()) {
                    val libObj = libsArray.getJSONObject(i)
                    val coord = libObj.optString("name", "")
                    val baseUrl = libObj.optString("url", "https://maven.fabricmc.net/")
                    if (coord.isBlank()) continue

                    val relPath = RuntimeBridge.mavenCoordToPath(coord)
                    if (relPath.isBlank()) continue

                    val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
                    val fullUrl = "$normalizedBase$relPath"
                    val destFile = File(paths.librariesDir, relPath)

                    libTasks.add(
                        DownloadTaskItem(
                            url = fullUrl,
                            destinationPath = destFile.absolutePath,
                            sha1 = "",
                            size = 0L,
                            label = destFile.name
                        )
                    )
                }
            }

            onLog("[Fabric] Downloading ${libTasks.size} Fabric & ASM libraries...")
            downloadBatchParallel(
                tasks = libTasks,
                concurrency = 4,
                stageName = "Fabric Libs",
                progressStart = 0.2f,
                progressEnd = 0.98f,
                bytesCounter = totalBytes,
                onProgress = onProgress
            )

            val markerContent = buildString {
                appendLine("fabric_loader=$loaderVersion")
                appendLine("mc=$mcVersion")
            }
            paths.getVersionCompleteMarker(profileId).writeText(markerContent)
            onProgress(DownloadStageProgress("Fabric Ready", 1.0f, profileId, libTasks.size, libTasks.size, totalBytes.get()))
            onLog("[Done] Fabric profile '$profileId' installed! Make sure base MC $mcVersion is also installed.")
            Result.success(profileId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadFullVersion(
        version: MinecraftVersion,
        paths: AetherPaths,
        onLog: (String) -> Unit,
        onProgress: (DownloadStageProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val totalBytes = AtomicLong(0L)
            val jsonFile = paths.getVersionJsonFile(version.id)

            onProgress(DownloadStageProgress("Metadata", 0.03f, "${version.id}.json", 0, 1, 0L))
            val metaBody = if (jsonFile.exists() && version.url.isBlank()) {
                onLog("[Stage 1/4] Using existing local ${version.id}.json...")
                jsonFile.readText()
            } else {
                val resolvedUrl = if (version.url.isNotBlank()) {
                    version.url
                } else {
                    onLog("[Stage 1/4] Resolving ${version.id} URL from Mojang Piston...")
                    val allVersions = fetchVersions().getOrNull().orEmpty()
                    allVersions.find { it.id == version.id }?.url ?: ""
                }
                if (resolvedUrl.isBlank()) {
                    return@withContext Result.failure(Exception("Version ${version.id} not found on Mojang server"))
                }
                onLog("[Stage 1/4] Fetching ${version.id}.json metadata...")
                fetchString(resolvedUrl).also { jsonFile.writeText(it) }
            }
            val metaJson = JSONObject(metaBody)

            val clientObj = metaJson.getJSONObject("downloads").getJSONObject("client")
            val clientUrl = clientObj.getString("url")
            val clientSha1 = clientObj.optString("sha1", "")
            val clientSize = clientObj.optLong("size", 1L)
            val jarFile = paths.getVersionJarFile(version.id)

            onProgress(DownloadStageProgress("Client JAR", 0.08f, "${version.id}.jar", 0, 1, totalBytes.get()))
            onLog("[Stage 2/4] Verifying / downloading ${version.id}.jar (${clientSize / (1024 * 1024)} MB)...")
            downloadSingleFileWithRetry(
                task = DownloadTaskItem(clientUrl, jarFile.absolutePath, clientSha1, clientSize, "${version.id}.jar"),
                bytesCounter = totalBytes
            )
            onProgress(DownloadStageProgress("Client JAR", 0.22f, "${version.id}.jar", 1, 1, totalBytes.get()))

            val libTasks = mutableListOf<DownloadTaskItem>()
            val libsArray = metaJson.optJSONArray("libraries")
            if (libsArray != null) {
                for (i in 0 until libsArray.length()) {
                    val libObj = libsArray.getJSONObject(i)
                    if (!RuntimeBridge.isRuleAllowed(libObj)) continue
                    val artifact = libObj.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
                    val path = artifact.optString("path", "")
                    val url = artifact.optString("url", "")
                    if (path.isEmpty() || url.isEmpty()) continue

                    val dest = File(paths.librariesDir, path)
                    libTasks.add(
                        DownloadTaskItem(
                            url = url,
                            destinationPath = dest.absolutePath,
                            sha1 = artifact.optString("sha1", ""),
                            size = artifact.optLong("size", 0L),
                            label = dest.name
                        )
                    )
                }
            }

            onLog("[Stage 3/4] Syncing ${libTasks.size} Java libraries...")
            downloadBatchParallel(
                tasks = libTasks,
                concurrency = 6,
                stageName = "Libraries",
                progressStart = 0.22f,
                progressEnd = 0.55f,
                bytesCounter = totalBytes,
                onProgress = onProgress
            )

            val assetIndexObj = metaJson.getJSONObject("assetIndex")
            val assetIndexId = assetIndexObj.getString("id")
            val assetIndexUrl = assetIndexObj.getString("url")
            val assetIndexFile = paths.getAssetIndexFile(assetIndexId)

            onLog("[Stage 4/4] Loading asset index '$assetIndexId'...")
            val assetIndexBody = if (assetIndexFile.exists() && version.url.isBlank()) {
                assetIndexFile.readText()
            } else {
                fetchString(assetIndexUrl).also { assetIndexFile.writeText(it) }
            }

            val objectsJson = JSONObject(assetIndexBody).getJSONObject("objects")
            val assetTasks = mutableListOf<DownloadTaskItem>()
            val keys = objectsJson.keys()
            while (keys.hasNext()) {
                val logicalName = keys.next()
                val obj = objectsJson.getJSONObject(logicalName)
                val hash = obj.getString("hash")
                val size = obj.optLong("size", 0L)
                val prefix = hash.take(2)
                val destFile = paths.getAssetObjectFile(hash)

                assetTasks.add(
                    DownloadTaskItem(
                        url = "https://resources.download.minecraft.net/$prefix/$hash",
                        destinationPath = destFile.absolutePath,
                        sha1 = hash,
                        size = size,
                        label = logicalName.substringAfterLast('/')
                    )
                )
            }

            onLog("[Stage 4/4] Syncing ${assetTasks.size} game assets (sounds, textures, lang)...")
            downloadBatchParallel(
                tasks = assetTasks,
                concurrency = 8,
                stageName = "Assets",
                progressStart = 0.55f,
                progressEnd = 0.99f,
                bytesCounter = totalBytes,
                onProgress = onProgress
            )

            val markerContent = buildString {
                appendLine("version=${version.id}")
                appendLine("libraries=${libTasks.size}")
                appendLine("assets=${assetTasks.size}")
            }
            paths.getVersionCompleteMarker(version.id).writeText(markerContent)

            onProgress(
                DownloadStageProgress(
                    stageName = "Complete",
                    overallProgress = 1.0f,
                    currentFileLabel = "All files verified",
                    completedCount = assetTasks.size,
                    totalCount = assetTasks.size,
                    downloadedBytes = totalBytes.get()
                )
            )
            onLog("[Done] ${version.id} complete! (${libTasks.size} libraries + ${assetTasks.size} assets verified)")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun downloadBatchParallel(
        tasks: List<DownloadTaskItem>,
        concurrency: Int,
        stageName: String,
        progressStart: Float,
        progressEnd: Float,
        bytesCounter: AtomicLong,
        onProgress: (DownloadStageProgress) -> Unit
    ) = coroutineScope {
        if (tasks.isEmpty()) return@coroutineScope
        val completed = AtomicInteger(0)
        val total = tasks.size
        val index = AtomicInteger(0)

        val workers = List(concurrency) {
            async(Dispatchers.IO) {
                while (true) {
                    val i = index.getAndIncrement()
                    if (i >= total) break
                    val task = tasks[i]
                    downloadSingleFileWithRetry(task, bytesCounter)
                    val done = completed.incrementAndGet()
                    if (done % 4 == 0 || done == total) {
                        val ratio = done.toFloat() / total.toFloat()
                        val overall = progressStart + (progressEnd - progressStart) * ratio
                        onProgress(
                            DownloadStageProgress(
                                stageName = stageName,
                                overallProgress = overall,
                                currentFileLabel = task.label,
                                completedCount = done,
                                totalCount = total,
                                downloadedBytes = bytesCounter.get()
                            )
                        )
                    }
                }
            }
        }
        workers.awaitAll()
    }

    private fun downloadSingleFileWithRetry(
        task: DownloadTaskItem,
        bytesCounter: AtomicLong,
        maxRetries: Int = 3
    ) {
        val destFile = File(task.destinationPath)
        destFile.parentFile?.mkdirs()

        if (destFile.exists() && destFile.length() > 0L) {
            if (task.sha1.isEmpty() || verifySha1(destFile, task.sha1)) {
                return
            }
            destFile.delete()
        }

        var lastError: Exception? = null
        for (attempt in 1..maxRetries) {
            try {
                val req = Request.Builder().url(task.url).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw Exception("HTTP ${res.code} for ${task.label}")
                    val bodyStream = res.body?.byteStream() ?: throw Exception("Empty stream for ${task.label}")
                    val tempFile = File(destFile.parentFile, "${destFile.name}.tmp")
                    tempFile.outputStream().use { out ->
                        val buf = ByteArray(8192)
                        var read: Int
                        while (bodyStream.read(buf).also { read = it } != -1) {
                            out.write(buf, 0, read)
                            bytesCounter.addAndGet(read.toLong())
                        }
                    }
                    if (task.sha1.isNotEmpty() && !verifySha1(tempFile, task.sha1)) {
                        tempFile.delete()
                        throw Exception("SHA-1 mismatch for ${task.label}")
                    }
                    if (destFile.exists()) destFile.delete()
                    tempFile.renameTo(destFile)
                    return
                }
            } catch (e: Exception) {
                lastError = e
                Thread.sleep(250L * attempt)
            }
        }
        throw lastError ?: Exception("Failed to download ${task.label}")
    }

    private fun fetchString(url: String): String {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw Exception("HTTP ${res.code} fetching $url")
            return res.body?.string() ?: throw Exception("Empty response from $url")
        }
    }

    private fun verifySha1(file: File, expectedSha1: String): Boolean {
        return try {
            val digest = MessageDigest.getInstance("SHA-1")
            file.inputStream().use { fis ->
                val buffer = ByteArray(8192)
                var read: Int
                while (fis.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            hex.equals(expectedSha1, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }
}
