package com.aether.launcher.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.R
import com.aether.launcher.model.*
import com.aether.launcher.ui.theme.TextPrimary
import com.aether.launcher.ui.theme.TextSecondary
import com.aether.launcher.viewmodel.LauncherUiState
import com.aether.launcher.viewmodel.LauncherViewModel

@Composable
fun LauncherScreen(viewModel: LauncherViewModel) {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.loadLastGameBootLog()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val state by viewModel.uiState.collectAsState()
    var showAccountDialog by remember { mutableStateOf(false) }

    // Clean Modrinth-inspired matte dark palette with Aether accent
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface.copy(alpha = state.glassOpacity.coerceIn(0.88f, 1f))
    val surfaceElevated = if (state.themePreset == LauncherThemePreset.LIGHT_MODE) Color(0xFFE8EBEF) else Color(0xFF262A32)
    val borderSubtle = Color.White.copy(alpha = 0.07f)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CompactSidebar(
            activeTab = state.activeTab,
            onTabSelected = viewModel::selectTab,
            profile = state.currentProfile,
            versionName = state.announcement.versionName,
            surfaceColor = surface,
            elevatedColor = surfaceElevated,
            borderColor = borderSubtle,
            onProfileClick = { showAccountDialog = true },
            onAnnouncementClick = viewModel::openUpdateDialog
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(surface)
                .border(1.dp, borderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            when (state.activeTab) {
                0 -> CompactHomeTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    borderColor = borderSubtle,
                    onPrimaryAction = viewModel::downloadOrLaunch,
                    onCancelAction = viewModel::cancelActiveTask,
                    onOpenVersions = { viewModel.selectTab(1) },
                    onOpenMods = { viewModel.selectTab(2) },
                    onOpenSettings = { viewModel.selectTab(3) },
                    onOpenAnnouncement = viewModel::openUpdateDialog
                )
                1 -> InstancesTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    onSearchChange = viewModel::updateVersionSearch,
                    onToggleSnapshots = viewModel::toggleSnapshots,
                    onSelectVersion = viewModel::selectVersion,
                    onDownloadVersion = viewModel::downloadFullVersion,
                    onRefresh = {
                        viewModel.refreshInstalledVersions()
                        viewModel.loadMojangVersions()
                    },
                    onPrepareFabric = viewModel::setFabricTargetMcVersion,
                    onSelectLoader = viewModel::selectFabricLoaderVersion,
                    onInstallFabric = viewModel::installFabricInstance
                )
                2 -> ModsTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    onQueryChange = viewModel::setModrinthQuery,
                    onSortChange = viewModel::setModrinthSort,
                    onLoadMore = viewModel::loadMoreModrinth,
                    onInstall = viewModel::installModrinthMod,
                    onDismissMessage = viewModel::dismissModrinthMessage,
                    onImportMod = viewModel::importModFromUri,
                    onToggleMod = viewModel::toggleModEnabled,
                    onDeleteMod = viewModel::deleteMod,
                    onRefreshMods = {
                        viewModel.refreshModsList()
                        viewModel.refreshInstalledVersions()
                    },
                    onOpenInstances = { viewModel.selectTab(1) }
                )
                3 -> SettingsTab(
                    state = state,
                    onThemeChange = viewModel::setThemePreset,
                    onOpacityChange = viewModel::setGlassOpacity,
                    onRamChange = viewModel::updateRam,
                    onRendererChange = viewModel::updateRenderer,
                    onRuntimeChange = viewModel::updateJavaRuntime,
                    onDownloadRuntime = viewModel::downloadRuntime,
                    onImportRuntime = viewModel::importRuntimeArchive,
                    onImportNativeSo = viewModel::importNativeSoBundle,
                    onScaleChange = viewModel::updateResolutionScale,
                    onJvmArgsChange = viewModel::updateJvmArgs,
                    onUpdateControls = viewModel::updateControlsSettings,
                    onAddCustomButton = viewModel::addCustomControlButton,
                    onRemoveButton = viewModel::removeControlButton,
                    onResetControls = viewModel::resetControlsDefault,
                    onCheckUpdate = { viewModel.checkAppUpdate(true) },
                    onOpenAnnouncement = viewModel::openUpdateDialog
                )
            }
        }
    }

    if (showAccountDialog) {
        AccountDialog(
            state = state,
            elevatedColor = surfaceElevated,
            onDismiss = { showAccountDialog = false },
            onSelectProfile = {
                viewModel.switchProfile(it)
                showAccountDialog = false
            },
            onAddOffline = {
                viewModel.addOfflineAccount(it)
                showAccountDialog = false
            }
        )
    }

    if (state.showUpdateDialog) {
        UpdateAnnouncementDialog(
            state = state,
            elevatedColor = surfaceElevated,
            onCheckUpdate = { viewModel.checkAppUpdate(manual = true) },
            onInstallUpdate = viewModel::downloadAndInstallAppUpdate,
            onDismiss = viewModel::dismissUpdateDialog
        )
    }
}

