package com.aether.launcher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.launcher.core.AetherPaths
import com.aether.launcher.core.PrefsManager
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
    val activeTab: Int = 0,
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
    val consoleLogs: List<String> = emptyList(),
    val announcement: UpdateAnnouncement = UpdateAnnouncement(
        versionCode = 6,
        versionName = "v0.3.3",
        title = "Persistent Settings & What's New",
        date = "Dec 2026",
        highlights = listOf(
            "Tema launcher, card opacity, renderer (LTW/Zink/GL4ES), RAM, dan akun kini tersimpan permanen saat relog.",
            "Popup & banner pengumuman update otomatis muncul setiap versi baru terinstal.",
            "Mendukung direct update APK tanpa uninstall (aether-signing.jks)."
        )
    ),
    val showUpdateDialog: Boolean = false
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    val paths = AetherPaths(application.applicationContext)
    private val prefsManager = PrefsManager(application.applicationContext)
    private val repository = MojangRepository()
    private var activeJob: Job? = null

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    init {
        val saved = prefsManager.loadAll()
        val currentAnnouncement = _uiState.value.announcement
        val shouldShowPopup = saved.lastSeenVersionCode < currentAnnouncement.versionCode

        _uiState.update {
            it.copy(
                themePreset = saved.themePreset,
                glassOpacity = saved.glassOpacity,
                config = saved.config,
                profiles = saved.profiles,
                currentProfile = saved.currentProfile,
                showUpdateDialog = shouldShowPopup
            )
        }

        val created = paths.ensureStructure()
        appendLog("[Core] Loaded saved theme (${saved.themePreset.title}) & config (${saved.config.renderer.shortName}).")
        appendLog("[Core] Storage path: ${paths.rootDir.absolutePath}")
        if (created.isNotEmpty()) {
            appendLog("[Core] Initialized folders: ${created.joinToString()}")
        }
        refreshInstalledVersions()
        loadMojangVersions()
    }

    fun dismissUpdateDialog() {
        val code = _uiState.value.announcement.versionCode
        prefsManager.markUpdateSeen(code)
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun openUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = true) }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(activeTab = index) }
    }

    fun setThemePreset(preset: LauncherThemePreset) {
        prefsManager.saveTheme(preset)
        _uiState.update { it.copy(themePreset = preset) }
        appendLog("[Theme] Saved theme: ${preset.title}")
    }

    fun setGlassOpacity(opacity: Float) {
        prefsManager.saveGlassOpacity(opacity)
        _uiState.update { it.copy(glassOpacity = opacity) }
    }

    fun toggleSnapshots(enabled: Boolean) {
        _uiState.update { it.copy(showSnapshots = enabled) }
    }

    fun selectVersion(versionId: String) {
        val newConfig = _uiState.value.config.copy(selectedVersion = versionId)
        prefsManager.saveConfig(newConfig)
        _uiState.update {
            it.copy(
                config = newConfig,
                activeTab = 0
            )
        }
        refreshInstalledVersions()
        appendLog("[Version] Selected & saved $versionId")
    }

    fun updateRam(ramMb: Int) {
        val newConfig = _uiState.value.config.copy(ramAllocationMb = ramMb)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
    }

    fun updateRenderer(renderer: RendererBackend) {
        val newConfig = _uiState.value.config.copy(renderer = renderer)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
        appendLog("[Renderer] Saved ${renderer.fullName}")
    }

    fun updateJavaRuntime(runtime: JavaRuntimeOption) {
        val newConfig = _uiState.value.config.copy(javaRuntime = runtime)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
        appendLog("[Runtime] Saved ${runtime.label}")
    }

    fun updateResolutionScale(scale: Float) {
        val newConfig = _uiState.value.config.copy(resolutionScale = scale)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
    }

    fun updateJvmArgs(args: String) {
        val newConfig = _uiState.value.config.copy(jvmArgs = args)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
    }

    fun addOfflineAccount(username: String) {
        if (username.isBlank()) return
        val profile = PlayerProfile(username.trim(), AccountType.OFFLINE)
        val updatedProfiles = _uiState.value.profiles + profile
        prefsManager.saveProfiles(updatedProfiles, profile)
        _uiState.update {
            it.copy(profiles = updatedProfiles, currentProfile = profile)
        }
        appendLog("[Auth] Added & saved offline account: ${profile.username}")
    }

    fun switchProfile(profile: PlayerProfile) {
        prefsManager.saveProfiles(_uiState.value.profiles, profile)
        _uiState.update { it.copy(currentProfile = profile) }
        appendLog("[Auth] Switched & saved active profile: ${profile.username}")
    }

    fun refreshInstalledVersions() {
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
                    statusText = "Verifying / syncing $versionId..."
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
                            statusText = "Interrupted: ${err.message} (Tap Resume)"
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
