package com.aether.launcher.core

import android.content.Context
import android.net.Uri
import android.os.Build
import com.aether.launcher.model.RendererBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class NativeRendererManager(private val paths: AetherPaths) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val nativeDir: File
        get() = paths.internalNativeDir.apply {
            mkdirs()
            // Migrate any .so files from legacy external storage path into internal executable storage
            val legacyExternal = File(paths.rootDir, "native")
            if (legacyExternal.exists() && legacyExternal.isDirectory) {
                legacyExternal.listFiles()?.forEach { f ->
                    if (f.isFile && f.name.endsWith(".so")) {
                        val dest = File(this, f.name)
                        if (!dest.exists() || dest.length() != f.length()) {
                            f.copyTo(dest, overwrite = true)
                            dest.setExecutable(true, false)
                            dest.setReadable(true, false)
                        }
                    }
                }
            }
        }

    fun getInstalledNativeSoNames(): List<String> {
        return nativeDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".so") }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    data class NativeBundleStatus(
        val rendererSo: File,
        val glfwShimSo: File
    )

    private fun preferredAbis(): List<String> {
        val supported = Build.SUPPORTED_ABIS?.toList().orEmpty()
        return if (supported.isNotEmpty()) supported else listOf("arm64-v8a", "armeabi-v7a")
    }

    suspend fun ensureNativeLibrariesReady(
        renderer: RendererBackend,
        onLog: (String) -> Unit
    ): NativeBundleStatus = withContext(Dispatchers.IO) {
        val targetRendererSo = File(nativeDir, renderer.soName)
        val targetGlfwSo = File(nativeDir, "libglfw.so")

        val needRenderer = !targetRendererSo.exists() || targetRendererSo.length() < 1024L
        val needGlfw = !targetGlfwSo.exists() || targetGlfwSo.length() < 1024L

        if (needRenderer || needGlfw) {
            onLog("[NativeLibs] Searching native libraries (${renderer.soName} + libglfw.so) from open-source launcher releases...")
            extractNativeLibsFromGithubApkReleases(onLog)
        }

        ensureGlfwAliases()
        markAllExecutable()

        NativeBundleStatus(rendererSo = targetRendererSo, glfwShimSo = targetGlfwSo)
    }

    suspend fun importNativeBundleFromUri(
        context: Context,
        uri: Uri,
        fileName: String,
        onLog: (String) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        val tempCopy = File(context.cacheDir, "import_native_temp.bin")
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception("Tidak dapat membuka file yang dipilih"))
            val lower = fileName.lowercase()
            var count = 0

            if (lower.endsWith(".so")) {
                stream.use { input ->
                    val dest = File(nativeDir, fileName)
                    dest.outputStream().use { input.copyTo(it) }
                    dest.setExecutable(true, false)
                    dest.setReadable(true, false)
                    count = 1
                    onLog("[NativeLibs] Imported ${dest.name} (${dest.length() / 1024} KB)")
                }
            } else {
                onLog("[NativeLibs] Copying archive (${fileName}) to cache for ZIP inspection...")
                stream.use { input ->
                    tempCopy.outputStream().use { out -> input.copyTo(out) }
                }
                count = extractSoFromLocalZipFile(tempCopy, onLog)
            }

            ensureGlfwAliases()
            markAllExecutable()
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempCopy.delete()
        }
    }

    private fun extractSoFromLocalZipFile(archiveFile: File, onLog: (String) -> Unit): Int {
        var count = 0
        val abis = preferredAbis()
        val chosenAbi = ZipFile(archiveFile).use { zf ->
            val entries = zf.entries().toList()
            val availableAbis = abis.filter { abi ->
                entries.any { !it.isDirectory && it.name.startsWith("lib/$abi/") && it.name.endsWith(".so") }
            }
            availableAbis.firstOrNull()
        }

        onLog("[NativeLibs] Detected device ABIs=${abis.joinToString()} -> Selected APK ABI=${chosenAbi ?: "root"}")

        ZipFile(archiveFile).use { zf ->
            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name
                val lower = name.lowercase()
                if (!lower.endsWith(".so")) continue

                val matchesAbi = if (chosenAbi != null) {
                    name.startsWith("lib/$chosenAbi/")
                } else {
                    !name.contains("/")
                }

                if (matchesAbi) {
                    val baseName = File(name).name
                    val outFile = File(nativeDir, baseName)
                    zf.getInputStream(entry).use { input ->
                        outFile.outputStream().use { out -> input.copyTo(out) }
                    }
                    outFile.setExecutable(true, false)
                    outFile.setReadable(true, false)
                    count++
                    onLog("[NativeLibs] + $baseName (${outFile.length() / 1024} KB)")
                }
            }
        }
        return count
    }

    private fun ensureGlfwAliases() {
        val targetGlfwSo = File(nativeDir, "libglfw.so")
        if (!targetGlfwSo.exists() || targetGlfwSo.length() < 1024L) {
            val candidates = listOf("liblwjgl_glfw.so", "libpojavexec.so", "libboat.so")
            for (cand in candidates) {
                val f = File(nativeDir, cand)
                if (f.exists() && f.length() > 1024L) {
                    f.copyTo(targetGlfwSo, overwrite = true)
                    break
                }
            }
        }
    }

    private fun markAllExecutable() {
        nativeDir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".so")) {
                f.setExecutable(true, false)
                f.setReadable(true, false)
            }
        }
    }

    private fun extractNativeLibsFromGithubApkReleases(onLog: (String) -> Unit) {
        val repos = listOf(
            "MojoLauncherTeam/MojoLauncher",
            "ZalithLauncher/ZalithLauncher",
            "AngelAuraMC/Amethyst-Android"
        )

        for (repo in repos) {
            try {
                onLog("[NativeLibs] Checking $repo releases...")
                val req = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases?per_page=6")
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
                                !name.contains("x86")
                            ) {
                                onLog("[NativeLibs] Streaming .so libs from ${asset.optString("name")}...")
                                val extracted = streamExtractSoFromRemoteZip(url, onLog)
                                if (extracted > 0) {
                                    onLog("[NativeLibs] Extracted $extracted native libraries into ${nativeDir.absolutePath}")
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
        val abis = preferredAbis()
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name
                val lower = entryName.lowercase()
                if (!entry.isDirectory && lower.endsWith(".so") &&
                    (abis.any { lower.contains("$it/") } || !lower.contains("/"))
                ) {
                    val baseName = File(entryName).name
                    val outFile = File(nativeDir, baseName)
                    outFile.outputStream().use { out ->
                        zis.copyTo(out)
                    }
                    outFile.setExecutable(true, false)
                    outFile.setReadable(true, false)
                    count++
                    onLog("[NativeLibs] + $baseName (${outFile.length() / 1024} KB)")
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return count
    }
}
