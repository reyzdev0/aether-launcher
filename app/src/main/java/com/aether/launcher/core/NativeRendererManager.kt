package com.aether.launcher.core

import android.content.Context
import android.net.Uri
import com.aether.launcher.model.RendererBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class NativeRendererManager(private val paths: AetherPaths) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val nativeDir: File
        get() = File(paths.rootDir, "native").apply { mkdirs() }

    data class NativeBundleStatus(
        val rendererSo: File,
        val glfwShimSo: File
    )

    suspend fun ensureNativeLibrariesReady(
        renderer: RendererBackend,
        onLog: (String) -> Unit
    ): NativeBundleStatus = withContext(Dispatchers.IO) {
        val targetRendererSo = File(nativeDir, renderer.soName)
        val targetGlfwSo = File(nativeDir, "libglfw.so")

        val needRenderer = !targetRendererSo.exists() || targetRendererSo.length() < 1024L
        val needGlfw = !targetGlfwSo.exists() || targetGlfwSo.length() < 1024L

        if (needRenderer || needGlfw) {
            onLog("[NativeLibs] Extracting ARM64 native libraries (${renderer.soName} + libglfw.so) from open-source launcher releases...")
            extractNativeLibsFromGithubApkReleases(onLog)
        }

        // If liblwjgl_glfw.so was extracted instead of libglfw.so, alias/copy it so both names exist
        val lwjglGlfwAlt = File(nativeDir, "liblwjgl_glfw.so")
        if (!targetGlfwSo.exists() && lwjglGlfwAlt.exists()) {
            lwjglGlfwAlt.copyTo(targetGlfwSo, overwrite = true)
        }

        nativeDir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".so")) {
                f.setExecutable(true, false)
                f.setReadable(true, false)
            }
        }

        NativeBundleStatus(rendererSo = targetRendererSo, glfwShimSo = targetGlfwSo)
    }

    suspend fun importNativeBundleFromUri(
        context: Context,
        uri: Uri,
        fileName: String,
        onLog: (String) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception("Cannot open selected file"))
            val lower = fileName.lowercase()
            var count = 0
            stream.use { input ->
                if (lower.endsWith(".so")) {
                    val dest = File(nativeDir, fileName)
                    dest.outputStream().use { input.copyTo(it) }
                    dest.setExecutable(true, false)
                    count = 1
                    onLog("[NativeLibs] Imported ${dest.name} (${dest.length() / 1024} KB)")
                } else {
                    count = extractArm64SoFromZipStream(input, onLog)
                }
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractNativeLibsFromGithubApkReleases(onLog: (String) -> Unit) {
        val repos = listOf(
            "ZalithLauncher/ZalithLauncher",
            "AngelAuraMC/Amethyst-Android",
            "PojavLauncherTeam/PojavLauncher"
        )

        for (repo in repos) {
            try {
                onLog("[NativeLibs] Checking $repo releases...")
                val req = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases?per_page=8")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "AetherLauncher-Android")
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val releases = JSONArray(res.body?.string() ?: return@use)
                    for (i in 0 until releases.length()) {
                        val assets = releases.getJSONObject(i).optJSONArray("assets") ?: continue
                        for (j in 0 until assets.length()) {
                            val asset = assets.getJSONObject(j)
                            val name = asset.optString("name", "").lowercase()
                            val url = asset.optString("browser_download_url", "")
                            if (url.isNotBlank() &&
                                (name.endsWith(".apk") || name.endsWith(".zip")) &&
                                !name.contains("armeabi-v7a") &&
                                !name.contains("x86")
                            ) {
                                onLog("[NativeLibs] Streaming ARM64 .so libs from ${asset.optString("name")}...")
                                val extracted = streamExtractSoFromRemoteZip(url, onLog)
                                if (extracted > 0) {
                                    onLog("[NativeLibs] Extracted $extracted native ARM64 libraries into ${nativeDir.absolutePath}")
                                    return
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                onLog("[NativeLibs] Mirror note ($repo): ${e.message}")
            }
        }
    }

    private fun streamExtractSoFromRemoteZip(url: String, onLog: (String) -> Unit): Int {
        return try {
            val req = Request.Builder().url(url).header("User-Agent", "AetherLauncher-Android").build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return 0
                val body = res.body ?: return 0
                extractArm64SoFromZipStream(body.byteStream(), onLog)
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun extractArm64SoFromZipStream(input: InputStream, onLog: (String) -> Unit): Int {
        var count = 0
        val wantedPrefixes = listOf(
            "libltw", "libgl4es", "libosmesa", "libangle", "libegl_angle",
            "libglfw", "liblwjgl", "libpojav", "libboat", "libmobileglues", "libopenal"
        )
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name
                val lower = entryName.lowercase()
                if (!entry.isDirectory && lower.endsWith(".so") &&
                    (lower.contains("arm64-v8a/") || !lower.contains("/"))
                ) {
                    val baseName = File(entryName).name
                    val baseLower = baseName.lowercase()
                    if (wantedPrefixes.any { baseLower.startsWith(it) }) {
                        val outFile = File(nativeDir, baseName)
                        outFile.outputStream().use { out ->
                            zis.copyTo(out)
                        }
                        outFile.setExecutable(true, false)
                        outFile.setReadable(true, false)
                        count++
                        onLog("[NativeLibs] + $baseName (${outFile.length() / 1024} KB)")
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return count
    }
}
