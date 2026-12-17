package com.aether.launcher.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.launcher.core.AetherPaths
import com.aether.launcher.core.PrefsManager
import com.aether.launcher.core.RuntimeBridge
import com.aether.launcher.core.RemoteAppRelease
import com.aether.launcher.core.RuntimeManager
import com.aether.launcher.core.SelfUpdater
import com.aether.launcher.model.*
import com.aether.launcher.network.MojangRepository
import com.aether.launcher.network.ModrinthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class LauncherUiState(
    val activeTab: Int = 0,
    val themePreset: LauncherThemePreset = LauncherThemePreset.CRIMSON_CORE,
    val glassOpacity: Float = 0.85f,
    val controls: ControlsSettings = ControlsSettings(),
    val currentProfile: PlayerProfile = PlayerProfile("AetherPlayer", AccountType.OFFLINE),
    val profiles: List<PlayerProfile> = listOf(
        PlayerProfile("AetherPlayer", AccountType.OFFLINE),
        PlayerProfile("Steve_MC", AccountType.MICROSOFT)
    ),
    val versions: List<MinecraftVersion> = emptyList(),
    val localModdedVersions: List<MinecraftVersion> = emptyList(),
    val installedVersionIds: Set<String> = emptySet(),
    val partialVersionIds: Set<String> = emptySet(),
    val installedRuntimes: Set<JavaRuntimeOption> = emptySet(),
    val installedNativeSoFiles: List<String> = emptyList(),
    val isLoadingVersions: Boolean = false,
    val showSnapshots: Boolean = false,
    val versionSearchQuery: String = "",
    val config: LaunchConfig = LaunchConfig(),
    val isBusy: Boolean = false,
    val downloadStage: DownloadStageProgress? = null,
    val progress: Float = 0f,
    val statusText: String = "Idle • Ready",
    val consoleLogs: List<String> = emptyList(),
    val fabricGameVersions: List<FabricGameVersion> = emptyList(),
    val fabricTargetMcVersion: String = "1.21.10",
    val fabricLoaders: List<FabricLoaderVersion> = emptyList(),
    val selectedFabricLoader: String = "",
    val isLoadingFabric: Boolean = false,
    val installedMods: List<ModItem> = emptyList(),
    val modrinthQuery: String = "",
    val modrinthSort: String = "downloads",
    val modrinthResults: List<ModrinthProject> = emptyList(),
    val modrinthResultsMc: String = "",
    val modrinthTargetMc: String = "",
    val modrinthTargetIsFabric: Boolean = false,
    val modrinthHasMore: Boolean = false,
    val isSearchingModrinth: Boolean = false,
    val modrinthMessage: String? = null,
    val installingModProjects: Set<String> = emptySet(),
    val modrinthInstalled: Map<String, String> = emptyMap(),
    val announcement: UpdateAnnouncement = UpdateAnnouncement(
        versionCode = 20,
        versionName = "v0.5.0",
        title = "Modrinth Mods, Instance Vanilla/Fabric & Settings Baru",
        date = "Dec 2026",
        highlights = listOf(
            "Tab Mods sekarang browse & download langsung dari Modrinth (otomatis ikut dependency wajib seperti Fabric API).",
            "Instances: klik versi Minecraft lalu pilih Vanilla atau Fabric, loader version dipilih di dialog yang sama.",
            "Settings dirapikan dengan layout kategori ala Modrinth App, plus icon launcher baru."
        )
    ),
    val showUpdateDialog: Boolean = false,
    val remoteRelease: RemoteAppRelease? = null,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingApkUpdate: Boolean = false,
    val apkUpdateProgress: Float = 0f,
    val apkUpdateStatus: String = ""
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    val paths = AetherPaths(application.applicationContext)
    private val prefsManager = PrefsManager(application.applicationContext)
    private val runtimeManager = RuntimeManager(application.applicationContext, paths)
    private val selfUpdater = SelfUpdater(application.applicationContext)
    private val repository = MojangRepository()
    private val modrinth = ModrinthRepository()
    private var activeJob: Job? = null
    private var modrinthSearchJob: Job? = null
    private val modrinthIndexFile: File get() = File(paths.rootDir, "modrinth_index.json")

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    init {
        val saved = prefsManager.loadAll()
        val safeRam = com.aether.launcher.utils.DeviceCompatibility.getSafeRamAllocationMb(application.applicationContext)
        val adjustedConfig = if (saved.lastSeenVersionCode == 0 && saved.config.ramAllocationMb > safeRam) {
            saved.config.copy(ramAllocationMb = safeRam).also { prefsManager.saveConfig(it) }
        } else {
            saved.config
        }
        val currentAnnouncement = _uiState.value.announcement
        val shouldShowPopup = saved.lastSeenVersionCode < currentAnnouncement.versionCode

        _uiState.update {
            it.copy(
                themePreset = saved.themePreset,
                glassOpacity = saved.glassOpacity,
                config = adjustedConfig,
                controls = saved.controls,
                profiles = saved.profiles,
                currentProfile = saved.currentProfile,
                showUpdateDialog = shouldShowPopup
            )
        }

        val created = paths.ensureStructure()
        appendLog("[Core] Loaded saved theme (${saved.themePreset.title}) & config (${saved.config.renderer.shortName}).")
        if (created.isNotEmpty()) {
            appendLog("[Core] Initialized folders: ${created.joinToString()}")
        }
        refreshInstalledRuntimes()
        refreshInstalledNativeLibs()
        refreshInstalledVersions()
        refreshModsList()
        loadMojangVersions()
        loadFabricGameVersions()
        checkAppUpdate(manual = false)
    }


    fun checkAppUpdate(manual: Boolean = true) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    apkUpdateStatus = if (manual) "Mengecek rilis terbaru di GitHub..." else it.apkUpdateStatus
                )
            }
            val result = selfUpdater.checkForUpdate()
            result.fold(
                onSuccess = { release ->
                    if (release != null && release.isNewer) {
                        appendLog("[Updater] Tersedia versi baru ${release.versionName} (${release.title})!")
                        _uiState.update {
                            it.copy(
                                isCheckingUpdate = false,
                                remoteRelease = release,
                                showUpdateDialog = true,
                                apkUpdateStatus = "Update tersedia: ${release.versionName}"
                            )
                        }
                    } else {
                        if (manual) {
                            appendLog("[Updater] Aether Launcher sudah versi terbaru (${_uiState.value.announcement.versionName}).")
                        }
                        _uiState.update {
                            it.copy(
                                isCheckingUpdate = false,
                                remoteRelease = release,
                                apkUpdateStatus = if (manual) "Sudah versi terbaru (${_uiState.value.announcement.versionName})" else ""
                            )
                        }
                    }
                },
                onFailure = { e ->
                    if (manual) {
                        appendLog("[Updater] Gagal mengecek update: ${e.message}")
                    }
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            apkUpdateStatus = if (manual) "Cek update gagal: ${e.message}" else ""
                        )
                    }
                }
            )
        }
    }

    fun downloadAndInstallAppUpdate() {
        val release = _uiState.value.remoteRelease ?: return
        if (_uiState.value.isDownloadingApkUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingApkUpdate = true,
                    apkUpdateProgress = 0.05f,
                    apkUpdateStatus = "Mengunduh ${release.versionName}..."
                )
            }
            appendLog("[Updater] Downloading ${release.versionName} APK...")
            val res = selfUpdater.downloadAndInstallApk(release) { pct, label ->
                _uiState.update {
                    it.copy(apkUpdateProgress = pct, apkUpdateStatus = label)
                }
            }
            res.fold(
                onSuccess = {
                    appendLog("[Updater] Membuka installer Android untuk timpa update tanpa hapus data...")
                    _uiState.update {
                        it.copy(
                            isDownloadingApkUpdate = false,
                            apkUpdateProgress = 1f,
                            apkUpdateStatus = "Installer terbuka! Klik Update."
                        )
                    }
                },
                onFailure = { e ->
                    appendLog("[Updater] Gagal download APK update: ${e.message}")
                    _uiState.update {
                        it.copy(
                            isDownloadingApkUpdate = false,
                            apkUpdateProgress = 0f,
                            apkUpdateStatus = "Error: ${e.message}"
                        )
                    }
                }
            )
        }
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
        if (_uiState.value.activeTab == index) return
        _uiState.update { it.copy(activeTab = index) }
        when (index) {
            1 -> if (_uiState.value.installedVersionIds.isEmpty()) refreshInstalledVersions()
            2 -> {
                refreshModsList()
                ensureModrinthLoaded()
            }
            3 -> {
                refreshInstalledRuntimes()
                refreshInstalledNativeLibs()
            }
        }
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

    fun updateVersionSearch(query: String) {
        _uiState.update { it.copy(versionSearchQuery = query) }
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


    fun updateControlsSettings(newControls: ControlsSettings) {
        prefsManager.saveControls(newControls)
        _uiState.update { it.copy(controls = newControls) }
    }

    fun addCustomControlButton(label: String, keyCode: String) {
        if (label.isBlank() || keyCode.isBlank()) return
        val current = _uiState.value.controls
        val newBtn = VirtualControlButton(
            id = "custom_${System.currentTimeMillis()}",
            label = label.trim().uppercase().take(5),
            keyCode = keyCode.trim(),
            xFraction = 0.50f,
            yFraction = 0.45f,
            sizeDp = 44f
        )
        updateControlsSettings(current.copy(buttons = current.buttons + newBtn))
        appendLog("[Controls] Added custom button '${newBtn.label}' -> ${newBtn.keyCode}")
    }

    fun removeControlButton(buttonId: String) {
        val current = _uiState.value.controls
        updateControlsSettings(current.copy(buttons = current.buttons.filterNot { it.id == buttonId }))
    }

    fun resetControlsDefault() {
        updateControlsSettings(ControlsSettings())
        appendLog("[Controls] Reset virtual controls & mouse to default layout.")
    }

    fun updateJvmArgs(args: String) {
        val newConfig = _uiState.value.config.copy(jvmArgs = args)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
    }

    fun loadLastGameBootLog() {
        viewModelScope.launch(Dispatchers.IO) {
            val bootLog = java.io.File(paths.logsDir, "last_game_boot.log")
            if (bootLog.exists() && bootLog.length() > 0L) {
                val lines = bootLog.readLines().takeLast(60)
                if (lines.isNotEmpty()) {
                    _uiState.update { state ->
                        val merged = (state.consoleLogs + listOf("--- LAST IN-GAME BOOT LOG ---") + lines).takeLast(80)
                        state.copy(consoleLogs = merged)
                    }
                }
            }
        }
    }

    fun refreshInstalledNativeLibs() {
        viewModelScope.launch(Dispatchers.IO) {
            val mgr = com.aether.launcher.core.NativeRendererManager(paths)
            val files = mgr.getInstalledNativeSoNames()
            _uiState.update { it.copy(installedNativeSoFiles = files) }
        }
    }

    fun refreshInstalledRuntimes() {
        viewModelScope.launch(Dispatchers.IO) {
            val readySet = JavaRuntimeOption.entries.filter { paths.isRuntimeInstalled(it) }.toSet()
            _uiState.update { it.copy(installedRuntimes = readySet) }
        }
    }

    fun downloadRuntime(option: JavaRuntimeOption) {
        if (_uiState.value.isBusy) return
        val updatedCfg = _uiState.value.config.copy(javaRuntime = option)
        prefsManager.saveConfig(updatedCfg)

        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    config = updatedCfg,
                    isBusy = true,
                    activeTab = 0,
                    progress = 0.05f,
                    statusText = "Downloading ${option.label} ARM64..."
                )
            }

            val res = runtimeManager.downloadAndInstallRuntime(
                option = option,
                onLog = { msg -> appendLog(msg) },
                onProgress = { stage ->
                    _uiState.update {
                        it.copy(
                            downloadStage = stage,
                            progress = stage.overallProgress,
                            statusText = "[${stage.stageName}] ${stage.currentFileLabel}"
                        )
                    }
                }
            )

            res.fold(
                onSuccess = {
                    refreshInstalledRuntimes()
        refreshInstalledNativeLibs()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "${option.label} ARM64 installed & ready!"
                        )
                    }
                },
                onFailure = { err ->
                    appendLog("[Error] Runtime download failed: ${err.message}")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Runtime error: ${err.message}"
                        )
                    }
                }
            )
        }
    }


    fun importNativeSoBundle(uri: Uri) {
        if (_uiState.value.isBusy) return
        val context = getApplication<Application>().applicationContext
        var fileName = "native_bundle.apk"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                fileName = cursor.getString(nameIndex) ?: fileName
            }
        }
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    progress = 0.45f,
                    statusText = "Extracting .so from $fileName..."
                )
            }
            val mgr = com.aether.launcher.core.NativeRendererManager(paths)
            val res = mgr.importNativeBundleFromUri(context, uri, fileName) { msg ->
                appendLog(msg)
            }
            refreshInstalledNativeLibs()
            res.fold(
                onSuccess = { count ->
                    val statusMsg = if (count > 0) {
                        "Native .so Ready ($count libs extracted!)"
                    } else {
                        "No matching .so found in $fileName"
                    }
                    appendLog("[Done] $statusMsg -> ${mgr.nativeDir.absolutePath}")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            progress = 0f,
                            statusText = statusMsg,
                            activeTab = if (count > 0) 0 else it.activeTab
                        )
                    }
                },
                onFailure = { e ->
                    appendLog("[Error] Native .so import failed: ${e.message}")
                    _uiState.update { it.copy(isBusy = false, progress = 0f, statusText = "Import Failed: ${e.message}") }
                }
            )
        }
    }

    fun importRuntimeArchive(uri: Uri, option: JavaRuntimeOption) {
        if (_uiState.value.isBusy) return
        activeJob = viewModelScope.launch {
            val contentResolver = getApplication<Application>().contentResolver
            var fileName = "runtime_${option.folderName}.tar.xz"
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIndex) ?: fileName
                }
            }

            _uiState.update {
                it.copy(
                    isBusy = true,
                    activeTab = 0,
                    progress = 0.25f,
                    statusText = "Extracting $fileName..."
                )
            }

            val res = runtimeManager.importRuntimeFromUri(
                uri = uri,
                fileName = fileName,
                option = option,
                onLog = { msg -> appendLog(msg) },
                onProgress = { stage ->
                    _uiState.update {
                        it.copy(
                            downloadStage = stage,
                            progress = stage.overallProgress,
                            statusText = "[${stage.stageName}] ${stage.currentFileLabel}"
                        )
                    }
                }
            )

            res.fold(
                onSuccess = {
                    refreshInstalledRuntimes()
        refreshInstalledNativeLibs()
                    updateJavaRuntime(option)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "${option.label} imported & ready!"
                        )
                    }
                },
                onFailure = { err ->
                    appendLog("[Error] Runtime import failed: ${err.message}")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Import failed: ${err.message}"
                        )
                    }
                }
            )
        }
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

    fun loadFabricGameVersions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFabric = true) }
            repository.fetchFabricGameVersions().fold(
                onSuccess = { gameVers ->
                    val stableVers = gameVers.filter { it.stable }
                    val listToUse = stableVers.ifEmpty { gameVers }
                    val currentTarget = _uiState.value.fabricTargetMcVersion
                    val resolvedTarget = if (currentTarget.isNotBlank()) {
                        currentTarget
                    } else {
                        listToUse.firstOrNull()?.version ?: "1.21.10"
                    }
                    _uiState.update {
                        it.copy(
                            fabricGameVersions = listToUse,
                            fabricTargetMcVersion = resolvedTarget
                        )
                    }
                    loadFabricLoadersFor(resolvedTarget)
                },
                onFailure = {
                    val fallback = listOf(
                        FabricGameVersion("1.21.10", true),
                        FabricGameVersion("1.21.8", true),
                        FabricGameVersion("1.21.5", true),
                        FabricGameVersion("1.21.4", true),
                        FabricGameVersion("1.21.1", true),
                        FabricGameVersion("1.20.4", true),
                        FabricGameVersion("1.20.1", true)
                    )
                    _uiState.update { it.copy(fabricGameVersions = fallback) }
                    loadFabricLoadersFor(_uiState.value.fabricTargetMcVersion)
                }
            )
        }
    }

    fun setFabricTargetMcVersion(mcVersion: String) {
        _uiState.update { it.copy(fabricTargetMcVersion = mcVersion) }
        if (mcVersion.isNotBlank()) {
            loadFabricLoadersFor(mcVersion.trim())
        }
    }

    fun selectFabricLoaderVersion(loaderVersion: String) {
        _uiState.update { it.copy(selectedFabricLoader = loaderVersion) }
    }

    fun loadFabricLoadersFor(mcVersion: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFabric = true) }
            repository.fetchFabricLoaders(mcVersion).fold(
                onSuccess = { loaders ->
                    // Abaikan hasil basi kalau target MC sudah diganti selagi request berjalan.
                    if (_uiState.value.fabricTargetMcVersion.trim() == mcVersion) {
                        val defaultLoader = loaders.firstOrNull { it.stable }?.version ?: loaders.firstOrNull()?.version ?: ""
                        _uiState.update {
                            it.copy(
                                fabricLoaders = loaders,
                                selectedFabricLoader = defaultLoader,
                                isLoadingFabric = false
                            )
                        }
                    }
                },
                onFailure = {
                    if (_uiState.value.fabricTargetMcVersion.trim() == mcVersion) {
                        _uiState.update {
                            it.copy(
                                fabricLoaders = emptyList(),
                                selectedFabricLoader = "",
                                isLoadingFabric = false
                            )
                        }
                    }
                }
            )
        }
    }

    fun installFabric() {
        if (_uiState.value.isBusy) return
        val mcVer = _uiState.value.fabricTargetMcVersion.trim()
        val loaderVer = _uiState.value.selectedFabricLoader.trim()
        if (mcVer.isEmpty() || loaderVer.isEmpty()) return

        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    progress = 0.05f,
                    activeTab = 0,
                    statusText = "Installing Fabric $loaderVer for MC $mcVer..."
                )
            }

            val res = repository.installFabricProfile(
                mcVersion = mcVer,
                loaderVersion = loaderVer,
                paths = paths,
                onLog = { msg -> appendLog(msg) },
                onProgress = { stage ->
                    _uiState.update {
                        it.copy(
                            downloadStage = stage,
                            progress = stage.overallProgress,
                            statusText = "[${stage.stageName}] ${stage.currentFileLabel}"
                        )
                    }
                }
            )

            res.fold(
                onSuccess = { profileId ->
                    refreshInstalledVersions()
                    val newConfig = _uiState.value.config.copy(selectedVersion = profileId)
                    prefsManager.saveConfig(newConfig)
                    _uiState.update {
                        it.copy(
                            config = newConfig,
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Fabric profile $profileId ready!"
                        )
                    }
                },
                onFailure = { err ->
                    appendLog("[Error] Fabric install failed: ${err.message}")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Fabric install failed: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun refreshModsList() {
        viewModelScope.launch(Dispatchers.IO) {
            val modFiles = paths.modsDir.listFiles()
                ?.filter { it.isFile && (it.name.endsWith(".jar", true) || it.name.endsWith(".jar.disabled", true)) }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()

            val items = modFiles.map { file ->
                val isEnabled = file.name.endsWith(".jar", ignoreCase = true)
                val cleanName = file.name
                    .removeSuffix(".disabled")
                    .removeSuffix(".DISABLED")
                    .removeSuffix(".jar")
                    .removeSuffix(".JAR")
                ModItem(
                    fileName = file.name,
                    displayName = cleanName,
                    enabled = isEnabled,
                    sizeKb = maxOf(1L, file.length() / 1024L)
                )
            }
            val index = modrinth.loadIndex(modrinthIndexFile)
            val stillInstalled = index.filter { (_, name) ->
                File(paths.modsDir, name).exists() || File(paths.modsDir, "$name.disabled").exists()
            }
            _uiState.update { it.copy(installedMods = items, modrinthInstalled = stillInstalled) }
        }
    }

    fun importModFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val contentResolver = getApplication<Application>().contentResolver
                var fileName = "imported_mod_${System.currentTimeMillis()}.jar"
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && cursor.moveToFirst()) {
                        fileName = cursor.getString(nameIndex) ?: fileName
                    }
                }
                if (!fileName.endsWith(".jar", ignoreCase = true)) {
                    fileName = "$fileName.jar"
                }

                val destFile = File(paths.modsDir, fileName)
                contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                refreshModsList()
                appendLog("[Mods] Imported $fileName into /minecraft/mods/")
            } catch (e: Exception) {
                appendLog("[Error] Failed to import mod: ${e.message}")
            }
        }
    }

    fun toggleModEnabled(mod: ModItem) {
        val currentFile = File(paths.modsDir, mod.fileName)
        if (!currentFile.exists()) return
        val newName = if (mod.enabled) {
            "${mod.fileName}.disabled"
        } else {
            mod.fileName.removeSuffix(".disabled").removeSuffix(".DISABLED")
        }
        val targetFile = File(paths.modsDir, newName)
        if (currentFile.renameTo(targetFile)) {
            refreshModsList()
            appendLog("[Mods] ${if (mod.enabled) "Disabled" else "Enabled"} ${mod.displayName}")
        }
    }

    fun deleteMod(mod: ModItem) {
        val target = File(paths.modsDir, mod.fileName)
        if (target.exists() && target.delete()) {
            refreshModsList()
            appendLog("[Mods] Deleted ${mod.fileName}")
        }
    }

    // ---------------------------------------------------------------------------------------
    // Instance: install Fabric (sekalian base Minecraft kalau belum ada)
    // ---------------------------------------------------------------------------------------

    fun installFabricInstance(mcVersion: String) {
        if (_uiState.value.isBusy) return
        val loaderVer = _uiState.value.selectedFabricLoader.trim()
        if (mcVersion.isBlank() || loaderVer.isEmpty()) return

        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    progress = 0.02f,
                    activeTab = 0,
                    downloadStage = null,
                    statusText = "Preparing Minecraft $mcVersion..."
                )
            }

            if (!paths.isVersionFullyInstalled(mcVersion)) {
                val base = _uiState.value.versions.find { it.id == mcVersion }
                    ?: MinecraftVersion(mcVersion, "release", "", "")
                val baseRes = repository.downloadFullVersion(
                    version = base,
                    paths = paths,
                    onLog = { msg -> appendLog(msg) },
                    onProgress = { stage ->
                        _uiState.update {
                            it.copy(
                                downloadStage = stage,
                                progress = stage.overallProgress * 0.85f,
                                statusText = "[${stage.stageName}] ${stage.currentFileLabel}"
                            )
                        }
                    }
                )
                if (baseRes.isFailure) {
                    refreshInstalledVersions()
                    val msg = baseRes.exceptionOrNull()?.message ?: "unknown error"
                    appendLog("[Error] $msg")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Interrupted: $msg"
                        )
                    }
                    return@launch
                }
            }

            _uiState.update { it.copy(statusText = "Installing Fabric $loaderVer for MC $mcVersion...") }
            val res = repository.installFabricProfile(
                mcVersion = mcVersion,
                loaderVersion = loaderVer,
                paths = paths,
                onLog = { msg -> appendLog(msg) },
                onProgress = { stage ->
                    _uiState.update {
                        it.copy(
                            downloadStage = stage,
                            progress = stage.overallProgress,
                            statusText = "[${stage.stageName}] ${stage.currentFileLabel}"
                        )
                    }
                }
            )

            res.fold(
                onSuccess = { profileId ->
                    refreshInstalledVersions()
                    val newConfig = _uiState.value.config.copy(selectedVersion = profileId)
                    prefsManager.saveConfig(newConfig)
                    _uiState.update {
                        it.copy(
                            config = newConfig,
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Fabric profile $profileId ready!"
                        )
                    }
                },
                onFailure = { err ->
                    refreshInstalledVersions()
                    appendLog("[Error] Fabric install failed: ${err.message}")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            downloadStage = null,
                            progress = 0f,
                            statusText = "Fabric install failed: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    // ---------------------------------------------------------------------------------------
    // Modrinth
    // ---------------------------------------------------------------------------------------

    /** Versi Minecraft dasar + apakah instance aktif adalah profil Fabric. */
    private fun resolveActiveTarget(): Pair<String, Boolean> {
        val selected = _uiState.value.config.selectedVersion
        val parent = paths.getParentVersionId(selected)
        val isFabric = parent != null && selected.contains("fabric", ignoreCase = true)
        return Pair(parent ?: selected, isFabric)
    }

    private fun ensureModrinthLoaded() {
        viewModelScope.launch {
            val target = withContext(Dispatchers.IO) { resolveActiveTarget() }
            _uiState.update {
                it.copy(modrinthTargetMc = target.first, modrinthTargetIsFabric = target.second)
            }
            val s = _uiState.value
            if (s.modrinthResults.isEmpty() || s.modrinthResultsMc != target.first) {
                runModrinthSearch(reset = true)
            }
        }
    }

    fun setModrinthQuery(query: String) {
        _uiState.update { it.copy(modrinthQuery = query) }
        modrinthSearchJob?.cancel()
        modrinthSearchJob = viewModelScope.launch {
            delay(450)
            runModrinthSearch(reset = true)
        }
    }

    fun setModrinthSort(sort: String) {
        if (_uiState.value.modrinthSort == sort) return
        _uiState.update { it.copy(modrinthSort = sort) }
        modrinthSearchJob?.cancel()
        modrinthSearchJob = viewModelScope.launch { runModrinthSearch(reset = true) }
    }

    fun loadMoreModrinth() {
        val s = _uiState.value
        if (s.isSearchingModrinth || !s.modrinthHasMore) return
        modrinthSearchJob = viewModelScope.launch { runModrinthSearch(reset = false) }
    }

    fun dismissModrinthMessage() {
        _uiState.update { it.copy(modrinthMessage = null) }
    }

    private suspend fun runModrinthSearch(reset: Boolean) {
        var mc = _uiState.value.modrinthTargetMc
        if (mc.isBlank()) {
            val target = withContext(Dispatchers.IO) { resolveActiveTarget() }
            mc = target.first
            _uiState.update {
                it.copy(modrinthTargetMc = target.first, modrinthTargetIsFabric = target.second)
            }
        }

        val s = _uiState.value
        val offset = if (reset) 0 else s.modrinthResults.size
        _uiState.update { it.copy(isSearchingModrinth = true, modrinthMessage = null) }

        modrinth.search(s.modrinthQuery, mc, s.modrinthSort, offset).fold(
            onSuccess = { page ->
                _uiState.update {
                    val merged = if (reset) page.projects else it.modrinthResults + page.projects
                    it.copy(
                        modrinthResults = merged,
                        modrinthResultsMc = mc,
                        modrinthHasMore = page.projects.isNotEmpty() && merged.size < page.totalHits,
                        isSearchingModrinth = false
                    )
                }
            },
            onFailure = { e ->
                appendLog("[Modrinth] Search gagal: ${e.message}")
                _uiState.update {
                    it.copy(
                        isSearchingModrinth = false,
                        modrinthMessage = "Gagal memuat Modrinth: ${e.message ?: "cek koneksi internet"}"
                    )
                }
            }
        )
    }

    fun installModrinthMod(project: ModrinthProject) {
        val state = _uiState.value
        if (state.installingModProjects.contains(project.projectId)) return
        if (!state.modrinthTargetIsFabric) {
            _uiState.update {
                it.copy(modrinthMessage = "Instance aktif bukan Fabric. Buka Instances, pilih versi, lalu install Fabric dulu.")
            }
            return
        }
        val mc = state.modrinthTargetMc

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    installingModProjects = it.installingModProjects + project.projectId,
                    modrinthMessage = null
                )
            }
            val res = modrinth.installMod(
                projectId = project.projectId,
                mcVersion = mc,
                modsDir = paths.modsDir,
                alreadyInstalled = _uiState.value.modrinthInstalled,
                onLog = { msg -> appendLog(msg) }
            )
            res.fold(
                onSuccess = { added ->
                    val merged = _uiState.value.modrinthInstalled + added
                    withContext(Dispatchers.IO) { modrinth.saveIndex(modrinthIndexFile, merged) }
                    appendLog("[Modrinth] ${project.title} terpasang (${added.size} file).")
                    _uiState.update {
                        it.copy(
                            installingModProjects = it.installingModProjects - project.projectId,
                            modrinthInstalled = merged,
                            modrinthMessage = "${project.title} terpasang" +
                                if (added.size > 1) " beserta ${added.size - 1} dependency." else "."
                        )
                    }
                    refreshModsList()
                },
                onFailure = { e ->
                    appendLog("[Modrinth] Gagal install ${project.title}: ${e.message}")
                    _uiState.update {
                        it.copy(
                            installingModProjects = it.installingModProjects - project.projectId,
                            modrinthMessage = "Gagal install ${project.title}: ${e.message}"
                        )
                    }
                }
            )
        }
    }

    fun refreshInstalledVersions() {
        viewModelScope.launch(Dispatchers.IO) {
            val dirs = paths.versionsDir.listFiles()?.filter { it.isDirectory } ?: emptyList()
            val completeSet = mutableSetOf<String>()
            val partialSet = mutableSetOf<String>()
            val moddedList = mutableListOf<MinecraftVersion>()

            dirs.forEach { dir ->
                val id = dir.name
                val parentId = paths.getParentVersionId(id)
                if (parentId != null) {
                    val tag = when {
                        id.contains("fabric", true) -> "FABRIC"
                        id.contains("optifine", true) -> "OPTIFINE"
                        id.contains("neoforge", true) -> "NEOFORGE"
                        id.contains("forge", true) -> "FORGE"
                        else -> "MODDED"
                    }
                    moddedList.add(
                        MinecraftVersion(
                            id = id,
                            type = "modded",
                            url = "",
                            releaseTime = "Base: $parentId",
                            loaderTag = tag
                        )
                    )
                }

                if (paths.isVersionFullyInstalled(id)) {
                    completeSet.add(id)
                } else if (paths.getVersionJarFile(id).exists() || paths.getVersionJsonFile(id).exists()) {
                    partialSet.add(id)
                }
            }

            _uiState.update {
                it.copy(
                    installedVersionIds = completeSet,
                    partialVersionIds = partialSet,
                    localModdedVersions = moddedList.sortedBy { m -> m.id }
                )
            }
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
            val parentId = paths.getParentVersionId(selectedId)
            if (parentId != null) {
                appendLog("[Modded] Profile $selectedId requires base MC $parentId. Downloading $parentId...")
                downloadFullVersion(parentId)
            } else {
                downloadFullVersion(selectedId)
            }
        } else {
            val activeRuntime = _uiState.value.config.javaRuntime
            if (!paths.isRuntimeInstalled(activeRuntime)) {
                appendLog("[Runtime] ${activeRuntime.label} belum terpasang. Memulai download otomatis ${activeRuntime.label} ARM64...")
                downloadRuntime(activeRuntime)
            } else {
                executeLaunchSequence()
            }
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
            _uiState.update { it.copy(isBusy = true, progress = 0.25f, statusText = "Resolving classpath & runtime...") }
            val spec = RuntimeBridge.buildEnvironment(paths, cfg, profile)
            val activeModsCount = _uiState.value.installedMods.count { it.enabled }

            appendLog("=== LAUNCH SPEC: MINECRAFT ${cfg.selectedVersion} ===")
            appendLog("[MainClass] ${spec.mainClass}")
            appendLog("[Classpath] ${spec.libraryCount} libraries + ${spec.effectiveJarVersion}.jar | Active Mods: $activeModsCount")
            appendLog("[Runtime] ${cfg.javaRuntime.label} verified at ${spec.envVars["JAVA_HOME"]}")
            appendLog("[Env] AETHER_RENDERER=${spec.envVars["AETHER_RENDERER"]} (${cfg.renderer.soName})")
            delay(450)

            _uiState.update { it.copy(progress = 0.9f, statusText = "Runtime & Game Files Verified!") }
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
                appendLog("[Bridge] JRE ARM64 + Game Classpath 100% READY! Launching GameActivity...")
                delay(300)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        progress = 0f,
                        statusText = "Entering Game (${cfg.selectedVersion})..."
                    )
                }
                val appContext = getApplication<Application>()
                val intent = android.content.Intent(appContext, com.aether.launcher.game.GameActivity::class.java).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
            }
        }
    }

    private fun appendLog(line: String) {
        _uiState.update { it.copy(consoleLogs = (it.consoleLogs + line).takeLast(80)) }
    }

    private fun fallbackVersions(): List<MinecraftVersion> = listOf(
        MinecraftVersion("1.21.10", "release", "", "2025-10-01"),
        MinecraftVersion("1.21.8", "release", "", "2025-07-01"),
        MinecraftVersion("1.21.4", "release", "", "2024-12-03"),
        MinecraftVersion("1.21.1", "release", "", "2024-08-08"),
        MinecraftVersion("1.20.4", "release", "", "2023-12-07"),
        MinecraftVersion("1.16.5", "release", "", "2021-01-15")
    )
}
