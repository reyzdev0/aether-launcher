package com.aether.launcher.core

import android.content.Context
import java.io.File

/**
 * Core directory architecture for Aether Launcher.
 * Keeps runtimes, game versions, libraries, assets, mods, and instances isolated and clean.
 */
class AetherPaths(context: Context) {
    val rootDir: File = File(context.filesDir, "aether_data")
    val runtimesDir: File = File(rootDir, "runtimes")
    val minecraftDir: File = File(rootDir, "minecraft")
    val versionsDir: File = File(minecraftDir, "versions")
    val librariesDir: File = File(minecraftDir, "libraries")
    val assetsDir: File = File(minecraftDir, "assets")
    val modsDir: File = File(minecraftDir, "mods")
    val controlsDir: File = File(rootDir, "controls")
    val logsDir: File = File(rootDir, "logs")

    fun ensureStructure(): List<String> {
        val dirs = listOf(
            rootDir, runtimesDir, minecraftDir,
            versionsDir, librariesDir, assetsDir,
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
    fun getInstalledRuntimes(): List<String> =
        runtimesDir.listFiles()?.filter { it.isDirectory }?.map { it.name } ?: emptyList()
}
