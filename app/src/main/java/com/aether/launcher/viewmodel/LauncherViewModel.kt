package com.aether.launcher.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aether.launcher.model.AccountType
import com.aether.launcher.model.LaunchConfig
import com.aether.launcher.model.MinecraftVersion
import com.aether.launcher.model.PlayerProfile
import com.aether.launcher.network.MojangRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LauncherUiState(
    val activeTab: Int = 0, // 0: Play, 1: Versions, 2: Mods & Controls, 3: Settings
    val currentProfile: PlayerProfile = PlayerProfile("AetherPlayer", AccountType.OFFLINE),
    val profiles: List<PlayerProfile> = listOf(
        PlayerProfile("AetherPlayer", AccountType.OFFLINE),
        PlayerProfile("Steve_Pro", AccountType.MICROSOFT)
    ),
    val versions: List<MinecraftVersion> = emptyList(),
    val isLoadingVersions: Boolean = false,
    val versionError: String? = null,
    val showSnapshots: Boolean = false,
    val config: LaunchConfig = LaunchConfig(),
    val isLaunching: Boolean = false,
    val launchProgress: Float = 0f,
    val launchStatusText: String = "Ready to launch",
    val consoleLogs: List<String> = listOf(
        "[AetherCore] Launcher initialized (com.aether.launcher)",
        "[AetherCore] Waiting for launch command..."
    )
)

class LauncherViewModel : ViewModel() {
    private val repository = MojangRepository()

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    init {
        loadMojangVersions()
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(activeTab = index) }
    }

    fun toggleSnapshots(enabled: Boolean) {
        _uiState.update { it.copy(showSnapshots = enabled) }
    }

    fun selectVersion(versionId: String) {
        _uiState.update {
            it.copy(
                config = it.config.copy(selectedVersion = versionId),
                activeTab = 0
            )
        }
        appendLog("[Profile] Selected Minecraft version: $versionId")
    }

    fun updateRam(ramMb: Int) {
        _uiState.update { it.copy(config = it.config.copy(ramAllocationMb = ramMb)) }
    }

    fun updateRenderer(renderer: String) {
        _uiState.update { it.copy(config = it.config.copy(renderer = renderer)) }
        appendLog("[Graphics] Renderer switched to $renderer")
    }

    fun updateJavaRuntime(runtime: String) {
        _uiState.update { it.copy(config = it.config.copy(javaRuntime = runtime)) }
        appendLog("[JVM] Runtime switched to $runtime")
    }

    fun updateResolutionScale(scale: Float) {
        _uiState.update { it.copy(config = it.config.copy(resolutionScale = scale)) }
    }

    fun updateJvmArgs(args: String) {
        _uiState.update { it.copy(config = it.config.copy(jvmArgs = args)) }
    }

    fun addOfflineAccount(username: String) {
        if (username.isBlank()) return
        val newProfile = PlayerProfile(username.trim(), AccountType.OFFLINE)
        _uiState.update {
            it.copy(
                profiles = it.profiles + newProfile,
                currentProfile = newProfile
            )
        }
        appendLog("[Auth] Added & switched to offline profile: ${newProfile.username}")
    }

    fun switchProfile(profile: PlayerProfile) {
        _uiState.update { it.copy(currentProfile = profile) }
        appendLog("[Auth] Active profile: ${profile.username} (${profile.accountType.label})")
    }

    fun loadMojangVersions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingVersions = true, versionError = null) }
            val result = repository.fetchVersions()
            result.fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(
                            versions = list,
                            isLoadingVersions = false
                        )
                    }
                    appendLog("[Network] Fetched ${list.size} versions from Mojang Piston API.")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingVersions = false,
                            versionError = err.message ?: "Failed to load versions",
                            versions = fallbackVersions()
                        )
                    }
                    appendLog("[Warning] Offline mode: loaded cached version list.")
                }
            )
        }
    }

    fun launchGame() {
        if (_uiState.value.isLaunching) return
        val cfg = _uiState.value.config
        val profile = _uiState.value.currentProfile

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLaunching = true,
                    launchProgress = 0.1f,
                    launchStatusText = "Verifying ${cfg.selectedVersion} assets..."
                )
            }
            appendLog("=== LAUNCHING MINECRAFT ${cfg.selectedVersion} ===")
            appendLog("[Auth] Player: ${profile.username} | Mode: ${profile.accountType.label}")
            delay(600)

            _uiState.update {
                it.copy(
                    launchProgress = 0.4f,
                    launchStatusText = "Initializing ${cfg.javaRuntime}..."
                )
            }
            appendLog("[JVM] Allocating ${cfg.ramAllocationMb}MB RAM | Args: ${cfg.jvmArgs}")
            delay(600)

            _uiState.update {
                it.copy(
                    launchProgress = 0.75f,
                    launchStatusText = "Loading native bridge (${cfg.renderer})..."
                )
            }
            appendLog("[Native] Binding OpenGL ES bridge -> ${cfg.renderer} (Scale: ${(cfg.resolutionScale * 100).toInt()}%)")
            delay(700)

            _uiState.update {
                it.copy(
                    launchProgress = 1.0f,
                    launchStatusText = "Hook Native JRE + LWJGL here to start game window!"
                )
            }
            appendLog("[Engine] Bootstrap sequence finished. Ready to hand over to SurfaceView/LWJGL.")
            delay(1500)

            _uiState.update {
                it.copy(
                    isLaunching = false,
                    launchProgress = 0f,
                    launchStatusText = "Ready to launch"
                )
            }
        }
    }

    private fun appendLog(line: String) {
        _uiState.update {
            it.copy(consoleLogs = (it.consoleLogs + line).takeLast(50))
        }
    }

    private fun fallbackVersions(): List<MinecraftVersion> = listOf(
        MinecraftVersion("1.21.4", "release", "", "2024-12-03"),
        MinecraftVersion("1.21.1", "release", "", "2024-08-08"),
        MinecraftVersion("1.20.4", "release", "", "2023-12-07"),
        MinecraftVersion("1.16.5", "release", "", "2021-01-15"),
        MinecraftVersion("1.12.2", "release", "", "2017-09-18"),
        MinecraftVersion("1.8.9", "release", "", "2015-12-09")
    )
}
