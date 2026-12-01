package com.aether.launcher.core

import android.content.Context
import java.io.File

/**
 * Core directory architecture for Aether Launcher.
 * Uses external app-specific storage (/Android/data/com.aether.launcher/files/aether_data)
 * so existing Minecraft files (versions, libraries, assets) from other launchers can be copied directly via File Manager.
 */
class AetherPaths(context: Context) {
    val rootDir: File = File(context.getExternalFilesDir(null) ?: context.filesDir, "aether_data")
    val runtimesDir: File = File(rootDir, "runtimes")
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
            rootDir, runtimesDir, minecraftDir,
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

    fun isVersionFullyInstalled(versionId: String): Boolean {
        return getVersionJarFile(versionId).exists() &&
            getVersionJsonFile(versionId).exists() &&
            getVersionCompleteMarker(versionId).exists()
    }
}
