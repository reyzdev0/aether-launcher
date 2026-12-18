package com.aether.launcher.model

enum class AccountType(val label: String) {
    MICROSOFT("Microsoft"),
    ELY_BY("Ely.by"),
    OFFLINE("Offline")
}

data class PlayerProfile(
    val username: String,
    val accountType: AccountType,
    val uuid: String = "00000000-0000-0000-0000-000000000000",
    val accessToken: String = "0",
    val refreshToken: String = "",
    val clientToken: String = "",
    val expiresAtMs: Long = 0L,
    val skinUrl: String? = null,
    val capeUrl: String? = null
) {
    /** Kunci unik akun (username bisa sama di tipe akun yang berbeda). */
    val key: String get() = "${accountType.name}:${username.lowercase()}"
}

data class ServerEntry(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 25565
)

data class ServerStatus(
    val online: Boolean,
    val motd: String = "",
    val playersOnline: Int = 0,
    val playersMax: Int = 0,
    val pingMs: Long = -1L,
    val versionName: String = "",
    val faviconBase64: String? = null,
    val error: String? = null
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

data class ModrinthProject(
    val projectId: String,
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String?
)

data class ModrinthSearchPage(
    val projects: List<ModrinthProject>,
    val totalHits: Int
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
    val description: String,
    val major: Int
) {
    JRE_25("JRE 25", "jre25-arm64", "MC 26.1 ke atas", 25),
    JRE_21("JRE 21", "jre21-arm64", "MC 1.20.5 - 1.21.x", 21),
    JRE_17("JRE 17", "jre17-arm64", "MC 1.17 - 1.20.4", 17),
    JRE_8("JRE 8", "jre8-arm64", "MC 1.16.5 ke bawah", 8)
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
    AMETHYST_DUSK("Amethyst Dusk", 0xFFA855F7, 0xFF38BDF8, 0xFF0A0812, 0xFF141122),
    AETHER_SLATE("Dark Mode", 0xFF1BD96A, 0xFF38BDF8, 0xFF16181C, 0xFF1E2126),
    LIGHT_MODE("Light Mode", 0xFF10B981, 0xFF0284C7, 0xFFF3F4F6, 0xFFFFFFFF),
    AMOLED_MODE("AMOLED Mode", 0xFF1BD96A, 0xFF38BDF8, 0xFF000000, 0xFF0A0C0F)
}

enum class MouseCursorStyle(val label: String) {
    CLASSIC_ARROW("Classic Arrow"),
    CROSSHAIR("Crosshair (+)"),
    NEON_DOT("Neon Ring"),
    DIAMOND_SWORD("Blade Pointer")
}

data class VirtualControlButton(
    val id: String,
    val label: String,
    val keyCode: String,
    val xFraction: Float, // 0f..1f
    val yFraction: Float, // 0f..1f
    val sizeDp: Float = 46f,
    val isToggle: Boolean = false
)

data class ControlsSettings(
    val virtualMouseEnabled: Boolean = true,
    val virtualControlsEnabled: Boolean = true,
    val touchGesturesEnabled: Boolean = true,
    val mouseCursorStyle: MouseCursorStyle = MouseCursorStyle.CLASSIC_ARROW,
    val mouseSensitivity: Float = 1.2f,
    val buttonOpacity: Float = 0.72f,
    val buttonScale: Float = 1.0f,
    val dynamicCursor: Boolean = true,
    val buttons: List<VirtualControlButton> = defaultControlButtons()
)

fun defaultControlButtons(): List<VirtualControlButton> = listOf(
    // WASD Cluster (Bottom-Left)
    VirtualControlButton("btn_w", "W", "KEY_W", 0.11f, 0.56f, 48f),
    VirtualControlButton("btn_a", "A", "KEY_A", 0.04f, 0.72f, 48f),
    VirtualControlButton("btn_s", "S", "KEY_S", 0.11f, 0.72f, 48f),
    VirtualControlButton("btn_d", "D", "KEY_D", 0.18f, 0.72f, 48f),
    VirtualControlButton("btn_shift", "SHF", "KEY_LEFTSHIFT", 0.04f, 0.56f, 44f, isToggle = true),
    VirtualControlButton("btn_ctrl", "SPR", "KEY_LEFTCTRL", 0.18f, 0.56f, 44f, isToggle = true),

    // Action Cluster (Bottom-Right)
    VirtualControlButton("btn_jump", "SPC", "KEY_SPACE", 0.86f, 0.74f, 56f),
    VirtualControlButton("btn_lmb", "ATK", "MOUSE_LEFT", 0.87f, 0.53f, 50f),
    VirtualControlButton("btn_rmb", "USE", "MOUSE_RIGHT", 0.77f, 0.60f, 48f),
    VirtualControlButton("btn_inv", "E", "KEY_E", 0.77f, 0.78f, 44f),
    VirtualControlButton("btn_drop", "Q", "KEY_Q", 0.69f, 0.78f, 42f),

    // Top Utility Bar
    VirtualControlButton("btn_esc", "ESC", "KEY_ESCAPE", 0.03f, 0.06f, 40f),
    VirtualControlButton("btn_chat", "T", "KEY_T", 0.10f, 0.06f, 40f),
    VirtualControlButton("btn_f5", "F5", "KEY_F5", 0.17f, 0.06f, 40f),
    VirtualControlButton("btn_tab", "TAB", "KEY_TAB", 0.24f, 0.06f, 40f),
    VirtualControlButton("btn_mouse_toggle", "MSE", "TOGGLE_MOUSE", 0.83f, 0.06f, 42f),
    VirtualControlButton("btn_kbd", "A-Z", "TOGGLE_KEYBOARD", 0.90f, 0.06f, 42f),

    // Hotbar 1-9 (Bottom Center)
    VirtualControlButton("btn_1", "1", "KEY_1", 0.28f, 0.86f, 34f),
    VirtualControlButton("btn_2", "2", "KEY_2", 0.33f, 0.86f, 34f),
    VirtualControlButton("btn_3", "3", "KEY_3", 0.38f, 0.86f, 34f),
    VirtualControlButton("btn_4", "4", "KEY_4", 0.43f, 0.86f, 34f),
    VirtualControlButton("btn_5", "5", "KEY_5", 0.48f, 0.86f, 34f),
    VirtualControlButton("btn_6", "6", "KEY_6", 0.53f, 0.86f, 34f),
    VirtualControlButton("btn_7", "7", "KEY_7", 0.58f, 0.86f, 34f),
    VirtualControlButton("btn_8", "8", "KEY_8", 0.63f, 0.86f, 34f),
    VirtualControlButton("btn_9", "9", "KEY_9", 0.68f, 0.86f, 34f)
)

data class LaunchConfig(
    val selectedVersion: String = "1.21.10",
    val ramAllocationMb: Int = 2048,
    val renderer: RendererBackend = RendererBackend.LTW,
    val javaRuntime: JavaRuntimeOption = JavaRuntimeOption.JRE_21,
    val autoJava: Boolean = true,
    val resolutionScale: Float = 0.85f,
    val jvmArgs: String = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"
)
