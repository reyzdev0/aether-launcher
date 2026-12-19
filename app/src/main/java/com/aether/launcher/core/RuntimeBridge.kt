package com.aether.launcher.core

import com.aether.launcher.model.AccountType
import com.aether.launcher.model.JavaRuntimeOption
import com.aether.launcher.model.LaunchConfig
import com.aether.launcher.model.PlayerProfile
import java.util.UUID
import org.json.JSONObject
import java.io.File

object RuntimeBridge {

    data class EnvironmentSpec(
        val envVars: Map<String, String>,
        val jvmCommand: List<String>,
        val libraryCount: Int,
        val assetIndexId: String,
        val mainClass: String,
        val effectiveJarVersion: String,
        val isRuntimeReady: Boolean,
        val missingHint: String?,
        val runtime: JavaRuntimeOption = JavaRuntimeOption.JRE_21,
        val notes: List<String> = emptyList()
    )

    /** UUID offline standar Minecraft (sama dengan yang dihitung server mode offline). */
    fun offlineUuid(username: String): String =
        UUID.nameUUIDFromBytes("OfflinePlayer:$username".toByteArray(Charsets.UTF_8)).toString()

    fun authlibInjectorJar(paths: AetherPaths): File = File(File(paths.rootDir, "authlib"), "authlib-injector.jar")

