package com.aether.launcher.model

enum class AccountType(val label: String) {
    MICROSOFT("Microsoft Account"),
    OFFLINE("Offline / Local")
}

data class PlayerProfile(
    val username: String,
    val accountType: AccountType,
    val uuid: String = "00000000-0000-0000-0000-000000000000"
)

data class MinecraftVersion(
    val id: String,
    val type: String, // release, snapshot, old_beta, old_alpha
    val url: String,
    val releaseTime: String
)

data class LaunchConfig(
    val selectedVersion: String = "1.21.4",
    val ramAllocationMb: Int = 2048,
    val renderer: String = "GL4ES (OpenGL 2.1)",
    val javaRuntime: String = "Internal JRE 21 (ARM64)",
    val resolutionScale: Float = 1.0f,
    val jvmArgs: String = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"
)
