package com.aether.launcher.core

import android.content.Context
import com.aether.launcher.model.JavaRuntimeOption
import org.json.JSONObject
import java.io.File

class AetherPaths(context: Context) {
    val rootDir: File = File(context.getExternalFilesDir(null) ?: context.filesDir, "aether_data")
    val internalRuntimesDir: File = File(context.filesDir, "runtimes")
    val internalNativeDir: File = File(context.filesDir, "native")
    val internalTmpDir: File = File(context.cacheDir, "tmp")
    val internalJnaDir: File = File(context.cacheDir, "jna")
    val internalLwjglDir: File = File(context.cacheDir, "lwjgl")
    val bundledNativeLibDir: File = File(context.applicationInfo.nativeLibraryDir)
    val minecraftDir: File = File(rootDir, "minecraft")
    val versionsDir: File = File(minecraftDir, "versions")
    val librariesDir: File = File(minecraftDir, "libraries")
    val assetsDir: File = File(minecraftDir, "assets")
    val assetIndexesDir: File = File(assetsDir, "indexes")
    val assetObjectsDir: File = File(assetsDir, "objects")
    val modsDir: File = File(minecraftDir, "mods")
    val controlsDir: File = File(rootDir, "controls")
    val logsDir: File = File(rootDir, "logs")

    fun ensureStructure(): List<String> {
        val dirs = listOf(
            rootDir, internalRuntimesDir, internalNativeDir, internalTmpDir, internalJnaDir, internalLwjglDir, minecraftDir,
            versionsDir, librariesDir, assetsDir,
            assetIndexesDir, assetObjectsDir,
            modsDir, controlsDir, logsDir
        )
        val created = mutableListOf<String>()
        dirs.forEach { dir ->
            if (!dir.exists() && dir.mkdirs()) {
                created.add(dir.name)
            }
        }
        return created
    }

    fun getRuntimeDir(option: JavaRuntimeOption): File = File(internalRuntimesDir, option.folderName)

    fun isRuntimeInstalled(option: JavaRuntimeOption): Boolean {
        val dir = getRuntimeDir(option)
        if (!dir.exists()) return false
        val libJli = File(dir, "lib/jli/libjli.so")
        val libJliAlt = File(dir, "lib/libjli.so")
        val javaBin = File(dir, "bin/java")
        return libJli.exists() || libJliAlt.exists() || javaBin.exists()
    }

    fun getVersionDir(versionId: String): File = File(versionsDir, versionId).apply { mkdirs() }
    fun getVersionJsonFile(versionId: String): File = File(getVersionDir(versionId), "$versionId.json")
    fun getVersionJarFile(versionId: String): File = File(getVersionDir(versionId), "$versionId.jar")
    fun getVersionCompleteMarker(versionId: String): File = File(getVersionDir(versionId), ".complete")
    fun getAssetIndexFile(indexId: String): File = File(assetIndexesDir, "$indexId.json")
    fun getAssetObjectFile(hash: String): File {
        val prefix = hash.take(2)
        val subDir = File(assetObjectsDir, prefix).apply { mkdirs() }
        return File(subDir, hash)
    }

    fun getParentVersionId(versionId: String): String? {
        val jsonFile = getVersionJsonFile(versionId)
        if (!jsonFile.exists()) return null
        return try {
            val json = JSONObject(jsonFile.readText())
            val parent = json.optString("inheritsFrom", "")
            parent.ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    fun isVersionFullyInstalled(versionId: String): Boolean {
        val jsonFile = getVersionJsonFile(versionId)
        if (!jsonFile.exists()) return false

        val parentId = getParentVersionId(versionId)
        return if (parentId != null) {
            val parentReady = getVersionJarFile(parentId).exists() && getVersionJsonFile(parentId).exists()
            parentReady && (getVersionCompleteMarker(versionId).exists() || jsonFile.length() > 100L)
        } else {
            val jarFile = getVersionJarFile(versionId)
            jarFile.exists() && (getVersionCompleteMarker(versionId).exists() || jarFile.length() > 1_000_000L)
        }
    }
}
