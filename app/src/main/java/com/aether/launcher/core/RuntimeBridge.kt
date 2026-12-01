package com.aether.launcher.core

import com.aether.launcher.model.LaunchConfig
import com.aether.launcher.model.PlayerProfile
import org.json.JSONObject
import java.io.File

/**
 * Native execution contract for JRE ARM64 + LWJGL3 + Graphics Renderer (LTW, GL4ES, Zink, ANGLE).
 * Automatically builds the full classpath from downloaded libraries + client.jar.
 */
object RuntimeBridge {

    data class EnvironmentSpec(
        val envVars: Map<String, String>,
        val jvmCommand: List<String>,
        val libraryCount: Int,
        val assetIndexId: String,
        val isRuntimeReady: Boolean,
        val missingHint: String?
    )

    fun buildEnvironment(
        paths: AetherPaths,
        config: LaunchConfig,
        profile: PlayerProfile
    ): EnvironmentSpec {
        val runtimeFolder = File(paths.runtimesDir, config.javaRuntime.folderName)
        val libJli = File(runtimeFolder, "lib/jli/libjli.so")
        val clientJar = paths.getVersionJarFile(config.selectedVersion)
        val versionJsonFile = paths.getVersionJsonFile(config.selectedVersion)

        val classpathEntries = mutableListOf<String>()
        var assetIndexId = "legacy"
        var mainClass = "net.minecraft.client.main.Main"

        if (versionJsonFile.exists()) {
            try {
                val root = JSONObject(versionJsonFile.readText())
                mainClass = root.optString("mainClass", mainClass)
                assetIndexId = root.optJSONObject("assetIndex")?.optString("id", "legacy") ?: "legacy"

                val libs = root.optJSONArray("libraries")
                if (libs != null) {
                    for (i in 0 until libs.length()) {
                        val libObj = libs.getJSONObject(i)
                        if (!isRuleAllowed(libObj)) continue
                        val artifact = libObj.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
                        val relPath = artifact.optString("path", "")
                        if (relPath.isNotEmpty()) {
                            val libFile = File(paths.librariesDir, relPath)
                            if (libFile.exists()) {
                                classpathEntries.add(libFile.absolutePath)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val libCount = classpathEntries.size
        classpathEntries.add(clientJar.absolutePath)
        val fullClasspath = classpathEntries.joinToString(":")

        val env = mutableMapOf(
            "HOME" to paths.rootDir.absolutePath,
            "JAVA_HOME" to runtimeFolder.absolutePath,
            "AETHER_RENDERER" to config.renderer.envKey,
            "LIBGL_ES" to "3",
            "AETHER_RES_SCALE" to config.resolutionScale.toString()
        )

        when (config.renderer.envKey) {
            "LTW" -> {
                env["POJAV_RENDERER"] = "opengles3_ltw"
                env["LTW_USE_GLES3"] = "1"
            }
            "ZINK" -> {
                env["POJAV_RENDERER"] = "vulkan_zink"
                env["MESA_GL_VERSION_OVERRIDE"] = "4.6"
            }
            "GL4ES" -> {
                env["POJAV_RENDERER"] = "opengles2"
                env["LIBGL_MIPMAP"] = "3"
            }
            "ANGLE" -> {
                env["POJAV_RENDERER"] = "opengles3_angle"
            }
        }

        val jvmArgsList = mutableListOf(
            "-Xms${minOf(512, config.ramAllocationMb)}M",
            "-Xmx${config.ramAllocationMb}M",
            "-Djava.library.path=${paths.rootDir.absolutePath}/native",
            "-Dorg.lwjgl.opengl.libname=${config.renderer.soName}"
        )
        jvmArgsList.addAll(config.jvmArgs.split(" ").filter { it.isNotBlank() })
        jvmArgsList.addAll(
            listOf(
                "-cp", fullClasspath,
                mainClass,
                "--username", profile.username,
                "--version", config.selectedVersion,
                "--gameDir", paths.minecraftDir.absolutePath,
                "--assetsDir", paths.assetsDir.absolutePath,
                "--assetIndex", assetIndexId,
                "--uuid", profile.uuid,
                "--accessToken", profile.accessToken
            )
        )

        val ready = libJli.exists() && clientJar.exists()
        val hint = when {
            !clientJar.exists() -> "Client JAR (${config.selectedVersion}.jar) belum terunduh."
            !libJli.exists() -> "Game files siap ($libCount libs + assets)! Menunggu Native JRE ARM64 di ${runtimeFolder.name}."
            else -> null
        }

        return EnvironmentSpec(
            envVars = env,
            jvmCommand = jvmArgsList,
            libraryCount = libCount,
            assetIndexId = assetIndexId,
            isRuntimeReady = ready,
            missingHint = hint
        )
    }

    fun isRuleAllowed(libObj: JSONObject): Boolean {
        val rules = libObj.optJSONArray("rules") ?: return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.getJSONObject(i)
            val action = rule.optString("action", "allow")
            val osObj = rule.optJSONObject("os")
            val matches = if (osObj == null) {
                true
            } else {
                val osName = osObj.optString("name", "")
                // On Android (Linux kernel), Mojang 'linux' Java libraries are compatible; skip windows/osx natives
                osName.equals("linux", ignoreCase = true)
            }
            if (matches) {
                allowed = (action == "allow")
            }
        }
        return allowed
    }
}
