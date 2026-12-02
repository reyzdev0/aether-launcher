package com.aether.launcher.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.aether.launcher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class RemoteAppRelease(
    val tagName: String,
    val versionName: String,
    val parsedVersionCode: Int,
    val title: String,
    val releaseNotes: String,
    val publishedAt: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val isNewer: Boolean
)

class SelfUpdater(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val repoOwner = "reyzdev0"
    private val repoName = "aether-launcher"

    suspend fun checkForUpdate(): Result<RemoteAppRelease?> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repoOwner/$repoName/releases?per_page=5")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AetherLauncher-SelfUpdater")
                .build()

            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext Result.failure(Exception("GitHub API HTTP ${res.code}"))
                }
                val arr = JSONArray(res.body?.string() ?: "[]")
                for (i in 0 until arr.length()) {
                    val rel = arr.getJSONObject(i)
                    if (rel.optBoolean("draft", false)) continue
                    val assets = rel.optJSONArray("assets") ?: continue
                    var apkUrl = ""
                    var apkSize = 0L
                    for (j in 0 until assets.length()) {
                        val a = assets.getJSONObject(j)
                        val name = a.optString("name", "").lowercase()
                        if (name.endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "")
                            apkSize = a.optLong("size", 0L)
                            break
                        }
                    }
                    if (apkUrl.isBlank()) continue

                    val tag = rel.optString("tag_name", "v0.0.0")
                    val title = rel.optString("name", tag).ifBlank { tag }
                    val notes = rel.optString("body", "").ifBlank { "Pembaruan Aether Launcher tersedia di GitHub Releases." }
                    val pubDate = rel.optString("published_at", "").take(10)
                    val remoteCode = parseSemverToScore(tag)
                    val localCode = parseSemverToScore(BuildConfig.VERSION_NAME)
                    val isNewer = remoteCode > localCode

                    return@withContext Result.success(
                        RemoteAppRelease(
                            tagName = tag,
                            versionName = if (tag.startsWith("v")) tag else "v$tag",
                            parsedVersionCode = remoteCode,
                            title = title,
                            releaseNotes = notes,
                            publishedAt = pubDate,
                            apkDownloadUrl = apkUrl,
                            apkSizeBytes = apkSize,
                            isNewer = isNewer
                        )
                    )
                }
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadAndInstallApk(
        release: RemoteAppRelease,
        onProgress: (Float, String) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "apk_updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val outApk = File(updatesDir, "AetherLauncher-${release.versionName}.apk")

            onProgress(0.05f, "Connecting to GitHub Release...")
            val req = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "AetherLauncher-SelfUpdater")
                .build()

            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw Exception("Download failed: HTTP ${res.code}")
                val body = res.body ?: throw Exception("Empty APK stream")
                val total = (body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes).coerceAtLeast(1L)
                var downloaded = 0L

                body.byteStream().use { input ->
                    outApk.outputStream().use { out ->
                        val buf = ByteArray(16384)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            out.write(buf, 0, read)
                            downloaded += read
                            if (downloaded % (131072) < 16384) {
                                val pct = (downloaded.toFloat() / total.toFloat()).coerceIn(0.05f, 0.98f)
                                onProgress(pct, "Downloading APK (${downloaded / (1024 * 1024)} MB / ${total / (1024 * 1024)} MB)...")
                            }
                        }
                    }
                }
            }

            onProgress(1.0f, "Opening Android Package Installer...")
            withContext(Dispatchers.Main) {
                triggerAndroidPackageInstaller(outApk)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun triggerAndroidPackageInstaller(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
                return
            }
        }

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }

    private fun parseSemverToScore(ver: String): Int {
        val nums = Regex("\\d+").findAll(ver).map { it.value.toIntOrNull() ?: 0 }.toList()
        val major = nums.getOrElse(0) { 0 }
        val minor = nums.getOrElse(1) { 0 }
        val patch = nums.getOrElse(2) { 0 }
        val build = nums.getOrElse(3) { 0 }
        return major * 1_000_000 + minor * 10_000 + patch * 100 + build
    }
}
