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
    val surfaceElevated = Color(0xFF262A32)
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
                1 -> CompactVersionsTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    onSearchChange = viewModel::updateVersionSearch,
                    onToggleSnapshots = viewModel::toggleSnapshots,
                    onSelectVersion = viewModel::selectVersion,
                    onDownloadVersion = viewModel::downloadFullVersion,
                    onRefresh = {
                        viewModel.refreshInstalledVersions()
                        viewModel.loadMojangVersions()
                    }
                )
                2 -> CompactModsAndLoadersTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    pathsSummary = viewModel.paths.rootDir.absolutePath,
                    onSelectTargetMc = viewModel::setFabricTargetMcVersion,
                    onSelectLoader = viewModel::selectFabricLoaderVersion,
                    onInstallFabric = viewModel::installFabric,
                    onRefreshFabricVersions = viewModel::loadFabricGameVersions,
                    onImportMod = viewModel::importModFromUri,
                    onToggleMod = viewModel::toggleModEnabled,
                    onDeleteMod = viewModel::deleteMod,
                    onRefreshMods = {
                        viewModel.refreshModsList()
                        viewModel.refreshInstalledVersions()
                    }
                )
                3 -> CompactSettingsAndThemeTab(
                    state = state,
                    elevatedColor = surfaceElevated,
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
                    onResetControls = viewModel::resetControlsDefault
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
                title = "Switch Version",
                subtitle = "${state.installedVersionIds.size} installed",
                icon = Icons.Rounded.Layers,
                elevatedColor = elevatedColor,
                borderColor = borderColor,
                modifier = Modifier.weight(1f),
                onClick = onOpenVersions
            )
            MinimalQuickCard(
                title = "Manage Mods",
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
private fun CompactVersionsTab(
    state: LauncherUiState,
    elevatedColor: Color,
    onSearchChange: (String) -> Unit,
    onToggleSnapshots: (Boolean) -> Unit,
    onSelectVersion: (String) -> Unit,
    onDownloadVersion: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val query = state.versionSearchQuery.trim()

    val vanillaFiltered = remember(state.versions, state.showSnapshots, query) {
        state.versions.filter { v ->
            val typeOk = state.showSnapshots || v.type == "release"
            val queryOk = query.isEmpty() || v.id.contains(query, ignoreCase = true)
            typeOk && queryOk
        }
    }
    val moddedFiltered = remember(state.localModdedVersions, query) {
        if (query.isEmpty()) state.localModdedVersions
        else state.localModdedVersions.filter { it.id.contains(query, ignoreCase = true) }
    }
    val combinedList = remember(moddedFiltered, vanillaFiltered) {
        moddedFiltered + vanillaFiltered
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Versions (${combinedList.size})", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = state.versionSearchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Cari 1.21.10...", fontSize = 10.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                    modifier = Modifier.width(135.dp).height(44.dp)
                )
                Text("Snapshots", color = TextSecondary, fontSize = 10.sp)
                Switch(
                    checked = state.showSnapshots,
                    onCheckedChange = onToggleSnapshots,
                    modifier = Modifier.height(22.dp)
                )
                IconButton(onClick = onRefresh, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = primary, modifier = Modifier.size(16.dp))
                }
            }
        }

        if (state.isLoadingVersions) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                items(items = combinedList, key = { it.id }, contentType = { it.type }) { version ->
                    val isSelected = version.id == state.config.selectedVersion
                    val isComplete = state.installedVersionIds.contains(version.id)
                    val isPartial = state.partialVersionIds.contains(version.id)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) primary.copy(alpha = 0.14f) else elevatedColor)
                            .border(1.dp, if (isSelected) primary else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { onSelectVersion(version.id) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                version.id,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            StatusPill(
                                text = version.loaderTag ?: version.type.uppercase(),
                                color = when {
                                    version.loaderTag != null -> Color(0xFFA855F7)
                                    version.type == "release" -> secondary
                                    else -> primary
                                }
                            )
                            if (isComplete) {
                                StatusPill(text = "READY", color = secondary)
                            } else if (isPartial) {
                                StatusPill(text = "PARTIAL", color = Color(0xFF38BDF8))
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(version.releaseTime, color = TextSecondary, fontSize = 10.sp)
                            if (!isComplete && version.type != "modded") {
                                IconButton(
                                    onClick = {
                                        onSelectVersion(version.id)
                                        onDownloadVersion(version.id)
                                    },
                                    enabled = !state.isBusy,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Install", tint = primary, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactModsAndLoadersTab(
    state: LauncherUiState,
    elevatedColor: Color,
    pathsSummary: String,
    onSelectTargetMc: (String) -> Unit,
    onSelectLoader: (String) -> Unit,
    onInstallFabric: () -> Unit,
    onRefreshFabricVersions: () -> Unit,
    onImportMod: (Uri) -> Unit,
    onToggleMod: (ModItem) -> Unit,
    onDeleteMod: (ModItem) -> Unit,
    onRefreshMods: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    val jarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportMod(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Text("Fabric Loader Auto-Installer", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(text = "FABRIC META LIVE", color = primary)
                    IconButton(onClick = onRefreshFabricVersions, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload Fabric Versions", tint = primary, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.fabricTargetMcVersion,
                    onValueChange = onSelectTargetMc,
                    label = { Text("MC Version (e.g. 1.21.10)", fontSize = 9.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.width(155.dp)
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.fabricGameVersions.take(20).forEach { gameVer ->
                        val selected = state.fabricTargetMcVersion == gameVer.version
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) primary.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.25f))
                                .border(1.dp, if (selected) primary else Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { onSelectTargetMc(gameVer.version) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(gameVer.version, color = if (selected) primary else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.isLoadingFabric) {
                    Text("Fetching Fabric loaders for ${state.fabricTargetMcVersion}...", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                } else if (state.fabricLoaders.isEmpty()) {
                    Text("No Fabric loader found for '${state.fabricTargetMcVersion}'", color = Color(0xFFF59E0B), fontSize = 10.sp, modifier = Modifier.weight(1f))
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        state.fabricLoaders.take(8).forEach { loader ->
                            val selected = state.selectedFabricLoader == loader.version
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) secondary.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.25f))
                                    .border(1.dp, if (selected) secondary else Color.Transparent, RoundedCornerShape(6.dp))
                                    .clickable { onSelectLoader(loader.version) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    loader.version,
                                    color = if (selected) secondary else TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onInstallFabric,
                    enabled = !state.isBusy && state.selectedFabricLoader.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color.Black),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Install Fabric", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mods Folder (${state.installedMods.size} files)", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallActionChip(
                        text = "+ Import .jar",
                        icon = Icons.Rounded.UploadFile,
                        onClick = { jarPickerLauncher.launch(arrayOf("application/java-archive", "application/octet-stream", "*/*")) }
                    )
                    IconButton(onClick = onRefreshMods, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Mods", tint = primary, modifier = Modifier.size(15.dp))
                    }
                }
            }

            if (state.installedMods.isEmpty()) {
                Text(
                    "Belum ada mod di /minecraft/mods/. Klik '+ Import .jar' untuk memasukkan Fabric API, Sodium, Iris, OptiFabric, dll.",
                    color = TextSecondary,
                    fontSize = 10.sp
                )
            } else {
                state.installedMods.forEach { mod ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.Black.copy(alpha = 0.25f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                mod.displayName,
                                color = if (mod.enabled) TextPrimary else TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${mod.sizeKb} KB • ${if (mod.enabled) "ENABLED" else "DISABLED"}",
                                color = if (mod.enabled) secondary else Color(0xFFF59E0B),
                                fontSize = 9.sp
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Switch(
                                checked = mod.enabled,
                                onCheckedChange = { onToggleMod(mod) },
                                modifier = Modifier.height(22.dp)
                            )
                            IconButton(onClick = { onDeleteMod(mod) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFF87171), modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("OPTIFINE / FORGE / NEOFORGE GUIDE", color = primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("• OptiFine (Fabric): Import OptiFine_HD_U.jar + OptiFabric.jar lewat tombol '+ Import .jar' di atas.", color = TextSecondary, fontSize = 10.sp)
            Text("• OptiFine / Forge Profile: Copy folder profil ke $pathsSummary/minecraft/versions/ lalu pilih di tab Versions.", color = TextSecondary, fontSize = 10.sp)
        }
    }
}

@Composable
private fun CompactSettingsAndThemeTab(
    state: LauncherUiState,
    elevatedColor: Color,
    onThemeChange: (LauncherThemePreset) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onRamChange: (Int) -> Unit,
    onRendererChange: (RendererBackend) -> Unit,
    onRuntimeChange: (JavaRuntimeOption) -> Unit,
    onDownloadRuntime: (JavaRuntimeOption) -> Unit,
    onImportRuntime: (Uri, JavaRuntimeOption) -> Unit,
    onImportNativeSo: (Uri) -> Unit,
    onScaleChange: (Float) -> Unit,
    onJvmArgsChange: (String) -> Unit,
    onUpdateControls: (ControlsSettings) -> Unit,
    onAddCustomButton: (String, String) -> Unit,
    onRemoveButton: (String) -> Unit,
    onResetControls: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    var pendingImportOption by remember { mutableStateOf(JavaRuntimeOption.JRE_21) }

    val runtimePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportRuntime(uri, pendingImportOption)
        }
    }

    val nativeSoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportNativeSo(uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "settings_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Java Runtime Manager, Renderer & Theme", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                StatusPill(text = "AUTO-SAVED", color = secondary)
            }
        }
        item(key = "settings_body") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {

        // 1. Appearance / Theme Mode (Light / Dark / AMOLED)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                Text("Tampilan & Tema (Light / Dark / AMOLED)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    LauncherThemePreset.LIGHT_MODE to "Light Mode",
                    LauncherThemePreset.AETHER_SLATE to "Dark Mode",
                    LauncherThemePreset.AMOLED_MODE to "AMOLED Mode"
                ).forEach { (preset, label) ->
                    val selected = state.themePreset == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) primary.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.22f))
                            .border(1.dp, if (selected) primary else Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                            .clickable { onThemeChange(preset) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (selected) primary else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Text("Java Runtime ARM64 (Auto-Download / Import .tar.xz)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                StatusPill(text = "INTERNAL EXEC", color = secondary)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                JavaRuntimeOption.entries.forEach { rt ->
                    val selected = state.config.javaRuntime == rt
                    val installed = state.installedRuntimes.contains(rt)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) primary.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.25f))
                            .border(1.dp, if (selected) primary else Color.White.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                            .clickable { onRuntimeChange(rt) }
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(rt.label, color = if (selected) primary else TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            StatusPill(
                                text = if (installed) "INSTALLED" else "MISSING",
                                color = if (installed) secondary else Color(0xFFF59E0B)
                            )
                        }
                        Text(rt.description, color = TextSecondary, fontSize = 9.sp)

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onDownloadRuntime(rt) },
                                enabled = !state.isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (installed) Color.White.copy(alpha = 0.12f) else primary,
                                    contentColor = if (installed) TextPrimary else Color.Black
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f).height(26.dp)
                            ) {
                                Text(if (installed) "Reinstall" else "Download", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    pendingImportOption = rt
                                    runtimePickerLauncher.launch(arrayOf("*/*"))
                                },
                                enabled = !state.isBusy,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("Import", fontSize = 9.sp, color = TextPrimary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = { nativeSoPickerLauncher.launch(arrayOf("*/*")) },
                enabled = !state.isBusy,
                shape = RoundedCornerShape(7.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().height(30.dp)
            ) {
                Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (state.isBusy) state.statusText else "Import Native Renderer & GLFW (.so / .apk / .zip)", fontSize = 10.sp)
            }
            if (state.installedNativeSoFiles.isNotEmpty()) {
                Text(
                    text = "Native .so Ready (${state.installedNativeSoFiles.size}): ${state.installedNativeSoFiles.joinToString(", ")}",
                    color = secondary,
                    fontSize = 9.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "Native .so: Belum terpasang (Import APK Pojav/MojoLauncher atau akan auto-ekstrak saat Play)",
                    color = TextSecondary,
                    fontSize = 9.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Graphics Renderer (LTW / GL4ES / Zink / ANGLE)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RendererBackend.entries.forEach { backend ->
                    val selected = state.config.renderer == backend
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) primary.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.25f))
                            .border(1.dp, if (selected) primary else Color.White.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                            .clickable { onRendererChange(backend) }
                            .padding(7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(backend.shortName, color = if (selected) primary else TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(backend.badge, color = primary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(backend.soName, color = TextSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Launcher Theme & Glassmorphism", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LauncherThemePreset.entries.forEach { preset ->
                    val selected = state.themePreset == preset
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color(preset.primaryHex).copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.25f))
                            .border(1.dp, if (selected) Color(preset.primaryHex) else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { onThemeChange(preset) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(preset.primaryHex))
                        )
                        Text(preset.title, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Card Opacity: ${(state.glassOpacity * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = state.glassOpacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.65f..1.0f,
                    modifier = Modifier.weight(1f).height(24.dp)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(elevatedColor)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("RAM Allocation", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("${state.config.ramAllocationMb} MB", color = primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = state.config.ramAllocationMb.toFloat(),
                    onValueChange = { onRamChange((it.toInt() / 256) * 256) },
                    valueRange = 1024f..8192f,
                    modifier = Modifier.height(24.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(elevatedColor)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Resolution Scale", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("${(state.config.resolutionScale * 100).toInt()}%", color = primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = state.config.resolutionScale,
                    onValueChange = onScaleChange,
                    valueRange = 0.5f..1.0f,
                    modifier = Modifier.height(24.dp)
                )
            }
        }

        // Virtual Mouse, Touch Gestures & Custom Controls Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            var newBtnLabel by remember { mutableStateOf("") }
            var newBtnKey by remember { mutableStateOf("KEY_F") }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Text("Virtual Mouse, Touch Gestures & Controls (WASD / A-Z / 1-9 / Symbols)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = onResetControls, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(24.dp)) {
                    Text("Reset Layout", fontSize = 9.sp, color = TextPrimary)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.25f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Virtual Mouse", color = TextPrimary, fontSize = 10.sp)
                    Switch(
                        checked = state.controls.virtualMouseEnabled,
                        onCheckedChange = { onUpdateControls(state.controls.copy(virtualMouseEnabled = it)) },
                        modifier = Modifier.height(22.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.25f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Virtual Buttons", color = TextPrimary, fontSize = 10.sp)
                    Switch(
                        checked = state.controls.virtualControlsEnabled,
                        onCheckedChange = { onUpdateControls(state.controls.copy(virtualControlsEnabled = it)) },
                        modifier = Modifier.height(22.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.25f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Touch Gestures", color = TextPrimary, fontSize = 10.sp)
                    Switch(
                        checked = state.controls.touchGesturesEnabled,
                        onCheckedChange = { onUpdateControls(state.controls.copy(touchGesturesEnabled = it)) },
                        modifier = Modifier.height(22.dp)
                    )
                }
            }

            // Mouse Cursor Style Selector
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cursor Style:", color = TextSecondary, fontSize = 10.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    MouseCursorStyle.entries.forEach { style ->
                        val selected = state.controls.mouseCursorStyle == style
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) primary.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.25f))
                                .border(1.dp, if (selected) primary else Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { onUpdateControls(state.controls.copy(mouseCursorStyle = style)) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(style.label, color = if (selected) primary else TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Sensitivity, Button Opacity & Scale Sliders
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mouse Sens: ${String.format("%.1fx", state.controls.mouseSensitivity)}", color = TextSecondary, fontSize = 9.sp)
                    Slider(
                        value = state.controls.mouseSensitivity,
                        onValueChange = { onUpdateControls(state.controls.copy(mouseSensitivity = it)) },
                        valueRange = 0.3f..3.0f,
                        modifier = Modifier.height(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Btn Opacity: ${(state.controls.buttonOpacity * 100).toInt()}%", color = TextSecondary, fontSize = 9.sp)
                    Slider(
                        value = state.controls.buttonOpacity,
                        onValueChange = { onUpdateControls(state.controls.copy(buttonOpacity = it)) },
                        valueRange = 0.2f..1.0f,
                        modifier = Modifier.height(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Btn Scale: ${(state.controls.buttonScale * 100).toInt()}%", color = TextSecondary, fontSize = 9.sp)
                    Slider(
                        value = state.controls.buttonScale,
                        onValueChange = { onUpdateControls(state.controls.copy(buttonScale = it)) },
                        valueRange = 0.6f..1.5f,
                        modifier = Modifier.height(22.dp)
                    )
                }
            }

            // Add Custom Key Button (A-Z, 0-9, Symbols)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newBtnLabel,
                    onValueChange = { newBtnLabel = it },
                    label = { Text("Label (e.g. F, /, @)", fontSize = 9.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 10.sp),
                    modifier = Modifier.width(120.dp)
                )
                OutlinedTextField(
                    value = newBtnKey,
                    onValueChange = { newBtnKey = it },
                    label = { Text("KeyCode (e.g. KEY_F, KEY_SLASH)", fontSize = 9.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 10.sp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onAddCustomButton(newBtnLabel, newBtnKey)
                        newBtnLabel = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = secondary, contentColor = Color.Black),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("+ Add Key", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Active Mapped Buttons Chips (tap X to remove)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.controls.buttons.forEach { b ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${b.label}(${b.keyCode.removePrefix("KEY_")})", color = TextPrimary, fontSize = 9.sp)
                        Text(
                            "×",
                            color = Color(0xFFF87171),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onRemoveButton(b.id) }
                        )
                    }
                }
            }
        }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(elevatedColor)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = state.config.jvmArgs,
                        onValueChange = onJvmArgsChange,
                        label = { Text("JVM Arguments", fontSize = 10.sp) },
                        textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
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
private fun SmallActionChip(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color.Black.copy(alpha = 0.3f))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(13.dp))
        Text(text, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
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
