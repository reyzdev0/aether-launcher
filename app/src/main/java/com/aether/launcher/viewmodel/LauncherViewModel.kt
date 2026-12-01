package com.aether.launcher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.launcher.core.AetherPaths
import com.aether.launcher.core.RuntimeBridge
import com.aether.launcher.model.*
import com.aether.launcher.network.MojangRepository
import kotlinx.coroutines.Job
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
    val installedVersionIds: Set<String> = emptySet(),
    val partialVersionIds: Set<String> = emptySet(),
    val isLoadingVersions: Boolean = false,
    val showSnapshots: Boolean = false,
    val config: LaunchConfig = LaunchConfig(),
    val isBusy: Boolean = false,
    val downloadStage: DownloadStageProgress? = null,
    val progress: Float = 0f,
    val statusText: String = "Idle • Ready",
    val consoleLogs: List<String> = emptyList()
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    val paths = AetherPaths(application.applicationContext)
    private val repository = MojangRepository()
    private var activeJob: Job? = null

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    init {
        val created = paths.ensureStructure()
        appendLog("[Core] AetherPaths initialized at ${paths.rootDir.absolutePath}")
        if (created.isNotEmpty()) {
            appendLog("[Core] Created directories: ${created.joinToString()}")
        }
        refreshInstalledVersions()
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

    private fun refreshInstalledVersions() {
        val dirs = paths.versionsDir.listFiles()?.filter { it.isDirectory } ?: emptyList()
        val completeSet = mutableSetOf<String>()
        val partialSet = mutableSetOf<String>()

        dirs.forEach { dir ->
            val id = dir.name
            if (paths.isVersionFullyInstalled(id)) {
                completeSet.add(id)
            } else if (paths.getVersionJarFile(id).exists() || paths.getVersionJsonFile(id).exists()) {
                partialSet.add(id)
            }
        }
        _uiState.update {
            it.copy(installedVersionIds = completeSet, partialVersionIds = partialSet)
        }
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
        val isComplete = _uiState.value.installedVersionIds.contains(selectedId)

        if (!isComplete) {
            downloadFullVersion(selectedId)
        } else {
            executeLaunchSequence()
        }
    }

    fun downloadFullVersion(versionId: String) {
        if (_uiState.value.isBusy) return
        val targetVersion = _uiState.value.versions.find { it.id == versionId }
            ?: MinecraftVersion(versionId, "release", "", "")

        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    progress = 0.02f,
                    downloadStage = null,
                    statusText = "Starting full download for $versionId..."
                )
            }

            val res = repository.downloadFullVersion(
                version = targetVersion,
                paths = paths,
                onLog = { msg -> appendLog(msg) },
                onProgress = { stage ->
                    val mbDone = String.format("%.1f MB", stage.downloadedBytes / (1024f * 1024f))
                    val detail = if (stage.totalCount > 1) {
                        "[${stage.stageName} ${stage.completedCount}/${stage.totalCount}] ${stage.currentFileLabel} ($mbDone)"
                    } else {
                        "[${stage.stageName}] ${stage.currentFileLabel} ($mbDone)"
                    }
                    _uiState.update {
                        it.copy(
                            downloadStage = stage,
                            progress = stage.overallProgress,
                            statusText = detail
                        )
                    }
                }
            )

            res.fold(
                onSuccess = {
                    refreshInstalledVersions()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "$versionId fully installed & verified!"
                        )
                    }
                },
                onFailure = { err ->
                    refreshInstalledVersions()
                    appendLog("[Error] ${err.message}")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Interrupted: ${err.message} (Tap Download to resume)"
                        )
                    }
                }
            )
        }
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        refreshInstalledVersions()
        appendLog("[Download] Cancelled by user. Existing verified files are cached for resume.")
        _uiState.update {
            it.copy(
                isBusy = false,
                downloadStage = null,
                progress = 0f,
                statusText = "Cancelled • Cached files saved"
            )
        }
    }

    private fun executeLaunchSequence() {
        val cfg = _uiState.value.config
        val profile = _uiState.value.currentProfile

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, progress = 0.25f, statusText = "Building classpath & runtime spec...") }
            val spec = RuntimeBridge.buildEnvironment(paths, cfg, profile)

            appendLog("=== LAUNCH SPEC: MINECRAFT ${cfg.selectedVersion} ===")
            appendLog("[Classpath] ${spec.libraryCount} libraries + ${cfg.selectedVersion}.jar | AssetIndex: ${spec.assetIndexId}")
            appendLog("[Env] AETHER_RENDERER=${spec.envVars["AETHER_RENDERER"]} (${cfg.renderer.soName})")
            appendLog("[Env] JAVA_HOME=${spec.envVars["JAVA_HOME"]}")
            delay(500)

            _uiState.update { it.copy(progress = 0.85f, statusText = "Checking native JRE ARM64...") }
            if (!spec.isRuntimeReady) {
                appendLog("[Bridge] ${spec.missingHint}")
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        progress = 0f,
                        statusText = spec.missingHint ?: "Waiting for native JRE"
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
        _uiState.update { it.copy(consoleLogs = (it.consoleLogs + line).takeLast(80)) }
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