    fun buildEnvironment(
        paths: AetherPaths,
        config: LaunchConfig,
        profile: PlayerProfile
    ): EnvironmentSpec {
        val resolution = RuntimeResolver.resolve(paths, config)
        val runtime = resolution.option
        val notes = mutableListOf(resolution.note)
        val runtimeFolder = paths.getRuntimeDir(runtime)
        val libJli = File(runtimeFolder, "lib/jli/libjli.so").takeIf { it.exists() }
            ?: File(runtimeFolder, "lib/libjli.so")
        val javaBin = File(runtimeFolder, "bin/java")
        val selectedJsonFile = paths.getVersionJsonFile(config.selectedVersion)

        val classpathSet = linkedSetOf<String>()
        var assetIndexId = "legacy"
        var mainClass = "net.minecraft.client.main.Main"
        var effectiveJarVersion = config.selectedVersion

        if (selectedJsonFile.exists()) {
            try {
                val childRoot = JSONObject(selectedJsonFile.readText())
                val parentId = childRoot.optString("inheritsFrom", "").ifBlank { null }

                if (parentId != null) {
                    effectiveJarVersion = parentId
                    val parentJsonFile = paths.getVersionJsonFile(parentId)
                    if (parentJsonFile.exists()) {
                        val parentRoot = JSONObject(parentJsonFile.readText())
                        mainClass = parentRoot.optString("mainClass", mainClass)
                        assetIndexId = parentRoot.optJSONObject("assetIndex")?.optString("id", "legacy") ?: "legacy"
                        collectLibrariesFromJson(parentRoot, paths, classpathSet)
                    }
                }

                mainClass = childRoot.optString("mainClass", mainClass)
                childRoot.optJSONObject("assetIndex")?.optString("id")?.takeIf { it.isNotBlank() }?.let {
                    assetIndexId = it
                }
                collectLibrariesFromJson(childRoot, paths, classpathSet)
            } catch (_: Exception) {
            }
        }

        val clientJar = paths.getVersionJarFile(effectiveJarVersion)
        val libCount = classpathSet.size
        classpathSet.add(clientJar.absolutePath)
        val fullClasspath = classpathSet.joinToString(":")

        paths.ensureStructure()
        val env = mutableMapOf(
            "HOME" to paths.rootDir.absolutePath,
            "TMPDIR" to paths.internalTmpDir.absolutePath,
            "JAVA_HOME" to runtimeFolder.absolutePath,
            "LD_LIBRARY_PATH" to "${runtimeFolder.absolutePath}/lib:${runtimeFolder.absolutePath}/lib/jli:${paths.internalNativeDir.absolutePath}",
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

        val customGlfwFile = File(paths.internalNativeDir, "libglfw.so")
        val bundledGlfwFile = File(paths.bundledNativeLibDir, "libglfw.so")
        val resolvedGlfwPath = when {
            customGlfwFile.exists() -> customGlfwFile.absolutePath
            bundledGlfwFile.exists() -> bundledGlfwFile.absolutePath
            else -> "libglfw.so"
        }

        val customRendererFile = File(paths.internalNativeDir, config.renderer.soName)
        val bundledRendererFile = File(paths.bundledNativeLibDir, config.renderer.soName)
        val resolvedRendererPath = when {
            customRendererFile.exists() -> customRendererFile.absolutePath
            bundledRendererFile.exists() -> bundledRendererFile.absolutePath
            else -> config.renderer.soName
        }

        val jvmArgsList = mutableListOf(
            "-Xms256M",
            "-Xmx${config.ramAllocationMb}M",
            "-XX:MaxMetaspaceSize=256M",
            "-XX:ReservedCodeCacheSize=128M",
            "-XX:+AllowUserSignalHandlers",
            "-XX:ErrorFile=${File(paths.logsDir, "hs_err_%p.log").absolutePath}",
            // Log startup JVM ke file: kalau JVM gagal dibuat, baris terakhirnya menunjukkan tahap yang gagal.
            "-Xlog:gc=info,os=info,pagesize=info:file=${File(paths.logsDir, "jvm_boot.log").absolutePath}:uptime,tags",
            "-Djava.home=${runtimeFolder.absolutePath}",
            "-Djava.io.tmpdir=${paths.internalTmpDir.absolutePath}",
            "-Djna.tmpdir=${paths.internalJnaDir.absolutePath}",
            "-Djava.library.path=${paths.internalNativeDir.absolutePath}:${paths.bundledNativeLibDir.absolutePath}:${runtimeFolder.absolutePath}/lib:${runtimeFolder.absolutePath}/lib/jli",
            "-Dorg.lwjgl.librarypath=${paths.internalNativeDir.absolutePath}:${paths.bundledNativeLibDir.absolutePath}",
            "-Dorg.lwjgl.system.SharedLibraryExtractPath=${paths.internalLwjglDir.absolutePath}",
            "-Dorg.lwjgl.system.allocator=system",
            "-Dorg.lwjgl.glfw.libname=$resolvedGlfwPath",
            "-Dorg.lwjgl.opengl.libname=$resolvedRendererPath",
            "-Dorg.lwjgl.util.Debug=true",
            "-Dorg.lwjgl.util.DebugLoader=true",
            "-Djava.awt.headless=true",
            "-Dminecraft.launcher.brand=AetherLauncher",
            "-Duser.home=${paths.rootDir.absolutePath}",
            "-Duser.dir=${paths.minecraftDir.absolutePath}"
        )
        // Ely.by: skin & cape di dalam game butuh authlib-injector sebagai java agent.
        if (profile.accountType == AccountType.ELY_BY) {
            val injector = authlibInjectorJar(paths)
            val instrumentLib = File(runtimeFolder, "lib/libinstrument.so")
            when {
                !injector.exists() -> notes.add("authlib-injector belum diunduh, skin Ely.by tidak tampil di game.")
                !instrumentLib.exists() -> notes.add("JRE ini tidak punya libinstrument.so, java agent Ely.by dilewati (skin tidak tampil di game).")
                else -> jvmArgsList.add("-javaagent:${injector.absolutePath}=ely.by")
            }
        }

        val uuid = if (profile.accountType == AccountType.OFFLINE &&
            profile.uuid == "00000000-0000-0000-0000-000000000000"
        ) offlineUuid(profile.username) else profile.uuid
        val userType = when (profile.accountType) {
            AccountType.MICROSOFT -> "msa"
            AccountType.ELY_BY -> "mojang"
            AccountType.OFFLINE -> "legacy"
        }

        // Pilihan GC ada di JVM arguments (Settings). Kalau user tidak memilih, pakai G1.
        // Tidak boleh ada dua GC berbeda sekaligus, JVM akan menolak start ("Conflicting collector combinations").
        val userJvmArgs = config.jvmArgs.split(" ").filter { it.isNotBlank() }
        if (userJvmArgs.none { it.startsWith("-XX:+Use") && it.endsWith("GC") }) {
            jvmArgsList.add("-XX:+UseG1GC")
        }
        jvmArgsList.addAll(userJvmArgs)
        jvmArgsList.addAll(
            listOf(
                "-cp", fullClasspath,
                mainClass,
                "--username", profile.username,
                "--version", config.selectedVersion,
                "--gameDir", paths.minecraftDir.absolutePath,
                "--assetsDir", paths.assetsDir.absolutePath,
                "--assetIndex", assetIndexId,
                "--uuid", uuid,
                "--accessToken", profile.accessToken,
                "--userType", userType
            )
        )

        val runtimeInstalled = libJli.exists() || javaBin.exists()
        val ready = runtimeInstalled && clientJar.exists()
        val hint = when {
            !clientJar.exists() -> "Base JAR ($effectiveJarVersion.jar) belum ada. Instal versi vanilla $effectiveJarVersion dulu."
            !runtimeInstalled -> "Runtime ${runtime.label} belum terpasang! Klik GET ${runtime.label} untuk mengunduh."
            else -> null
        }

        return EnvironmentSpec(
            envVars = env,
            jvmCommand = jvmArgsList,
            libraryCount = libCount,
            assetIndexId = assetIndexId,
            mainClass = mainClass,
            effectiveJarVersion = effectiveJarVersion,
            isRuntimeReady = ready,
            missingHint = hint,
            runtime = runtime,
            notes = notes
        )
    }

    private fun collectLibrariesFromJson(
        root: JSONObject,
        paths: AetherPaths,
        classpathSet: MutableSet<String>
    ) {
        val libs = root.optJSONArray("libraries") ?: return
        for (i in 0 until libs.length()) {
            val libObj = libs.getJSONObject(i)
            if (!isRuleAllowed(libObj)) continue

            val artifact = libObj.optJSONObject("downloads")?.optJSONObject("artifact")
            val relPath = if (artifact != null) {
                artifact.optString("path", "")
            } else {
                val mavenName = libObj.optString("name", "")
                if (mavenName.contains(":")) mavenCoordToPath(mavenName) else ""
            }

            if (relPath.isNotEmpty()) {
                val libFile = File(paths.librariesDir, relPath)
                if (libFile.exists()) {
                    classpathSet.add(libFile.absolutePath)
                }
            }
        }
    }

    fun mavenCoordToPath(coord: String): String {
        val parts = coord.split(":")
        if (parts.size < 3) return ""
        val groupPath = parts[0].replace('.', '/')
        val artifactId = parts[1]
        val version = parts[2]
        val classifier = if (parts.size >= 4) "-${parts[3]}" else ""
        return "$groupPath/$artifactId/$version/$artifactId-$version$classifier.jar"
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
                osName.equals("linux", ignoreCase = true)
            }
            if (matches) {
                allowed = (action == "allow")
            }
        }
        return allowed
    }
}
