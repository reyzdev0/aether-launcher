package com.aether.launcher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.launcher.core.AetherPaths
import com.aether.launcher.core.RuntimeBridge
import com.aether.launcher.model.*
import com.aether.launcher.network.MojangRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LauncherUiState(
    val activeTab: Int = 0, // 0: Home, 1: Versions, 2: Mods & Controls, 3: Settings & Theme
    val themePreset: LauncherThemePreset = LauncherThemePreset.AETHER_CYBER,
    val glassOpacity: Float = 0.85f,
    val currentProfile: PlayerProfile = PlayerProfile("AetherPlayer", AccountType.OFFLINE),
    val profiles: List<PlayerProfile> = listOf(
        PlayerProfile("AetherPlayer", AccountType.OFFLINE),
        PlayerProfile("Steve_MC", AccountType.MICROSOFT)
    ),
    val versions: List<MinecraftVersion> = emptyList(),
    val downloadedVersionIds: Set<String> = emptySet(),
    val isLoadingVersions: Boolean = false,
    val showSnapshots: Boolean = false,
    val config: LaunchConfig = LaunchConfig(),
    val isBusy: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "Idle • Ready",
    val consoleLogs: List<String> = emptyList()
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    val paths = AetherPaths(application.applicationContext)
    private val repository = MojangRepository()

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    init {
        val created = paths.ensureStructure()
        appendLog("[Core] AetherPaths initialized at ${paths.rootDir.absolutePath}")
        if (created.isNotEmpty()) {
            appendLog("[Core] Created directories: ${created.joinToString()}")
        }
        refreshDownloadedCache()
        loadMojangVersions()
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(activeTab = index) }
    }

    fun setThemePreset(preset: LauncherThemePreset) {
        _uiState.update { it.copy(themePreset = preset) }
        appendLog("[Theme] Switched theme to ${preset.title}")
    }

    fun setGlassOpacity(opacity: Float) {
        _uiState.update { it.copy(glassOpacity = opacity) }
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
        appendLog("[Version] Selected $versionId")
    }

    fun updateRam(ramMb: Int) {
        _uiState.update { it.copy(config = it.config.copy(ramAllocationMb = ramMb)) }
    }

    fun updateRenderer(renderer: RendererBackend) {
        _uiState.update { it.copy(config = it.config.copy(renderer = renderer)) }
        appendLog("[Renderer] Selected ${renderer.fullName}")
    }

    fun updateJavaRuntime(runtime: JavaRuntimeOption) {
        _uiState.update { it.copy(config = it.config.copy(javaRuntime = runtime)) }
        appendLog("[Runtime] Selected ${runtime.label}")
    }

    fun updateResolutionScale(scale: Float) {
        _uiState.update { it.copy(config = it.config.copy(resolutionScale = scale)) }
    }

    fun updateJvmArgs(args: String) {
        _uiState.update { it.copy(config = it.config.copy(jvmArgs = args)) }
    }

    fun addOfflineAccount(username: String) {
        if (username.isBlank()) return
        val profile = PlayerProfile(username.trim(), AccountType.OFFLINE)
        _uiState.update {
            it.copy(profiles = it.profiles + profile, currentProfile = profile)
        }
        appendLog("[Auth] Added offline account: ${profile.username}")
    }

    fun switchProfile(profile: PlayerProfile) {
        _uiState.update { it.copy(currentProfile = profile) }
        appendLog("[Auth] Active profile: ${profile.username}")
    }

    private fun refreshDownloadedCache() {
        val cached = paths.versionsDir.listFiles()
            ?.filter { it.isDirectory && paths.getVersionJarFile(it.name).exists() }
            ?.map { it.name }
            ?.toSet() ?: emptySet()
        _uiState.update { it.copy(downloadedVersionIds = cached) }
    }

    fun loadMojangVersions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingVersions = true) }
            repository.fetchVersions().fold(
                onSuccess = { list ->
                    _uiState.update { it.copy(versions = list, isLoadingVersions = false) }
                    appendLog("[API] Loaded ${list.size} versions from Mojang Piston.")
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingVersions = false, versions = fallbackVersions()) }
                    appendLog("[API] Offline fallback version list loaded.")
                }
            )
        }
    }

    fun downloadOrLaunch() {
        if (_uiState.value.isBusy) return
        val selectedId = _uiState.value.config.selectedVersion
        val isDownloaded = _uiState.value.downloadedVersionIds.contains(selectedId)

        if (!isDownloaded) {
            downloadSelectedVersion(selectedId)
        } else {
            executeLaunchSequence()
        }
    }

    fun downloadSelectedVersion(versionId: String) {
        val targetVersion = _uiState.value.versions.find { it.id == versionId }
            ?: MinecraftVersion(versionId, "release", "", "")

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, progress = 0.05f, statusText = "Preparing download...") }
            appendLog("[Download] Starting core download for $versionId...")

            val res = repository.downloadVersionCore(targetVersion, paths) { pct, msg ->
                _uiState.update { it.copy(progress = pct, statusText = msg) }
            }

            res.fold(
                onSuccess = { jarFile ->
                    refreshDownloadedCache()
                    appendLog("[Download] Saved ${jarFile.name} (${jarFile.length() / 1024} KB)")
                    _uiState.update { it.copy(isBusy = false, progress = 0f, statusText = "Downloaded $versionId") }
                },
                onFailure = { err ->
                    appendLog("[Error] Download failed: ${err.message}")
                    _uiState.update { it.copy(isBusy = false, progress = 0f, statusText = "Download error") }
                }
            )
        }
    }

    private fun executeLaunchSequence() {
        val cfg = _uiState.value.config
        val profile = _uiState.value.currentProfile

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, progress = 0.2f, statusText = "Building runtime environment...") }
            val spec = RuntimeBridge.buildEnvironment(paths, cfg, profile)

            appendLog("=== LAUNCH SPEC: MINECRAFT ${cfg.selectedVersion} ===")
            appendLog("[Env] AETHER_RENDERER=${spec.envVars["AETHER_RENDERER"]} (${cfg.renderer.soName})")
            appendLog("[Env] JAVA_HOME=${spec.envVars["JAVA_HOME"]}")
            appendLog("[JVM] ${spec.jvmCommand.take(5).joinToString(" ")} ...")
            delay(500)

            _uiState.update { it.copy(progress = 0.8f, statusText = "Checking native binaries...") }
            if (!spec.isRuntimeReady) {
                appendLog("[Bridge] ${spec.missingHint}")
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        progress = 0f,
                        statusText = spec.missingHint ?: "Waiting for native runtime"
                    )
                }
            } else {
                appendLog("[Bridge] All binaries verified! Ready for SurfaceView JNI boot.")
                delay(600)
                _uiState.update { it.copy(isBusy = false, progress = 0f, statusText = "Ready") }
            }
        }
    }

    private fun appendLog(line: String) {
        _uiState.update { it.copy(consoleLogs = (it.consoleLogs + line).takeLast(60)) }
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
