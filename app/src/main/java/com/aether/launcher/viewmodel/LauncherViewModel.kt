package com.aether.launcher.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.launcher.core.AetherPaths
import com.aether.launcher.core.ControlLayouts
import com.aether.launcher.core.CrashReporter
import com.aether.launcher.core.PlaytimeTracker
import com.aether.launcher.core.RuntimeResolver
import com.aether.launcher.core.PrefsManager
import com.aether.launcher.core.RuntimeBridge
import com.aether.launcher.core.RemoteAppRelease
import com.aether.launcher.core.RuntimeManager
import com.aether.launcher.core.SelfUpdater
import com.aether.launcher.model.*
import com.aether.launcher.network.MojangRepository
import com.aether.launcher.network.ModrinthRepository
import com.aether.launcher.network.ServerPinger
import com.aether.launcher.auth.ElyByAuth
import com.aether.launcher.auth.MicrosoftAuth
import com.aether.launcher.share.ModpackManager
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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

data class MsLoginUi(val userCode: String, val verificationUri: String, val status: String)

data class LauncherUiState(
    val activeTab: Int = 0,
    val themePreset: LauncherThemePreset = LauncherThemePreset.CRIMSON_CORE,
    val glassOpacity: Float = 0.85f,
    val controls: ControlsSettings = ControlsSettings(),
    val currentProfile: PlayerProfile = PlayerProfile("AetherPlayer", AccountType.OFFLINE),
    val profiles: List<PlayerProfile> = listOf(PlayerProfile("AetherPlayer", AccountType.OFFLINE)),
    val settingsSectionRequest: Int = -1,
    val crashReport: String? = null,
    val crashTitle: String = "",
    val effectiveRuntime: JavaRuntimeOption = JavaRuntimeOption.JRE_21,
    val effectiveRuntimeNote: String = "",
    val playtimeWeekMs: List<Long> = List(7) { 0L },
    val playtimeTodayIndex: Int = 0,
    val playtimeAllInstances: Boolean = true,
    val servers: List<ServerEntry> = emptyList(),
    val serverStatus: Map<String, ServerStatus> = emptyMap(),
    val pingingServers: Set<String> = emptySet(),
    val authBusy: Boolean = false,
    val authMessage: String? = null,
    val msLogin: MsLoginUi? = null,
    val msClientId: String = "",
    val shareUrl: String = "",
    val jre25Url: String = "",
    val controlLibrary: List<String> = emptyList(),
    val instanceLayoutName: String? = null,
    val layoutMessage: String? = null,
    val modpackBusy: Boolean = false,
    val modpackMessage: String? = null,
    val modpackProgress: Float = 0f,
    val lastShareCode: String? = null,
    val pendingPack: ModpackManager.Manifest? = null,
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
        versionCode = 21,
        versionName = "v0.6.0",
        title = "JRE 25, Akun Microsoft & Ely.by, Modpack, Server Status",
        date = "Dec 2026",
        highlights = listOf(
            "JRE 25 sudah dibundel di APK (arm64 & arm), terpasang otomatis saat dibutuhkan. Pilihan Java Auto / 17 / 21 / 25, Minecraft 26.x otomatis memakai JRE 25.",
            "Account Manager: Offline, Microsoft, dan Ely.by (skin & cape), skin head tampil di sidebar.",
            "Modpack .aetherpack (file atau kode 6 digit), menu Servers, floating menu in-game, layout kontrol .json, dan cursor dinamis."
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
    private val playtime = PlaytimeTracker(paths)
    private val msAuth = MicrosoftAuth()
    private val elyAuth = ElyByAuth()
    private val modpack = ModpackManager(paths)
    private val layoutStore = ControlLayouts.Store(paths)
    private var msLoginJob: Job? = null
    private var pendingPackBytes: ByteArray? = null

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

        _uiState.update {
            it.copy(
                servers = prefsManager.loadServers(),
                msClientId = prefsManager.getSetting("ms_client_id"),
                shareUrl = prefsManager.getSetting("share_url"),
                jre25Url = prefsManager.getSetting("jre25_url")
            )
        }
        // Hitung ulang JRE efektif tiap versi/pilihan Java/daftar instalasi berubah.
        viewModelScope.launch {
            _uiState
                .map { Triple(it.config.selectedVersion, it.config.autoJava to it.config.javaRuntime, it.installedVersionIds) }
                .distinctUntilChanged()
                .collect {
                    refreshEffectiveRuntime()
                    refreshControlLayouts()
                }
        }
        refreshPlaytime()
        checkForCrash()
    }

    /** Cek apakah proses game mati abnormal sejak laporan terakhir; kalau ya, tampilkan laporannya. */
    fun checkForCrash() {
        viewModelScope.launch(Dispatchers.IO) {
            val after = prefsManager.getSetting("last_crash_ts", "0").toLongOrNull() ?: 0L
            val s = _uiState.value
            val info = "instance=${s.config.selectedVersion}, Java=${s.effectiveRuntime.label}, " +
                "RAM=${s.config.ramAllocationMb} MB, renderer=${s.config.renderer.shortName}"
            val report = CrashReporter.collect(getApplication<Application>(), paths, after, info) ?: return@launch
            prefsManager.putSetting("last_crash_ts", report.timestamp.toString())
            appendLog("[Error] Game berhenti tiba-tiba: ${report.title}. Detail ada di laporan crash.")
            _uiState.update { it.copy(crashReport = report.text, crashTitle = report.title) }
        }
    }

    fun showLastCrashReport() {
        viewModelScope.launch(Dispatchers.IO) {
            val text = CrashReporter.latestSavedReport(paths) ?: "Belum ada laporan crash."
            _uiState.update { it.copy(crashReport = text, crashTitle = "laporan terakhir") }
        }
    }

    fun dismissCrashReport() {
        _uiState.update { it.copy(crashReport = null) }
    }

    private fun refreshEffectiveRuntime() {
        viewModelScope.launch(Dispatchers.IO) {
            val res = RuntimeResolver.resolve(paths, _uiState.value.config)
            _uiState.update { it.copy(effectiveRuntime = res.option, effectiveRuntimeNote = res.note) }
        }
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
            0 -> refreshPlaytime()
            1 -> if (_uiState.value.installedVersionIds.isEmpty()) refreshInstalledVersions()
            4 -> refreshServers()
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

    fun openSettingsSection(index: Int) {
        _uiState.update { it.copy(activeTab = 3, settingsSectionRequest = index) }
        refreshInstalledRuntimes()
    }

    fun consumeSettingsSection() {
        _uiState.update { it.copy(settingsSectionRequest = -1) }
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
        val newConfig = _uiState.value.config.copy(javaRuntime = runtime, autoJava = false)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
        appendLog("[Runtime] Java manual: ${runtime.label}")
    }

    fun setAutoJava(enabled: Boolean) {
        val newConfig = _uiState.value.config.copy(autoJava = enabled)
        prefsManager.saveConfig(newConfig)
        _uiState.update { it.copy(config = newConfig) }
        appendLog(if (enabled) "[Runtime] Java otomatis dipilih dari versi Minecraft." else "[Runtime] Java manual: ${newConfig.javaRuntime.label}")
    }

    fun setJre25Url(url: String) {
        prefsManager.putSetting("jre25_url", url.trim())
        _uiState.update { it.copy(jre25Url = url.trim()) }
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
        val currentCfg = _uiState.value.config
        val updatedCfg = if (currentCfg.autoJava) currentCfg else currentCfg.copy(javaRuntime = option)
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
        val name = username.trim()
        if (name.isBlank()) return
        if (!name.matches(Regex("[A-Za-z0-9_]{3,16}"))) {
            _uiState.update { it.copy(authMessage = "Username offline: 3-16 karakter huruf, angka, atau underscore.") }
            return
        }
        val profile = PlayerProfile(name, AccountType.OFFLINE, uuid = RuntimeBridge.offlineUuid(name))
        upsertProfile(profile, makeActive = true)
        _uiState.update { it.copy(authMessage = "Akun offline $name ditambahkan.") }
        appendLog("[Auth] Added offline account: ${profile.username}")
    }

    private fun upsertProfile(profile: PlayerProfile, makeActive: Boolean) {
        val state = _uiState.value
        val exists = state.profiles.any { it.key == profile.key }
        val updated = if (exists) state.profiles.map { if (it.key == profile.key) profile else it } else state.profiles + profile
        val current = if (makeActive || state.currentProfile.key == profile.key) profile else state.currentProfile
        prefsManager.saveProfiles(updated, current)
        _uiState.update { it.copy(profiles = updated, currentProfile = current) }
    }

    fun removeAccount(profile: PlayerProfile) {
        val state = _uiState.value
        var remaining = state.profiles.filter { it.key != profile.key }
        if (remaining.isEmpty()) {
            remaining = listOf(PlayerProfile("AetherPlayer", AccountType.OFFLINE, uuid = RuntimeBridge.offlineUuid("AetherPlayer")))
        }
        val current = if (state.currentProfile.key == profile.key) remaining.first() else state.currentProfile
        prefsManager.saveProfiles(remaining, current)
        _uiState.update { it.copy(profiles = remaining, currentProfile = current, authMessage = "Akun ${profile.username} dihapus.") }
        appendLog("[Auth] Removed account: ${profile.username} (${profile.accountType.label})")
    }

    fun dismissAuthMessage() {
        _uiState.update { it.copy(authMessage = null) }
    }

    fun setMsClientId(id: String) {
        prefsManager.putSetting("ms_client_id", id.trim())
        _uiState.update { it.copy(msClientId = id.trim()) }
    }

    fun loginElyBy(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(authMessage = "Isi username/email dan password Ely.by.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authMessage = null) }
            elyAuth.login(username, password).fold(
                onSuccess = { p ->
                    upsertProfile(p, makeActive = true)
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            authMessage = "Login Ely.by berhasil: ${p.username}" + if (p.capeUrl != null) " (skin + cape)" else ""
                        )
                    }
                    appendLog("[Auth] Ely.by login OK: ${p.username}")
                },
                onFailure = { e ->
                    _uiState.update { it.copy(authBusy = false, authMessage = e.message ?: "Login Ely.by gagal.") }
                }
            )
        }
    }

    fun startMicrosoftLogin() {
        val clientId = _uiState.value.msClientId.trim()
        if (clientId.isBlank()) {
            _uiState.update { it.copy(authMessage = "Isi Azure Client ID dulu (lihat petunjuk di Account Manager).") }
            return
        }
        msLoginJob?.cancel()
        msLoginJob = viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authMessage = null, msLogin = MsLoginUi("", "", "Meminta kode login...")) }
            val code = msAuth.requestDeviceCode(clientId).getOrElse { e ->
                _uiState.update { it.copy(authBusy = false, msLogin = null, authMessage = e.message ?: "Gagal memulai login Microsoft.") }
                return@launch
            }
            _uiState.update { it.copy(msLogin = MsLoginUi(code.userCode, code.verificationUri, "Menunggu login di browser...")) }
            msAuth.awaitLogin(clientId, code).fold(
                onSuccess = { p ->
                    upsertProfile(p, makeActive = true)
                    _uiState.update { it.copy(authBusy = false, msLogin = null, authMessage = "Login Microsoft berhasil: ${p.username}") }
                    appendLog("[Auth] Microsoft login OK: ${p.username}")
                },
                onFailure = { e ->
                    _uiState.update { it.copy(authBusy = false, msLogin = null, authMessage = e.message ?: "Login Microsoft gagal.") }
                }
            )
        }
    }

    fun cancelMicrosoftLogin() {
        msLoginJob?.cancel()
        _uiState.update { it.copy(authBusy = false, msLogin = null) }
    }

    /** Pastikan token akun masih berlaku sebelum launch. Null = gagal (pesan sudah dicatat di log). */
    private suspend fun ensureFreshSession(profile: PlayerProfile): PlayerProfile? {
        return when (profile.accountType) {
            AccountType.OFFLINE -> profile
            AccountType.MICROSOFT -> {
                if (profile.expiresAtMs - System.currentTimeMillis() > 120_000L) {
                    profile
                } else {
                    val clientId = _uiState.value.msClientId
                    if (clientId.isBlank()) {
                        appendLog("[Auth] Azure Client ID belum diisi, tidak bisa memperbarui sesi Microsoft.")
                        null
                    } else {
                        msAuth.refresh(clientId, profile).fold(
                            onSuccess = { fresh ->
                                upsertProfile(fresh, makeActive = true)
                                appendLog("[Auth] Sesi Microsoft diperbarui.")
                                fresh
                            },
                            onFailure = { e ->
                                appendLog("[Auth] ${e.message}")
                                null
                            }
                        )
                    }
                }
            }
            AccountType.ELY_BY -> elyAuth.ensureValid(profile).fold(
                onSuccess = { fresh ->
                    if (fresh != profile) upsertProfile(fresh, makeActive = true)
                    fresh
                },
                onFailure = { e ->
                    appendLog("[Auth] ${e.message}")
                    null
                }
            )
        }
    }

    // ---------------------------------------------------------------------------------------
    // Playtime
    // ---------------------------------------------------------------------------------------

    fun refreshPlaytime() {
        viewModelScope.launch(Dispatchers.IO) {
            val s = _uiState.value
            val instance = if (s.playtimeAllInstances) null else s.config.selectedVersion
            val week = playtime.weekTotalsMs(instance)
            _uiState.update { it.copy(playtimeWeekMs = week, playtimeTodayIndex = playtime.todayIndex()) }
        }
    }

    fun setPlaytimeScope(allInstances: Boolean) {
        _uiState.update { it.copy(playtimeAllInstances = allInstances) }
        refreshPlaytime()
    }

    // ---------------------------------------------------------------------------------------
    // Servers
    // ---------------------------------------------------------------------------------------

    fun addServer(name: String, address: String) {
        val addr = address.trim()
        if (addr.isBlank()) return
        var host = addr
        var port = 25565
        val idx = addr.lastIndexOf(':')
        if (idx > 0 && addr.indexOf(':') == idx) {
            val p = addr.substring(idx + 1).toIntOrNull()
            if (p != null && p in 1..65535) {
                host = addr.substring(0, idx)
                port = p
            }
        }
        val entry = ServerEntry(
            id = System.currentTimeMillis().toString(),
            name = name.trim().ifBlank { host },
            host = host,
            port = port
        )
        val list = _uiState.value.servers + entry
        prefsManager.saveServers(list)
        _uiState.update { it.copy(servers = list) }
        refreshServers(entry.id)
    }

    fun removeServer(id: String) {
        val list = _uiState.value.servers.filter { it.id != id }
        prefsManager.saveServers(list)
        _uiState.update { it.copy(servers = list, serverStatus = it.serverStatus - id) }
    }

    fun refreshServers(onlyId: String? = null) {
        val targets = _uiState.value.servers.filter { onlyId == null || it.id == onlyId }
        targets.forEach { server ->
            if (_uiState.value.pingingServers.contains(server.id)) return@forEach
            viewModelScope.launch {
                _uiState.update { it.copy(pingingServers = it.pingingServers + server.id) }
                val status = ServerPinger.ping(server.host, server.port)
                _uiState.update {
                    it.copy(
                        serverStatus = it.serverStatus + (server.id to status),
                        pingingServers = it.pingingServers - server.id
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Layout kontrol (.json, per instance)
    // ---------------------------------------------------------------------------------------

    fun refreshControlLayouts() {
        viewModelScope.launch(Dispatchers.IO) {
            val names = layoutStore.listLibrary().map { it.name }
            val instance = layoutStore.loadForInstance(_uiState.value.config.selectedVersion)
            _uiState.update { it.copy(controlLibrary = names, instanceLayoutName = instance?.name) }
        }
    }

    private fun layoutMessage(text: String) {
        _uiState.update { it.copy(layoutMessage = text) }
    }

    fun dismissLayoutMessage() {
        _uiState.update { it.copy(layoutMessage = null) }
    }

    fun applyLayoutPreset(name: String) {
        val layout = ControlLayouts.preset(name)
        layoutStore.saveForInstance(_uiState.value.config.selectedVersion, layout)
        layoutMessage("Layout ${layout.name} dipakai untuk ${_uiState.value.config.selectedVersion}.")
        refreshControlLayouts()
    }

    fun applyLibraryLayout(name: String) {
        val layout = layoutStore.listLibrary().firstOrNull { it.name == name } ?: return
        layoutStore.saveForInstance(_uiState.value.config.selectedVersion, layout)
        layoutMessage("Layout $name dipakai untuk ${_uiState.value.config.selectedVersion}.")
        refreshControlLayouts()
    }

    fun resetInstanceLayout() {
        layoutStore.clearForInstance(_uiState.value.config.selectedVersion)
        layoutMessage("Layout instance dikembalikan ke layout global.")
        refreshControlLayouts()
    }

    /** Simpan layout instance aktif (atau layout global) ke perpustakaan dengan nama baru. */
    fun saveLayoutToLibrary(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val s = _uiState.value
        val buttons = layoutStore.loadForInstance(s.config.selectedVersion)?.buttons ?: s.controls.buttons
        layoutStore.saveLibrary(ControlLayouts.Layout(clean, buttons))
        layoutMessage("Layout \"$clean\" disimpan.")
        refreshControlLayouts()
    }

    fun deleteLibraryLayout(name: String) {
        layoutStore.deleteLibrary(name)
        layoutMessage("Layout $name dihapus.")
        refreshControlLayouts()
    }

    fun importLayoutFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } ?: throw IllegalStateException("File tidak bisa dibaca.")
                val parsed = ControlLayouts.fromJson(text, "Imported")
                withContext(Dispatchers.IO) { layoutStore.saveLibrary(parsed.layout) }
                val skipNote = if (parsed.skipped > 0) " (${parsed.skipped} tombol tidak valid dilewati)" else ""
                layoutMessage("Layout \"${parsed.layout.name}\" diimpor$skipNote.")
                refreshControlLayouts()
            } catch (e: Exception) {
                layoutMessage("Import gagal: ${e.message}")
            }
        }
    }

    fun exportLayoutToUri(uri: Uri, name: String) {
        viewModelScope.launch {
            try {
                val layout = layoutStore.listLibrary().firstOrNull { it.name == name }
                    ?: throw IllegalStateException("Layout tidak ditemukan.")
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                        it.write(ControlLayouts.toJson(layout).toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Tidak bisa menulis file.")
                }
                layoutMessage("Layout $name diekspor.")
            } catch (e: Exception) {
                layoutMessage("Ekspor gagal: ${e.message}")
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Modpack (.aetherpack / kode share)
    // ---------------------------------------------------------------------------------------

    fun setShareUrl(url: String) {
        prefsManager.putSetting("share_url", url.trim())
        _uiState.update { it.copy(shareUrl = url.trim()) }
    }

    fun dismissModpackMessage() {
        _uiState.update { it.copy(modpackMessage = null) }
    }

    private fun packMessage(text: String) {
        _uiState.update { it.copy(modpackMessage = text) }
    }

    fun exportModpackToUri(uri: Uri, name: String) {
        if (_uiState.value.modpackBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(modpackBusy = true, modpackMessage = null, modpackProgress = 0f) }
            val selected = _uiState.value.config.selectedVersion
            val res = withContext(Dispatchers.IO) {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                if (out == null) {
                    Result.failure<ModpackManager.ExportResult>(IllegalStateException("Tidak bisa menulis file."))
                } else {
                    modpack.export(out, name, selected, includeJars = true, maxConfigBytes = 20L * 1024 * 1024) { appendLog(it) }
                }
            }
            res.fold(
                onSuccess = { r ->
                    packMessage("Pack diekspor: ${r.mods} mod (${r.embedded} dibawa langsung), ${r.configFiles} file config.")
                },
                onFailure = { e -> packMessage("Ekspor gagal: ${e.message}") }
            )
            _uiState.update { it.copy(modpackBusy = false) }
        }
    }

    fun createShareCode(name: String) {
        if (_uiState.value.modpackBusy) return
        val base = _uiState.value.shareUrl
        if (!base.startsWith("http")) {
            packMessage("Isi URL server share dulu (lihat tools/share-backend/README.md).")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(modpackBusy = true, modpackMessage = null, lastShareCode = null) }
            val selected = _uiState.value.config.selectedVersion
            val packed = modpack.exportToBytes(name, selected) { appendLog(it) }
            packed.fold(
                onSuccess = { (bytes, info) ->
                    modpack.uploadCode(base, bytes).fold(
                        onSuccess = { code ->
                            val skipNote = if (info.skipped > 0) " ${info.skipped} mod non-Modrinth tidak ikut." else ""
                            _uiState.update { it.copy(lastShareCode = code) }
                            packMessage("Kode share siap (berlaku 7 hari).$skipNote")
                        },
                        onFailure = { e -> packMessage("Upload gagal: ${e.message}") }
                    )
                },
                onFailure = { e -> packMessage("Gagal membuat pack: ${e.message}") }
            )
            _uiState.update { it.copy(modpackBusy = false) }
        }
    }

    fun inspectPackFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(modpackBusy = true, modpackMessage = null, pendingPack = null) }
            try {
                val bytes = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: throw IllegalStateException("File tidak bisa dibaca.")
                loadPendingPack(bytes)
            } catch (e: Exception) {
                packMessage("Import gagal: ${e.message}")
            }
            _uiState.update { it.copy(modpackBusy = false) }
        }
    }

    fun inspectPackFromCode(code: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(modpackBusy = true, modpackMessage = null, pendingPack = null) }
            modpack.downloadCode(_uiState.value.shareUrl, code.trim()).fold(
                onSuccess = { bytes ->
                    try {
                        loadPendingPack(bytes)
                    } catch (e: Exception) {
                        packMessage("Import gagal: ${e.message}")
                    }
                },
                onFailure = { e -> packMessage(e.message ?: "Gagal mengambil pack.") }
            )
            _uiState.update { it.copy(modpackBusy = false) }
        }
    }

    private suspend fun loadPendingPack(bytes: ByteArray) {
        val manifest = modpack.readManifest(bytes).getOrThrow()
        pendingPackBytes = bytes
        _uiState.update { it.copy(pendingPack = manifest) }
    }

    fun cancelPendingPack() {
        pendingPackBytes = null
        _uiState.update { it.copy(pendingPack = null) }
    }

    fun confirmImportPack(replaceMods: Boolean) {
        val bytes = pendingPackBytes ?: return
        val manifest = _uiState.value.pendingPack ?: return
        if (_uiState.value.modpackBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(modpackBusy = true, modpackProgress = 0f, modpackMessage = null) }
            val res = modpack.importPack(bytes, replaceMods, { appendLog(it) }) { p, label ->
                _uiState.update { it.copy(modpackProgress = p, modpackMessage = "Mengunduh mod: $label") }
            }
            pendingPackBytes = null
            res.fold(
                onSuccess = { r ->
                    val merged = _uiState.value.modrinthInstalled + r.indexAdditions
                    withContext(Dispatchers.IO) { modrinth.saveIndex(modrinthIndexFile, merged) }
                    refreshModsList()
                    val failNote = if (r.failed.isNotEmpty()) " ${r.failed.size} mod gagal: ${r.failed.first()}" else ""
                    _uiState.update {
                        it.copy(
                            pendingPack = null,
                            modpackBusy = false,
                            modpackProgress = 0f,
                            modpackMessage = "Pack \"${manifest.name}\" diimpor: ${r.installed} mod, ${r.configFiles} config.$failNote"
                        )
                    }
                    setupPackInstance(manifest)
                },
                onFailure = { e ->
                    _uiState.update { it.copy(pendingPack = null, modpackBusy = false, modpackMessage = "Import gagal: ${e.message}") }
                }
            )
        }
    }

    /** Pasang Minecraft + Fabric sesuai manifest, atau cukup pilih kalau sudah ada. */
    private fun setupPackInstance(manifest: ModpackManager.Manifest) {
        if (manifest.loader == "fabric" && manifest.loaderVersion.isNotBlank()) {
            val profileId = "fabric-loader-${manifest.loaderVersion}-${manifest.minecraft}"
            if (paths.isVersionFullyInstalled(profileId)) {
                selectVersion(profileId)
            } else {
                installFabricInstanceWithLoader(manifest.minecraft, manifest.loaderVersion)
            }
        } else {
            if (paths.isVersionFullyInstalled(manifest.minecraft)) selectVersion(manifest.minecraft)
            else {
                selectVersion(manifest.minecraft)
                downloadFullVersion(manifest.minecraft)
            }
        }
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
        installFabricInstanceWithLoader(mcVersion, _uiState.value.selectedFabricLoader)
    }

    fun installFabricInstanceWithLoader(mcVersion: String, loaderVersion: String) {
        if (_uiState.value.isBusy) return
        val loaderVer = loaderVersion.trim()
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
            val resolution = RuntimeResolver.resolve(paths, _uiState.value.config)
            val activeRuntime = resolution.option
            if (resolution.overridden) appendLog("[Runtime] ${resolution.note}")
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

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, progress = 0.15f, statusText = "Memeriksa sesi akun...") }
            val fresh = ensureFreshSession(_uiState.value.currentProfile)
            if (fresh == null) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        progress = 0f,
                        statusText = "Sesi akun ${it.currentProfile.accountType.label} bermasalah. Buka Settings > Accounts."
                    )
                }
                return@launch
            }
            val profile = fresh
            if (profile.accountType == AccountType.ELY_BY) {
                elyAuth.ensureAuthlibInjector(RuntimeBridge.authlibInjectorJar(paths)) { msg -> appendLog(msg) }
            }

            _uiState.update { it.copy(progress = 0.25f, statusText = "Resolving classpath & runtime...") }
            val spec = RuntimeBridge.buildEnvironment(paths, cfg, profile)
            val activeModsCount = _uiState.value.installedMods.count { it.enabled }

            appendLog("=== LAUNCH SPEC: MINECRAFT ${cfg.selectedVersion} ===")
            appendLog("[MainClass] ${spec.mainClass}")
            appendLog("[Classpath] ${spec.libraryCount} libraries + ${spec.effectiveJarVersion}.jar | Active Mods: $activeModsCount")
            appendLog("[Runtime] ${spec.runtime.label} verified at ${spec.envVars["JAVA_HOME"]}")
            spec.notes.forEach { appendLog("[Runtime] $it") }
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
                    putExtra("launch_json", prefsManager.encodeLaunch(cfg, profile))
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
