package com.aether.launcher.core

import com.aether.launcher.model.RendererBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

class NativeRendererManager(private val paths: AetherPaths) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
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

        if (!targetRendererSo.exists() || targetRendererSo.length() < 1024L) {
            onLog("[NativeLibs] Searching ${renderer.soName} (${renderer.shortName}) ARM64 binary from GitHub mirrors...")
            downloadAssetMatching(
                keywords = listOf(renderer.soName.lowercase(), renderer.shortName.lowercase()),
                destFile = targetRendererSo,
                onLog = onLog
            )
        }

        if (!targetGlfwSo.exists() || targetGlfwSo.length() < 1024L) {
            onLog("[NativeLibs] Searching Android LWJGL/GLFW bridge (libglfw.so / liblwjgl_glfw.so)...")
            downloadAssetMatching(
                keywords = listOf("libglfw.so", "liblwjgl_glfw.so", "libpojavexec.so"),
                destFile = targetGlfwSo,
                onLog = onLog
            )
        }

        targetRendererSo.takeIf { it.exists() }?.setExecutable(true, false)
        targetGlfwSo.takeIf { it.exists() }?.setExecutable(true, false)

        NativeBundleStatus(rendererSo = targetRendererSo, glfwShimSo = targetGlfwSo)
    }

    private fun downloadAssetMatching(
        keywords: List<String>,
        destFile: File,
        onLog: (String) -> Unit
    ): Boolean {
        val repos = listOf(
            "PojavLauncherTeam/PojavLauncher",
            "AngelAuraMC/Amethyst-Android",
            "ZalithLauncher/ZalithLauncher"
        )

        for (repo in repos) {
            try {
                val req = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases?per_page=10")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "AetherLauncher-Android")
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val arr = JSONArray(res.body?.string() ?: return@use)
                    for (i in 0 until arr.length()) {
                        val assets = arr.getJSONObject(i).optJSONArray("assets") ?: continue
                        for (j in 0 until assets.length()) {
                            val asset = assets.getJSONObject(j)
                            val name = asset.optString("name", "").lowercase()
                            val url = asset.optString("browser_download_url", "")
                            if (url.isNotBlank() && name.endsWith(".so") && keywords.any { name.contains(it) }) {
                                onLog("[NativeLibs] Downloading ${asset.optString("name")}...")
                                if (downloadRawFile(url, destFile)) {
                                    onLog("[NativeLibs] Installed ${destFile.name} (${destFile.length() / 1024} KB)")
                                    return true
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        onLog("[NativeLibs] Note: ${destFile.name} not found in online releases; you can also drop ${destFile.name} into ${nativeDir.absolutePath}")
        return false
    }

    private fun downloadRawFile(url: String, destFile: File): Boolean {
        return try {
            val req = Request.Builder().url(url).header("User-Agent", "AetherLauncher-Android").build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return false
                val body = res.body ?: return false
                destFile.outputStream().use { out ->
                    body.byteStream().copyTo(out)
                }
                destFile.exists() && destFile.length() > 1024L
            }
        } catch (_: Exception) {
            false
        }
    }
}
