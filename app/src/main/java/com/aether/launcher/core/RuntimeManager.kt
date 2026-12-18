package com.aether.launcher.core

import android.content.Context
import android.net.Uri
import android.os.Build
import com.aether.launcher.model.DownloadStageProgress
import com.aether.launcher.model.JavaRuntimeOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class RuntimeManager(private val context: Context, private val paths: AetherPaths) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun is64BitDevice(): Boolean {
        return Build.SUPPORTED_64_BIT_ABIS?.isNotEmpty() == true
    }

    private fun getPrimaryUrls(option: JavaRuntimeOption): List<String> {
        return when (option) {
            JavaRuntimeOption.JRE_21 -> listOf(
                "https://github.com/MojoLauncher/android-openjdk-build-17-25/releases/download/rolling/jre21-pojav.zip"
            )
            JavaRuntimeOption.JRE_17 -> listOf(
                "https://github.com/MojoLauncher/android-openjdk-build-17-25/releases/download/rolling/jre17-pojav.zip"
            )
            else -> emptyList()
        }
    }

    private fun resolveDynamicUrlsFromGitHub(option: JavaRuntimeOption): List<String> {
        val majorTags = when (option) {
            JavaRuntimeOption.JRE_25 -> listOf("jre25", "jre-25", "jdk25", "java25", "openjdk25")
            JavaRuntimeOption.JRE_21 -> listOf("jre21", "jre-21", "jdk21", "21")
            JavaRuntimeOption.JRE_17 -> listOf("jre17", "jre-17", "jdk17", "17")
            JavaRuntimeOption.JRE_8 -> listOf("jre8", "jre-8", "jdk8", "8")
        }
        val archTokens = if (is64BitDevice()) listOf("arm64", "aarch64") else listOf("arm-", "arm_", "armeabi", "armv7", "arm32")
        val repos = listOf(
            "QuestCraftPlusPlus/android-openjdk-build-multiarch",
            "AngelAuraMC/android-openjdk-build-multiarch",
            "ZalithLauncher/android-openjdk-build-multiarch",
            "mojolauncher/android-openjdk-build-multiarch",
            "PojavLauncherTeam/android-openjdk-build-multiarch"
        )
        val found = mutableListOf<String>()

        for (repo in repos) {
            try {
                val apiUrl = "https://api.github.com/repos/$repo/releases?per_page=30"
                val req = Request.Builder()
                    .url(apiUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "AetherLauncher-Android")
                    .build()

                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val body = res.body?.string() ?: return@use
                        val releases = JSONArray(body)
                        for (i in 0 until releases.length()) {
                            val rel = releases.getJSONObject(i)
                            val tag = rel.optString("tag_name", "").lowercase()
                            val name = rel.optString("name", "").lowercase()
                            val assets = rel.optJSONArray("assets") ?: continue
                            for (j in 0 until assets.length()) {
                                val asset = assets.getJSONObject(j)
                                val assetName = asset.optString("name", "").lowercase()
                                val dlUrl = asset.optString("browser_download_url", "")
                                val isArchive = assetName.endsWith(".tar.xz") || assetName.endsWith(".tar.gz") || assetName.endsWith(".zip")
                                if (dlUrl.isBlank() || !isArchive || assetName.contains("ios") || assetName.contains("x86")) continue

                                val matchesVersion = majorTags.any { t ->
                                    tag.contains(t) || name.contains(t) || assetName.contains(t)
                                }
                                val matchesArch = archTokens.any { assetName.contains(it) } ||
                                    (is64BitDevice() && (assetName == "jre-25.zip" || assetName == "jre-21.zip" || assetName == "jre-17.zip" || assetName == "jre-8.zip" || assetName == "jre.zip"))

                                if (matchesVersion && matchesArch) {
                                    found.add(dlUrl)
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return found.distinct()
    }

    private fun getFallbackUrls(option: JavaRuntimeOption): List<String> {
        // URL kustom untuk JRE 25 (opsional), diisi user di Settings > Java & Memory.
        val customUrl = PrefsManager(context).getSetting("jre25_url").trim()
        return if (is64BitDevice()) {
            when (option) {
                JavaRuntimeOption.JRE_25 -> if (customUrl.startsWith("http")) listOf(customUrl) else emptyList()
                JavaRuntimeOption.JRE_21 -> listOf(
                    "https://github.com/MojoLauncher/android-openjdk-build-17-25/releases/download/rolling/jre21-pojav.zip",
                    "https://github.com/QuestCraftPlusPlus/android-openjdk-build-multiarch/releases/download/jre21-20250404/JRE-21.zip",
                    "https://nightly.link/PojavLauncherTeam/android-openjdk-build-multiarch/actions/runs/8216398145/jre21-aarch64.zip",
                    "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre17-ec28559/jre17-arm64-20210825-release.tar.xz"
                )
                JavaRuntimeOption.JRE_17 -> listOf(
                    "https://github.com/MojoLauncher/android-openjdk-build-17-25/releases/download/rolling/jre17-pojav.zip",
                    "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre17-ec28559/jre17-arm64-20210825-release.tar.xz"
                )
                JavaRuntimeOption.JRE_8 -> listOf(
                    "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre8-pojav/jre8-arm64-20210825-release.tar.xz"
                )
            }
        } else {
            when (option) {
                JavaRuntimeOption.JRE_25 -> emptyList()
                JavaRuntimeOption.JRE_21 -> listOf(
                    "https://github.com/MojoLauncher/android-openjdk-build-17-25/releases/download/rolling/jre21-pojav.zip",
                    "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre17-ec28559/jre17-arm64-20210825-release.tar.xz"
                )
                JavaRuntimeOption.JRE_17 -> listOf(
                    "https://github.com/MojoLauncher/android-openjdk-build-17-25/releases/download/rolling/jre17-pojav.zip",
                    "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre17-ec28559/jre17-arm64-20210825-release.tar.xz"
                )
                JavaRuntimeOption.JRE_8 -> listOf(
                    "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre8-pojav/jre8-arm64-20210825-release.tar.xz"
                )
            }
        }
    }

    suspend fun downloadAndInstallRuntime(
        option: JavaRuntimeOption,
        onLog: (String) -> Unit,
        onProgress: (DownloadStageProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tempArchive = File(context.cacheDir, "${option.folderName}_pkg")
        try {
            if (hasBundledRuntime(option)) {
                return@withContext installBundledRuntime(option, onLog, onProgress)
            }
            onLog("[Runtime] Resolving live ${option.label} release URLs...")
            onProgress(DownloadStageProgress("Resolving ${option.label}", 0.03f, "Querying mirrors...", 0, 1, 0L))

            val primary = getPrimaryUrls(option)
            val urls = (primary + resolveDynamicUrlsFromGitHub(option) + getFallbackUrls(option)).distinct()
            var downloaded = false
            var resolvedFilename = "${option.folderName}.tar.xz"
            var lastError: Exception? = null

            for ((idx, url) in urls.withIndex()) {
                try {
                    onLog("[Runtime] Downloading ${option.label} (Mirror ${idx + 1}/${urls.size})...")
                    onProgress(DownloadStageProgress("Downloading ${option.label}", 0.06f, "Mirror ${idx + 1}", 0, 1, 0L))

                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "AetherLauncher-Android")
                        .build()

                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw Exception("HTTP ${res.code}")
                        val body = res.body ?: throw Exception("Empty response body")
                        val finalUrl = res.request.url.toString().lowercase()
                        resolvedFilename = when {
                            finalUrl.endsWith(".tar.gz") || finalUrl.endsWith(".tgz") -> "${option.folderName}.tar.gz"
                            finalUrl.endsWith(".zip") -> "${option.folderName}.zip"
                            else -> "${option.folderName}.tar.xz"
                        }

                        val totalLen = body.contentLength().coerceAtLeast(1L)
                        var bytesReadTotal = 0L

                        body.byteStream().use { input ->
                            tempArchive.outputStream().use { out ->
                                val buf = ByteArray(16384)
                                var read: Int
                                while (input.read(buf).also { read = it } != -1) {
                                    out.write(buf, 0, read)
                                    bytesReadTotal += read
                                    if (bytesReadTotal % (256 * 1024) < 16384) {
                                        val dlRatio = if (body.contentLength() > 0) {
                                            (bytesReadTotal.toFloat() / totalLen.toFloat()).coerceIn(0f, 1f)
                                        } else {
                                            ((bytesReadTotal % (45 * 1024 * 1024)).toFloat() / (45 * 1024 * 1024).toFloat()).coerceIn(0.1f, 0.9f)
                                        }
                                        onProgress(
                                            DownloadStageProgress(
                                                stageName = "Downloading ${option.label}",
                                                overallProgress = 0.06f + dlRatio * 0.64f,
                                                currentFileLabel = "${bytesReadTotal / (1024 * 1024)} MB downloaded",
                                                completedCount = 0,
                                                totalCount = 1,
                                                downloadedBytes = bytesReadTotal
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    downloaded = true
                    break
                } catch (e: Exception) {
                    lastError = e
                    onLog("[Runtime] Mirror ${idx + 1} failed (${e.message}), trying next...")
                }
            }

            if (!downloaded) {
                val hint = if (option == JavaRuntimeOption.JRE_25) {
                    "Belum ketemu build ${option.label} Android otomatis. Pakai tombol Import (arsip .tar.xz/.zip) atau isi URL kustom di Settings > Java & Memory."
                } else {
                    "All runtime download mirrors failed"
                }
                return@withContext Result.failure(lastError ?: Exception(hint))
            }

            onLog("[Runtime] Extracting ${option.label} ($resolvedFilename) to internal executable storage...")
            onProgress(DownloadStageProgress("Extracting ${option.label}", 0.75f, "Unpacking binaries...", 0, 1, tempArchive.length()))

            extractArchiveToRuntimeDir(
                inputStream = tempArchive.inputStream(),
                fileName = resolvedFilename,
                option = option,
                onLog = onLog
            )

            tempArchive.delete()
            onProgress(DownloadStageProgress("Runtime Ready", 1.0f, "${option.label} Installed", 1, 1, 0L))
            onLog("[Done] ${option.label} installed & executable permissions set!")
            Result.success(Unit)
        } catch (e: Exception) {
            tempArchive.delete()
            Result.failure(e)
        }
    }

    suspend fun importRuntimeFromUri(
        uri: Uri,
        fileName: String,
        option: JavaRuntimeOption,
        onLog: (String) -> Unit,
        onProgress: (DownloadStageProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onLog("[Runtime] Importing $fileName for ${option.label}...")
            onProgress(DownloadStageProgress("Importing ${option.label}", 0.35f, fileName, 0, 1, 0L))

            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception("Cannot open selected archive"))

            stream.use { input ->
                extractArchiveToRuntimeDir(
                    inputStream = input,
                    fileName = fileName,
                    option = option,
                    onLog = onLog
                )
            }

            onProgress(DownloadStageProgress("Runtime Ready", 1.0f, "${option.label} Imported", 1, 1, 0L))
            onLog("[Done] ${option.label} imported & verified!")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractArchiveToRuntimeDir(
        inputStream: InputStream,
        fileName: String,
        option: JavaRuntimeOption,
        onLog: (String) -> Unit
    ) {
        val targetDir = paths.getRuntimeDir(option)
        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        targetDir.mkdirs()

        val buffered = BufferedInputStream(inputStream)
        buffered.mark(16)
        val header = ByteArray(6)
        val readHeader = buffered.read(header)
        buffered.reset()

        val isZipMagic = readHeader >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
        val isGzipMagic = readHeader >= 2 && header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()
        val lowerName = fileName.lowercase()

        if (isZipMagic || lowerName.endsWith(".zip")) {
            ZipInputStream(buffered).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { zis.copyTo(it) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            // Paket "split" gaya Pojav/Mojo: universal.tar.xz + bin-<arch>.tar.xz di dalam zip.
            if (File(targetDir, "universal.tar.xz").exists()) {
                installSplitPackage(targetDir, option, onLog)
                return
            }
            // If the ZIP wrapped an inner .tar.xz / .tar.gz archive (e.g. GitHub Actions artifact zip), unpack it!
            val innerTar = targetDir.listFiles()?.firstOrNull {
                it.isFile && (it.name.endsWith(".tar.xz") || it.name.endsWith(".tar.gz") || it.name.endsWith(".tgz"))
            }
            if (innerTar != null) {
                val innerTemp = File(context.cacheDir, "inner_${innerTar.name}")
                innerTar.copyTo(innerTemp, overwrite = true)
                extractArchiveToRuntimeDir(innerTemp.inputStream(), innerTemp.name, option, onLog)
                innerTemp.delete()
                return
            }
        } else {
            val decompressed: InputStream = when {
                isGzipMagic || lowerName.endsWith(".tar.gz") || lowerName.endsWith(".tgz") -> GzipCompressorInputStream(buffered)
                else -> XZCompressorInputStream(buffered)
            }

            TarArchiveInputStream(decompressed).use { tis ->
                var entry = tis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else if (!entry.isSymbolicLink) {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { tis.copyTo(it) }
                    }
                    entry = tis.nextEntry
                }
            }
        }

        flattenSingleRootFolderIfNeeded(targetDir)
        val execCount = markBinariesExecutable(targetDir)
        onLog("[Runtime] Marked $execCount native binaries & shared libraries executable (+x).")
        validateAndroidElfCompatibility(targetDir, option)
    }

    // ---------------------------------------------------------------------------------------
    // Runtime format split (universal + bin-<arch>) dan runtime bawaan APK
    // ---------------------------------------------------------------------------------------

    private fun bundledAssetDir(option: JavaRuntimeOption) = "runtimes/jre${option.major}"

    private fun bundledParts(option: JavaRuntimeOption): List<String> = try {
        context.assets.list(bundledAssetDir(option))?.toList().orEmpty()
    } catch (_: Exception) {
        emptyList()
    }

    fun hasBundledRuntime(option: JavaRuntimeOption): Boolean = bundledParts(option).contains("universal.tar.xz")

    /** Pilih bin-<arch>.tar.xz yang cocok dengan ABI perangkat (urutan preferensi sistem). */
    private fun pickArchPart(available: Collection<String>): String? {
        for (abi in Build.SUPPORTED_ABIS) {
            val name = when (abi) {
                "arm64-v8a" -> "bin-arm64.tar.xz"
                "armeabi-v7a" -> "bin-arm.tar.xz"
                "x86_64" -> "bin-x86_64.tar.xz"
                "x86" -> "bin-x86.tar.xz"
                else -> null
            }
            if (name != null && available.contains(name)) return name
        }
        return null
    }

    private fun installBundledRuntime(
        option: JavaRuntimeOption,
        onLog: (String) -> Unit,
        onProgress: (DownloadStageProgress) -> Unit
    ): Result<Unit> {
        return try {
            val dir = bundledAssetDir(option)
            val archPart = pickArchPart(bundledParts(option))
                ?: return Result.failure(Exception("Runtime bawaan ${option.label} tidak punya build untuk ABI perangkat ini."))

            onLog("[Runtime] Memasang ${option.label} bawaan APK ($archPart)...")
            val target = paths.getRuntimeDir(option)
            if (target.exists()) target.deleteRecursively()
            target.mkdirs()

            listOf("universal.tar.xz", archPart).forEachIndexed { i, name ->
                onProgress(DownloadStageProgress("Installing ${option.label}", 0.15f + 0.4f * i, name, i, 2, 0L))
                context.assets.open("$dir/$name").use { untarInto(it, name, target) }
            }

            onProgress(DownloadStageProgress("Finalizing ${option.label}", 0.9f, "Setting permissions", 1, 1, 0L))
            finishRuntimeInstall(target, option, onLog)
            onProgress(DownloadStageProgress("Runtime Ready", 1.0f, "${option.label} Installed", 1, 1, 0L))
            onLog("[Done] ${option.label} terpasang dari APK (tanpa download).")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun installSplitPackage(targetDir: File, option: JavaRuntimeOption, onLog: (String) -> Unit) {
        val parts = targetDir.listFiles()?.filter { it.isFile && it.name.endsWith(".tar.xz") }.orEmpty()
        val archName = pickArchPart(parts.map { it.name })
            ?: throw Exception("Paket runtime ini tidak punya build untuk ABI perangkat (${Build.SUPPORTED_ABIS.joinToString()}).")
        val universalTmp = File(context.cacheDir, "split_universal.tar.xz")
        val archTmp = File(context.cacheDir, "split_arch.tar.xz")
        try {
            File(targetDir, "universal.tar.xz").copyTo(universalTmp, overwrite = true)
            File(targetDir, archName).copyTo(archTmp, overwrite = true)
            targetDir.deleteRecursively()
            targetDir.mkdirs()
            onLog("[Runtime] Paket split terdeteksi: universal + $archName")
            universalTmp.inputStream().use { untarInto(it, universalTmp.name, targetDir) }
            archTmp.inputStream().use { untarInto(it, archTmp.name, targetDir) }
        } finally {
            universalTmp.delete()
            archTmp.delete()
        }
        finishRuntimeInstall(targetDir, option, onLog)
    }

    private fun finishRuntimeInstall(targetDir: File, option: JavaRuntimeOption, onLog: (String) -> Unit) {
        flattenSingleRootFolderIfNeeded(targetDir)
        val execCount = markBinariesExecutable(targetDir)
        onLog("[Runtime] Marked $execCount native binaries & shared libraries executable (+x).")
        validateAndroidElfCompatibility(targetDir, option)
    }

    /** Ekstrak tar.xz / tar.gz ke [dest] tanpa menghapus isi yang sudah ada (untuk menggabungkan beberapa bagian). */
    private fun untarInto(input: InputStream, fileName: String, dest: File) {
        val buffered = BufferedInputStream(input)
        val lower = fileName.lowercase()
        val decompressed: InputStream =
            if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) GzipCompressorInputStream(buffered)
            else XZCompressorInputStream(buffered)
        val root = dest.canonicalFile

        TarArchiveInputStream(decompressed).use { tis ->
            var entry = tis.nextEntry
            while (entry != null) {
                val out = File(dest, entry.name).canonicalFile
                if (out.path.startsWith(root.path)) {
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else if (!entry.isSymbolicLink) {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { tis.copyTo(it) }
                    }
                }
                entry = tis.nextEntry
            }
        }
    }

    private fun flattenSingleRootFolderIfNeeded(targetDir: File) {
        val children = targetDir.listFiles() ?: return
        if (children.size == 1 && children[0].isDirectory) {
            val nested = children[0]
            if (File(nested, "bin").exists() || File(nested, "lib").exists()) {
                nested.listFiles()?.forEach { item ->
                    item.renameTo(File(targetDir, item.name))
                }
                nested.delete()
            }
        }
    }

    private fun markBinariesExecutable(dir: File): Int {
        var count = 0
        dir.walkTopDown().forEach { file ->
            if (file.isFile) {
                val inBin = file.parentFile?.name == "bin"
                val isSo = file.name.endsWith(".so") || file.name.contains(".so.")
                if (inBin || isSo) {
                    file.setExecutable(true, false)
                    file.setReadable(true, false)
                    count++
                }
            }
        }
        return count
    }

    private fun validateAndroidElfCompatibility(targetDir: File, option: JavaRuntimeOption) {
        val libJli = File(targetDir, "lib/jli/libjli.so").takeIf { it.exists() }
            ?: File(targetDir, "lib/libjli.so").takeIf { it.exists() }
            ?: return
        val bytes = libJli.readBytes()
        val rawAscii = String(bytes, Charsets.ISO_8859_1)
        if (rawAscii.contains("libdl.so.2") || rawAscii.contains("libc.so.6")) {
            targetDir.deleteRecursively()
            throw Exception("${option.label} archive is Desktop Linux glibc (requires libdl.so.2), not Android OpenJDK! Please click Download ${option.label} again to fetch the Android build.")
        }
    }
}
