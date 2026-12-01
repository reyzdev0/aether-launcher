package com.aether.launcher.model

enum class AccountType(val label: String) {
    MICROSOFT("Microsoft"),
    OFFLINE("Offline")
}

data class PlayerProfile(
    val username: String,
    val accountType: AccountType,
    val uuid: String = "00000000-0000-0000-0000-000000000000",
    val accessToken: String = "0"
)

data class MinecraftVersion(
    val id: String,
    val type: String,
    val url: String,
    val releaseTime: String,
    val loaderTag: String? = null
)

data class FabricGameVersion(
    val version: String,
    val stable: Boolean
)

data class FabricLoaderVersion(
    val version: String,
    val stable: Boolean
)

data class ModItem(
    val fileName: String,
    val displayName: String,
    val enabled: Boolean,
    val sizeKb: Long
)

data class DownloadTaskItem(
    val url: String,
    val destinationPath: String,
    val sha1: String,
    val size: Long,
    val label: String
)

data class DownloadStageProgress(
    val stageName: String,
    val overallProgress: Float,
    val currentFileLabel: String,
    val completedCount: Int,
    val totalCount: Int,
    val downloadedBytes: Long
)

data class UpdateAnnouncement(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val date: String,
    val highlights: List<String>
)

enum class RendererBackend(
    val shortName: String,
    val fullName: String,
    val envKey: String,
    val soName: String,
    val badge: String
) {
    LTW("LTW", "LTW (OpenGL 3.x+ / Shaders)", "LTW", "libltw.so", "RECOMMENDED"),
    GL4ES("GL4ES", "GL4ES (OpenGL 2.1 Fast)", "GL4ES", "libgl4es_114.so", "FAST"),
    ZINK("Zink", "Zink (Vulkan -> OpenGL 4.6)", "ZINK", "libOSMesa.so", "VULKAN"),
    ANGLE("ANGLE", "ANGLE (OpenGL ES Translator)", "ANGLE", "libEGL_angle.so", "COMPAT")
}

enum class JavaRuntimeOption(
    val label: String,
    val folderName: String,
    val description: String
) {
    JRE_21("JRE 21", "jre21-arm64", "MC 1.20.5 - 1.21.10+"),
    JRE_17("JRE 17", "jre17-arm64", "MC 1.18 - 1.20.4"),
    JRE_8("JRE 8", "jre8-arm64", "MC 1.7.10 - 1.16.5")
}

enum class LauncherThemePreset(
    val title: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val bgHex: Long,
    val surfaceHex: Long
) {
    AETHER_CYBER("Aether Cyan", 0xFF00E5FF, 0xFF10B981, 0xFF080B10, 0xFF111622),
    EMERALD_VOID("Emerald Void", 0xFF10B981, 0xFF34D399, 0xFF070D0B, 0xFF0F1916),
    CRIMSON_CORE("Crimson Pulse", 0xFFF43F5E, 0xFFFB7185, 0xFF0E080B, 0xFF1A1015),
    AMETHYST_DUSK("Amethyst Dusk", 0xFFA855F7, 0xFF38BDF8, 0xFF0A0812, 0xFF141122)
}

data class LaunchConfig(
    val selectedVersion: String = "1.21.10",
    val ramAllocationMb: Int = 2048,
    val renderer: RendererBackend = RendererBackend.LTW,
    val javaRuntime: JavaRuntimeOption = JavaRuntimeOption.JRE_21,
    val resolutionScale: Float = 0.85f,
    val jvmArgs: String = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"
)