@Composable
private fun CompactSidebar(
    activeTab: Int,
    onTabSelected: (Int) -> Unit,
    profile: PlayerProfile,
    versionName: String,
    surfaceColor: Color,
    elevatedColor: Color,
    borderColor: Color,
    onProfileClick: () -> Unit,
    onAnnouncementClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .width(156.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Minimal brand header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onAnnouncementClick() }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                AppLogoBadge(modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Aether",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextPrimary,
                        letterSpacing = (-0.2).sp
                    )
                    Text(
                        versionName,
                        fontSize = 10.sp,
                        color = TextSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            CompactNavItem("Home", Icons.Rounded.Home, activeTab == 0) { onTabSelected(0) }
            CompactNavItem("Instances", Icons.Rounded.Layers, activeTab == 1) { onTabSelected(1) }
            CompactNavItem("Mods", Icons.Rounded.Extension, activeTab == 2) { onTabSelected(2) }
            CompactNavItem("Settings", Icons.Rounded.Settings, activeTab == 3) { onTabSelected(3) }
        }

        // Minimal profile card at bottom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .clickable { onProfileClick() }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = primary, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    profile.username,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    profile.accountType.label,
                    color = TextSecondary,
                    fontSize = 9.sp
                )
            }
            Icon(Icons.Rounded.UnfoldMore, contentDescription = "Switch Account", tint = TextSecondary, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun CompactNavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val bg = if (selected) primary.copy(alpha = 0.14f) else Color.Transparent
    val contentColor = if (selected) primary else TextSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            color = if (selected) TextPrimary else TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun CompactHomeTab(
    state: LauncherUiState,
    elevatedColor: Color,
    borderColor: Color,
    onPrimaryAction: () -> Unit,
    onCancelAction: () -> Unit,
    onOpenVersions: () -> Unit,
    onOpenMods: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAnnouncement: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val isInstalled = state.installedVersionIds.contains(state.config.selectedVersion)
    val isPartial = state.partialVersionIds.contains(state.config.selectedVersion)
    val isRuntimeReady = state.installedRuntimes.contains(state.config.javaRuntime)
    val activeModsCount = state.installedMods.count { it.enabled }
    val logListState = rememberLazyListState()
    var showConsole by remember { mutableStateOf(false) }

    LaunchedEffect(state.consoleLogs.size, showConsole) {
        if (showConsole && state.consoleLogs.isNotEmpty()) {
            logListState.scrollToItem(state.consoleLogs.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Minimal Top Bar (Greeting + Update Badge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Jump back in",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    letterSpacing = (-0.2).sp
                )
                Text(
                    "Selected instance ready for launch",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(elevatedColor)
                    .border(1.dp, borderColor, RoundedCornerShape(99.dp))
                    .clickable { onOpenAnnouncement() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (state.remoteRelease?.isNewer == true) Color(0xFFF59E0B) else primary)
                )
                Text(
                    text = if (state.remoteRelease?.isNewer == true) "Update ${state.remoteRelease.versionName}" else state.announcement.versionName,
                    color = TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 2. Modrinth-style Hero Instance Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(elevatedColor)
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Instance Icon
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(primary.copy(alpha = 0.14f))
                    .border(1.dp, primary.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                AppLogoBadge(modifier = Modifier.size(34.dp))
            }

            // Instance Title + Status Pills
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    state.config.selectedVersion,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    when {
                        isInstalled && isRuntimeReady -> StatusPill("Ready", primary)
                        isInstalled && !isRuntimeReady -> StatusPill("Needs ${state.config.javaRuntime.label}", Color(0xFFF59E0B))
                        isPartial -> StatusPill("Sync Base", Color(0xFF38BDF8))
                        else -> StatusPill("Not Installed", Color(0xFFF59E0B))
                    }
                    StatusPill(state.config.renderer.shortName, Color(0xFF9BA3B0))
                    StatusPill("${state.config.ramAllocationMb} MB", Color(0xFF9BA3B0))
                    StatusPill("$activeModsCount Mods", Color(0xFF9BA3B0))
                }
            }

            // Primary Action Buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.isBusy) {
                    OutlinedButton(
                        onClick = onCancelAction,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", modifier = Modifier.size(16.dp), tint = Color(0xFFF87171))
                    }
                }

                Button(
                    onClick = onPrimaryAction,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primary,
                        contentColor = Color(0xFF0A0F0C)
                    ),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = if (isInstalled && isRuntimeReady) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            state.isBusy -> "Loading..."
                            isInstalled && isRuntimeReady -> "Play"
                            isInstalled && !isRuntimeReady -> "Get JRE"
                            isPartial -> "Sync"
                            else -> "Install"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // 3. Quick Action Row (Minimalist Cards)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MinimalQuickCard(
                title = "Instances",
                subtitle = "${state.installedVersionIds.size} installed",
                icon = Icons.Rounded.Layers,
                elevatedColor = elevatedColor,
                borderColor = borderColor,
                modifier = Modifier.weight(1f),
                onClick = onOpenVersions
            )
            MinimalQuickCard(
                title = "Browse Mods",
                subtitle = "$activeModsCount enabled",
                icon = Icons.Rounded.Extension,
                elevatedColor = elevatedColor,
                borderColor = borderColor,
                modifier = Modifier.weight(1f),
                onClick = onOpenMods
            )
            MinimalQuickCard(
                title = "Runtime & Graphics",
                subtitle = "${state.config.javaRuntime.label} • ${state.config.renderer.shortName}",
                icon = Icons.Rounded.Tune,
                elevatedColor = elevatedColor,
                borderColor = borderColor,
                modifier = Modifier.weight(1f),
                onClick = onOpenSettings
            )
        }

        // 4. Collapsible Console & Progress Footer (clean by default, expands when needed)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF121417))
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showConsole = !showConsole },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                    Text(
                        if (showConsole) "Console Output" else state.statusText,
                        color = if (showConsole) TextPrimary else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    if (showConsole) "Hide" else "Show Logs (${state.consoleLogs.size})",
                    color = primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (state.isBusy) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = primary,
                    trackColor = Color.White.copy(alpha = 0.08f)
                )
            }

            if (showConsole) {
                Spacer(Modifier.height(6.dp))
                LazyColumn(state = logListState, modifier = Modifier.fillMaxSize()) {
                    items(state.consoleLogs) { log ->
                        Text(
                            text = log,
                            color = when {
                                log.contains("[Error]") || log.contains("ERROR") || log.contains("CRASH") -> Color(0xFFF87171)
                                log.contains("[Done]") -> primary
                                log.contains("[Runtime]") || log.contains("[Fabric]") || log.contains("[Mods]") || log.contains("[Bridge]") -> Color(0xFF38BDF8)
                                else -> Color(0xFFCBD5E1)
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalQuickCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    elevatedColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(elevatedColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextSecondary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun InstancesTab(
    state: LauncherUiState,
    elevatedColor: Color,
    onSearchChange: (String) -> Unit,
    onToggleSnapshots: (Boolean) -> Unit,
    onSelectVersion: (String) -> Unit,
    onDownloadVersion: (String) -> Unit,
    onRefresh: () -> Unit,
    onPrepareFabric: (String) -> Unit,
    onSelectLoader: (String) -> Unit,
    onInstallFabric: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val query = state.versionSearchQuery.trim()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var dialogVersionId by rememberSaveable { mutableStateOf<String?>(null) }

    val vanillaFiltered = remember(state.versions, state.showSnapshots, query, filter, state.installedVersionIds, state.partialVersionIds) {
        state.versions.filter { v ->
            val typeOk = state.showSnapshots || v.type == "release"
            val queryOk = query.isEmpty() || v.id.contains(query, ignoreCase = true)
            val installedOk = filter == 0 || state.installedVersionIds.contains(v.id) || state.partialVersionIds.contains(v.id)
            typeOk && queryOk && installedOk
        }
    }
    val moddedFiltered = remember(state.localModdedVersions, query) {
        if (query.isEmpty()) state.localModdedVersions
        else state.localModdedVersions.filter { it.id.contains(query, ignoreCase = true) }
    }
    val combinedList = remember(moddedFiltered, vanillaFiltered) { moddedFiltered + vanillaFiltered }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Instances", color = scheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            SegmentedControl(
                options = listOf("All", "Installed"),
                selectedIndex = filter,
                onSelect = { filter = it }
            )
            Spacer(Modifier.weight(1f))
            OutlinedTextField(
                value = state.versionSearchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search 1.21.1...", fontSize = 11.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                modifier = Modifier
                    .width(170.dp)
                    .heightIn(min = 46.dp)
            )
            Text("Snapshots", color = scheme.onSurfaceVariant, fontSize = 11.sp)
            Switch(checked = state.showSnapshots, onCheckedChange = onToggleSnapshots)
            IconButton(onClick = onRefresh, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = scheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
            }
        }

        if (state.isLoadingVersions) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = scheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        } else if (combinedList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Tidak ada versi yang cocok.", color = scheme.onSurfaceVariant, fontSize = 12.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(items = combinedList, key = { it.id }, contentType = { it.type }) { version ->
                    val isSelected = version.id == state.config.selectedVersion
                    val isComplete = state.installedVersionIds.contains(version.id)
                    val isPartial = state.partialVersionIds.contains(version.id)
                    val isModded = version.type == "modded"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) scheme.primary.copy(alpha = 0.12f) else elevatedColor)
                            .border(1.dp, if (isSelected) scheme.primary else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable {
                                if (isModded) onSelectVersion(version.id) else dialogVersionId = version.id
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    version.id,
                                    color = scheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                StatusPill(
                                    text = version.loaderTag ?: version.type.uppercase(),
                                    color = when {
                                        version.loaderTag != null -> Color(0xFFA855F7)
                                        version.type == "release" -> scheme.secondary
                                        else -> scheme.primary
                                    }
                                )
                                if (isComplete) {
                                    StatusPill(text = "READY", color = scheme.primary)
                                } else if (isPartial) {
                                    StatusPill(text = "PARTIAL", color = Color(0xFF38BDF8))
                                }
                            }
                            Text(version.releaseTime, color = scheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                        }
                        if (isSelected) {
                            Text("Selected", color = scheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    val dialogId = dialogVersionId
    if (dialogId != null) {
        val dialogVersion = state.versions.find { it.id == dialogId }
            ?: MinecraftVersion(dialogId, "release", "", "")
        InstanceDialog(
            version = dialogVersion,
            state = state,
            onDismiss = { dialogVersionId = null },
            onPrepareFabric = onPrepareFabric,
            onSelectLoader = onSelectLoader,
            onUseVersion = { id ->
                dialogVersionId = null
                onSelectVersion(id)
            },
            onInstallVanilla = { id ->
                dialogVersionId = null
                onSelectVersion(id)
                onDownloadVersion(id)
            },
            onInstallFabric = { id ->
                dialogVersionId = null
                onInstallFabric(id)
            }
        )
    }
}

@Composable
internal fun StatusPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(text, color = color, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun AccountDialog(
    state: LauncherUiState,
    elevatedColor: Color,
    onDismiss: () -> Unit,
    onSelectProfile: (PlayerProfile) -> Unit,
    onAddOffline: (String) -> Unit
) {
    var newUsername by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Profiles", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.profiles.forEach { profile ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(elevatedColor)
                            .clickable { onSelectProfile(profile) }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(profile.username, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(profile.accountType.label, color = TextSecondary, fontSize = 10.sp)
                        }
                        if (profile == state.currentProfile) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = newUsername,
                    onValueChange = { newUsername = it },
                    label = { Text("New Offline Username", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onAddOffline(newUsername) }, modifier = Modifier.height(32.dp)) {
                Text("Add", fontSize = 11.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(32.dp)) {
                Text("Close", fontSize = 11.sp)
            }
        }
    )
}

@Composable
private fun UpdateAnnouncementDialog(
    state: LauncherUiState,
    elevatedColor: Color,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val announcement = state.announcement
    val remote = state.remoteRelease
    val hasNewer = remote?.isNewer == true
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (hasNewer) Icons.Rounded.SystemUpdate else Icons.Rounded.NewReleases,
                    contentDescription = null,
                    tint = if (hasNewer) secondary else primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        if (hasNewer) "Update Tersedia: ${remote!!.versionName}" else "What's New in ${announcement.versionName}",
                        color = TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        if (hasNewer) "${remote!!.title} • ${remote.publishedAt}" else "${announcement.title} • ${announcement.date}",
                        color = if (hasNewer) secondary else primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(elevatedColor)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasNewer) {
                    Text(
                        remote!!.releaseNotes,
                        color = TextPrimary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "• Update langsung menimpa aplikasi tanpa menghapus data Minecraft, JRE, atau akun.",
                        color = secondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    announcement.highlights.forEach { item ->
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("•", color = secondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(item, color = TextPrimary, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                }

                if (state.isDownloadingApkUpdate) {
                    LinearProgressIndicator(
                        progress = { state.apkUpdateProgress },
                        color = secondary,
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                    )
                }

                if (state.apkUpdateStatus.isNotBlank()) {
                    Text(state.apkUpdateStatus, color = primary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasNewer) {
                    Button(
                        onClick = onInstallUpdate,
                        enabled = !state.isDownloadingApkUpdate,
                        colors = ButtonDefaults.buttonColors(containerColor = secondary, contentColor = Color.Black),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(if (state.isDownloadingApkUpdate) "Downloading..." else "Update Sekarang", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onCheckUpdate,
                        enabled = !state.isCheckingUpdate,
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(if (state.isCheckingUpdate) "Checking..." else "Cek Update GitHub", fontSize = 10.sp, color = TextPrimary)
                    }
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color.Black),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Tutup", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}


@Composable
private fun AppLogoBadge(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val logoBitmap = remember {
        try {
            val drawable = androidx.core.content.ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
            if (drawable != null) {
                val w = drawable.intrinsicWidth.coerceAtLeast(48)
                val h = drawable.intrinsicHeight.coerceAtLeast(48)
                val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp.asImageBitmap()
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    if (logoBitmap != null) {
        Image(
            bitmap = logoBitmap,
            contentDescription = "Aether Logo",
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(7.dp))
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Bolt, contentDescription = "Aether", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        }
    }
}
