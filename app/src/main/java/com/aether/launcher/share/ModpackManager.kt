package com.aether.launcher.share

import com.aether.launcher.core.AetherPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Format modpack khusus Aether (.aetherpack).
 *
 * Isi arsip (ZIP biasa):
 *  - manifest.json   : nama, versi Minecraft, loader, daftar mod (+ hash, URL Modrinth)
 *  - config/<path>    : isi folder config
 *  - embedded/NAMA.jar : mod yang tidak ada di Modrinth (hanya pada ekspor file lengkap)
 */
class ModpackManager(private val paths: AetherPaths) {

    companion object {
        const val FORMAT = "aetherpack"
        const val FORMAT_VERSION = 1
        const val MANIFEST = "manifest.json"
        const val MAX_PACK_BYTES = 200L * 1024 * 1024
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val ua = "AetherLauncher/0.6.0"

    data class ModEntry(
        val fileName: String,
        val sha1: String,
        val size: Long,
        val projectId: String?,
        val versionId: String?,
        val url: String?,
        val embedded: Boolean
    )

    data class Manifest(
        val name: String,
        val minecraft: String,
        val loader: String,
        val loaderVersion: String,
        val createdAt: Long,
        val mods: List<ModEntry>
    )

    data class ExportResult(val mods: Int, val embedded: Int, val skipped: Int, val configFiles: Int, val bytes: Long)

    data class ImportResult(
        val manifest: Manifest,
        val installed: Int,
        val failed: List<String>,
        val configFiles: Int,
        val indexAdditions: Map<String, String>
    )

    /** (versi MC, loader, versi loader) untuk instance yang dipilih. */
    fun describeInstance(selectedVersion: String): Triple<String, String, String> {
        val parent = paths.getParentVersionId(selectedVersion)
        return if (parent != null && selectedVersion.contains("fabric", ignoreCase = true)) {
            val loaderVersion = selectedVersion.removePrefix("fabric-loader-").removeSuffix("-$parent")
            Triple(parent, "fabric", loaderVersion)
        } else {
            Triple(parent ?: selectedVersion, "vanilla", "")
        }
    }

    // ------------------------------------------------------------------ Export

    suspend fun export(
        out: OutputStream,
        name: String,
        selectedVersion: String,
        includeJars: Boolean,
        maxConfigBytes: Long,
        onLog: (String) -> Unit
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        try {
            val (mc, loader, loaderVersion) = describeInstance(selectedVersion)
            val jars = paths.modsDir.listFiles { f -> f.isFile && f.name.endsWith(".jar") }?.sortedBy { it.name }.orEmpty()
            onLog("[Modpack] Memeriksa ${jars.size} mod...")

            val hashes = jars.associateWith { sha1Of(it) }
            val known = lookupModrinth(hashes.values.toList())

            val entries = ArrayList<ModEntry>()
            val embeddedFiles = ArrayList<File>()
            var skipped = 0
            for (jar in jars) {
                val h = hashes.getValue(jar)
                val info = known[h]
                if (info != null) {
                    entries.add(ModEntry(jar.name, h, jar.length(), info.first, info.second, info.third, embedded = false))
                } else if (includeJars) {
                    entries.add(ModEntry(jar.name, h, jar.length(), null, null, null, embedded = true))
                    embeddedFiles.add(jar)
                } else {
                    skipped++
                    onLog("[Modpack] ${jar.name} tidak ada di Modrinth, dilewati (kode share tidak membawa file jar).")
                }
            }

            val manifest = Manifest(name.ifBlank { "Aether Pack" }, mc, loader, loaderVersion, System.currentTimeMillis(), entries)
            var written = 0L
            var configCount = 0

            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(manifestToJson(manifest).toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                for (jar in embeddedFiles) {
                    zip.putNextEntry(ZipEntry("embedded/${jar.name}"))
                    jar.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    written += jar.length()
                }

                val configDir = File(paths.minecraftDir, "config")
                if (configDir.isDirectory) {
                    var budget = maxConfigBytes
                    configDir.walkTopDown().filter { it.isFile }.forEach { f ->
                        if (f.length() > 1_000_000L || f.length() > budget) return@forEach
                        val rel = f.relativeTo(paths.minecraftDir).path.replace(File.separatorChar, '/')
                        zip.putNextEntry(ZipEntry(rel))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                        budget -= f.length()
                        written += f.length()
                        configCount++
                    }
                }
            }
            Result.success(ExportResult(entries.size, embeddedFiles.size, skipped, configCount, written))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportToBytes(
        name: String,
        selectedVersion: String,
        onLog: (String) -> Unit
    ): Result<Pair<ByteArray, ExportResult>> {
        val buffer = ByteArrayOutputStream()
        val res = export(buffer, name, selectedVersion, includeJars = false, maxConfigBytes = 1_500_000L, onLog = onLog)
        return res.map { Pair(buffer.toByteArray(), it) }
    }

    /** hash -> (projectId, versionId, url file) untuk jar yang dikenal Modrinth. */
    private fun lookupModrinth(hashes: List<String>): Map<String, Triple<String, String, String>> {
        if (hashes.isEmpty()) return emptyMap()
        return try {
            val body = JSONObject()
                .put("hashes", JSONArray(hashes))
                .put("algorithm", "sha1")
                .toString()
                .toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url("https://api.modrinth.com/v2/version_files")
                .post(body).header("User-Agent", ua).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyMap()
                val root = JSONObject(resp.body?.string().orEmpty())
                val map = HashMap<String, Triple<String, String, String>>()
                val keys = root.keys()
                while (keys.hasNext()) {
                    val hash = keys.next()
                    val v = root.getJSONObject(hash)
                    val files = v.optJSONArray("files") ?: continue
                    for (i in 0 until files.length()) {
                        val f = files.getJSONObject(i)
                        if (f.optJSONObject("hashes")?.optString("sha1", "").equals(hash, ignoreCase = true)) {
                            map[hash] = Triple(v.getString("project_id"), v.getString("id"), f.getString("url"))
                            break
                        }
                    }
                }
                map
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    // ------------------------------------------------------------------ Import

    suspend fun readManifest(bytes: ByteArray): Result<Manifest> = withContext(Dispatchers.IO) {
        try {
            if (bytes.size > MAX_PACK_BYTES) throw IOException("File terlalu besar")
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == MANIFEST) {
                        return@withContext Result.success(parseManifest(String(zip.readBytes(), Charsets.UTF_8)))
                    }
                    entry = zip.nextEntry
                }
            }
            Result.failure(IOException("Bukan file .aetherpack yang valid (manifest.json tidak ada)."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importPack(
        bytes: ByteArray,
        replaceMods: Boolean,
        onLog: (String) -> Unit,
        onProgress: (Float, String) -> Unit
    ): Result<ImportResult> = withContext(Dispatchers.IO) {
        try {
            val manifest = readManifest(bytes).getOrThrow()
            paths.modsDir.mkdirs()
            val mcRoot = paths.minecraftDir.canonicalFile

            if (replaceMods) {
                paths.modsDir.listFiles()?.filter { it.name.endsWith(".jar") || it.name.endsWith(".jar.disabled") }
                    ?.forEach { it.delete() }
            }

            var configCount = 0
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory) {
                        if (name.startsWith("config/")) {
                            val dest = File(paths.minecraftDir, name).canonicalFile
                            if (dest.path.startsWith(mcRoot.path + File.separator)) {
                                dest.parentFile?.mkdirs()
                                dest.outputStream().use { zip.copyTo(it) }
                                configCount++
                            }
                        } else if (name.startsWith("embedded/") && name.endsWith(".jar")) {
                            val dest = File(paths.modsDir, File(name).name)
                            dest.outputStream().use { zip.copyTo(it) }
                        }
                    }
                    entry = zip.nextEntry
                }
            }

            val failed = ArrayList<String>()
            val index = LinkedHashMap<String, String>()
            var installed = 0
            val remote = manifest.mods.filter { !it.embedded }
            remote.forEachIndexed { i, mod ->
                val safeName = File(mod.fileName).name
                onProgress(i.toFloat() / remote.size.coerceAtLeast(1), safeName)
                val dest = File(paths.modsDir, safeName)
                try {
                    if (dest.exists() && mod.sha1.isNotBlank() && sha1Of(dest).equals(mod.sha1, ignoreCase = true)) {
                        installed++
                    } else {
                        val url = mod.url ?: throw IOException("tidak ada URL")
                        download(url, dest, mod.sha1)
                        installed++
                        onLog("[Modpack] Terpasang $safeName")
                    }
                    if (mod.projectId != null) index[mod.projectId] = safeName
                } catch (e: Exception) {
                    failed.add("$safeName (${e.message})")
                }
            }
            installed += manifest.mods.count { it.embedded }
            Result.success(ImportResult(manifest, installed, failed, configCount, index))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------ Kode share (6 digit)

    suspend fun uploadCode(baseUrl: String, bytes: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        try {
            val base = baseUrl.trim().trimEnd('/')
            if (!base.startsWith("http")) throw IOException("URL server share belum diisi.")
            for (attempt in 0 until 6) {
                val code = (100000..999999).random().toString()
                val req = Request.Builder().url("$base/p/$code")
                    .put(bytes.toRequestBody("application/octet-stream".toMediaType()))
                    .header("User-Agent", ua).build()
                client.newCall(req).execute().use { resp ->
                    when (resp.code) {
                        200, 201 -> return@withContext Result.success(code)
                        409 -> Unit
                        413 -> throw IOException("Pack terlalu besar untuk kode share, ekspor sebagai file.")
                        else -> throw IOException("Server share menolak (HTTP ${resp.code})")
                    }
                }
            }
            Result.failure(IOException("Gagal mendapat kode unik, coba lagi."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadCode(baseUrl: String, code: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            val base = baseUrl.trim().trimEnd('/')
            if (!base.startsWith("http")) throw IOException("URL server share belum diisi.")
            if (!code.matches(Regex("""\d{6}"""))) throw IOException("Kode harus 6 digit angka.")
            val req = Request.Builder().url("$base/p/$code").header("User-Agent", ua).build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) throw IOException("Kode tidak ditemukan atau sudah kedaluwarsa.")
                if (!resp.isSuccessful) throw IOException("Server share error (HTTP ${resp.code})")
                Result.success(resp.body?.bytes() ?: throw IOException("Respons kosong"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------ Util

    private fun download(url: String, dest: File, expectedSha1: String) {
        val part = File(dest.parentFile, dest.name + ".part")
        val req = Request.Builder().url(url).header("User-Agent", ua).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("respons kosong")
            part.outputStream().use { body.byteStream().copyTo(it) }
        }
        if (expectedSha1.isNotBlank() && !sha1Of(part).equals(expectedSha1, ignoreCase = true)) {
            part.delete()
            throw IOException("checksum tidak cocok")
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) {
            part.delete()
            throw IOException("gagal menyimpan")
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

    private fun manifestToJson(m: Manifest): JSONObject {
        val mods = JSONArray()
        m.mods.forEach { e ->
            mods.put(
                JSONObject()
                    .put("fileName", e.fileName)
                    .put("sha1", e.sha1)
                    .put("size", e.size)
                    .put("projectId", e.projectId ?: JSONObject.NULL)
                    .put("versionId", e.versionId ?: JSONObject.NULL)
                    .put("url", e.url ?: JSONObject.NULL)
                    .put("embedded", e.embedded)
            )
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("formatVersion", FORMAT_VERSION)
            .put("name", m.name)
            .put("createdAt", m.createdAt)
            .put("minecraft", m.minecraft)
            .put("loader", m.loader)
            .put("loaderVersion", m.loaderVersion)
            .put("mods", mods)
    }

    private fun parseManifest(text: String): Manifest {
        val o = JSONObject(text)
        if (o.optString("format") != FORMAT) throw IOException("Format bukan .aetherpack.")
        if (o.optInt("formatVersion", 0) > FORMAT_VERSION) throw IOException("Pack dibuat dengan versi Aether yang lebih baru.")
        val arr = o.optJSONArray("mods") ?: JSONArray()
        val mods = (0 until arr.length()).map { i ->
            val m = arr.getJSONObject(i)
            ModEntry(
                fileName = m.getString("fileName"),
                sha1 = m.optString("sha1", ""),
                size = m.optLong("size", 0L),
                projectId = if (m.isNull("projectId")) null else m.optString("projectId").ifBlank { null },
                versionId = if (m.isNull("versionId")) null else m.optString("versionId").ifBlank { null },
                url = if (m.isNull("url")) null else m.optString("url").ifBlank { null },
                embedded = m.optBoolean("embedded", false)
            )
        }
        return Manifest(
            name = o.optString("name", "Aether Pack"),
            minecraft = o.getString("minecraft"),
            loader = o.optString("loader", "vanilla"),
            loaderVersion = o.optString("loaderVersion", ""),
            createdAt = o.optLong("createdAt", 0L),
            mods = mods
        )
    }
}
