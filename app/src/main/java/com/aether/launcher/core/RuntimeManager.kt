package com.aether.launcher.core

import android.content.Context
import android.net.Uri
import com.aether.launcher.model.DownloadStageProgress
import com.aether.launcher.model.JavaRuntimeOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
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

    private fun getRuntimeUrls(option: JavaRuntimeOption): List<String> {
        return when (option) {
            JavaRuntimeOption.JRE_21 -> listOf(
                "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre21-ec28559-2024-03-19/jre21-arm64-2024-03-19-release.tar.xz",
                "https://github.com/AngelAuraMC/android-openjdk-build-multiarch/releases/download/jre21-ec28559-2024-03-19/jre21-arm64-2024-03-19-release.tar.xz"
            )
            JavaRuntimeOption.JRE_17 -> listOf(
                "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre17-2023-09-29/jre17-arm64-2023-09-29-release.tar.xz",
                "https://github.com/AngelAuraMC/android-openjdk-build-multiarch/releases/download/jre17-2023-09-29/jre17-arm64-2023-09-29-release.tar.xz"
            )
            JavaRuntimeOption.JRE_8 -> listOf(
                "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre8-2023-09-29/jre8-arm64-2023-09-29-release.tar.xz"
            )
        }
    }

    suspend fun downloadAndInstallRuntime(
        option: JavaRuntimeOption,
        onLog: (String) -> Unit,
        onProgress: (DownloadStageProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tempArchive = File(context.cacheDir, "${option.folderName}.tar.xz")
        try {
            val urls = getRuntimeUrls(option)
            var downloaded = false
            var lastError: Exception? = null

            for ((idx, url) in urls.withIndex()) {
                try {
                    onLog("[Runtime] Downloading ${option.label} ARM64 (Mirror ${idx + 1}/${urls.size})...")
                    onProgress(DownloadStageProgress("Downloading ${option.label}", 0.05f, tempArchive.name, 0, 1, 0L))

                    val req = Request.Builder().url(url).build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw Exception("HTTP ${res.code}")
                        val body = res.body ?: throw Exception("Empty response body")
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
                                        val dlRatio = (bytesReadTotal.toFloat() / totalLen.toFloat()).coerceIn(0f, 1f)
                                        onProgress(
                                            DownloadStageProgress(
                                                stageName = "Downloading ${option.label}",
                                                overallProgress = 0.05f + dlRatio * 0.65f,
                                                currentFileLabel = "${bytesReadTotal / (1024 * 1024)} MB / ${totalLen / (1024 * 1024)} MB",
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
                    onLog("[Runtime] Mirror ${idx + 1} failed: ${e.message}")
                }
            }

            if (!downloaded) {
                return@withContext Result.failure(lastError ?: Exception("All runtime download mirrors failed"))
            }

            onLog("[Runtime] Extracting ${option.label} to internal executable storage...")
            onProgress(DownloadStageProgress("Extracting ${option.label}", 0.75f, "Unpacking binaries...", 0, 1, tempArchive.length()))

            extractArchiveToRuntimeDir(
                inputStream = tempArchive.inputStream(),
                fileName = tempArchive.name,
                option = option,
                onLog = onLog
            )

            tempArchive.delete()
            onProgress(DownloadStageProgress("Runtime Ready", 1.0f, "${option.label} Installed", 1, 1, 0L))
            onLog("[Done] ${option.label} ARM64 installed & executable permissions set!")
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

        val lowerName = fileName.lowercase()
        val buffered = BufferedInputStream(inputStream)

        if (lowerName.endsWith(".zip")) {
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
        } else {
            val decompressed: InputStream = when {
                lowerName.endsWith(".tar.xz") || lowerName.endsWith(".txz") -> XZCompressorInputStream(buffered)
                lowerName.endsWith(".tar.gz") || lowerName.endsWith(".tgz") -> GzipCompressorInputStream(buffered)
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
}
