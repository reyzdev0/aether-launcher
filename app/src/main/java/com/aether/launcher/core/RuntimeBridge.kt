package com.aether.launcher.core

import com.aether.launcher.model.LaunchConfig
import com.aether.launcher.model.PlayerProfile
import java.io.File

/**
 * Native execution contract for JRE ARM64 + LWJGL3 + Graphics Renderer (LTW, GL4ES, Zink, ANGLE).
 * Hook native JNI .so libraries (libjli.so, liblwjgl.so, libltw.so) into this bridge.
 */
object RuntimeBridge {

    data class EnvironmentSpec(
        val envVars: Map<String, String>,
        val jvmCommand: List<String>,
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

        val env = mutableMapOf(
            "HOME" to paths.rootDir.absolutePath,
            "JAVA_HOME" to runtimeFolder.absolutePath,
            "AETHER_RENDERER" to config.renderer.envKey,
            "LIBGL_ES" to "3",
            "AETHER_RES_SCALE" to config.resolutionScale.toString()
        )

        // Renderer-specific environment flags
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
                "-cp", clientJar.absolutePath,
                "net.minecraft.client.main.Main",
                "--username", profile.username,
                "--version", config.selectedVersion,
                "--gameDir", paths.minecraftDir.absolutePath,
                "--assetsDir", paths.assetsDir.absolutePath,
                "--uuid", profile.uuid,
                "--accessToken", profile.accessToken
            )
        )

        val ready = libJli.exists() && clientJar.exists()
        val hint = when {
            !clientJar.exists() -> "Client JAR (${config.selectedVersion}.jar) belum terunduh."
            !libJli.exists() -> "Native JRE ARM64 belum terpasang di ${runtimeFolder.absolutePath}."
            else -> null
        }

        return EnvironmentSpec(
            envVars = env,
            jvmCommand = jvmArgsList,
            isRuntimeReady = ready,
            missingHint = hint
        )
    }
}
