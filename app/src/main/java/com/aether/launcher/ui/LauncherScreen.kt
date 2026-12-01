package com.aether.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.model.*
import com.aether.launcher.ui.theme.TextPrimary
import com.aether.launcher.ui.theme.TextSecondary
import com.aether.launcher.viewmodel.LauncherUiState
import com.aether.launcher.viewmodel.LauncherViewModel

@Composable
fun LauncherScreen(viewModel: LauncherViewModel) {
    val state by viewModel.uiState.collectAsState()
    var showAccountDialog by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface.copy(alpha = state.glassOpacity)
    val surfaceElevated = Color.White.copy(alpha = 0.05f)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.09f), bg),
                    radius = 1200f
                )
            )
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompactSidebar(
            activeTab = state.activeTab,
            onTabSelected = viewModel::selectTab,
            profile = state.currentProfile,
            versionName = state.announcement.versionName,
            surfaceColor = surface,
            elevatedColor = surfaceElevated,
            onProfileClick = { showAccountDialog = true },
            onAnnouncementClick = viewModel::openUpdateDialog
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(surface)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            when (state.activeTab) {
                0 -> CompactHomeTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    onPrimaryAction = viewModel::downloadOrLaunch,
                    onCancelAction = viewModel::cancelActiveTask,
                    onOpenVersions = { viewModel.selectTab(1) },
                    onOpenSettings = { viewModel.selectTab(3) },
                    onOpenAnnouncement = viewModel::openUpdateDialog
                )
                1 -> CompactVersionsTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    onToggleSnapshots = viewModel::toggleSnapshots,
                    onSelectVersion = viewModel::selectVersion,
                    onDownloadVersion = viewModel::downloadFullVersion,
                    onRefresh = {
                        viewModel.refreshInstalledVersions()
                        viewModel.loadMojangVersions()
                    }
                )
                2 -> CompactModulesTab(elevatedColor = surfaceElevated, pathsSummary = viewModel.paths.rootDir.absolutePath)
                3 -> CompactSettingsAndThemeTab(
                    state = state,
                    elevatedColor = surfaceElevated,
                    onThemeChange = viewModel::setThemePreset,
                    onOpacityChange = viewModel::setGlassOpacity,
                    onRamChange = viewModel::updateRam,
                    onRendererChange = viewModel::updateRenderer,
                    onRuntimeChange = viewModel::updateJavaRuntime,
                    onScaleChange = viewModel::updateResolutionScale,
                    onJvmArgsChange = viewModel::updateJvmArgs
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
            announcement = state.announcement,
            elevatedColor = surfaceElevated,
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
    onProfileClick: () -> Unit,
    onAnnouncementClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .width(148.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceColor)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAnnouncementClick() }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Brush.linearGradient(listOf(primary, secondary))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(7.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AETHER", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = TextPrimary, letterSpacing = 0.8.sp)
                    Text("$versionName • NEW", fontSize = 9.sp, color = primary, fontWeight = FontWeight.Bold)
                }
                Icon(Icons.Rounded.Campaign, contentDescription = "News", tint = primary, modifier = Modifier.size(14.dp))
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(vertical = 2.dp))

            CompactNavItem("Play", Icons.Rounded.PlayArrow, activeTab == 0) { onTabSelected(0) }
            CompactNavItem("Versions", Icons.Rounded.Layers, activeTab == 1) { onTabSelected(1) }
            CompactNavItem("Mods & HUD", Icons.Rounded.Extension, activeTab == 2) { onTabSelected(2) }
            CompactNavItem("Settings", Icons.Rounded.Tune, activeTab == 3) { onTabSelected(3) }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .clickable { onProfileClick() }
                .padding(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(secondary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = secondary, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.username, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(profile.accountType.label, color = TextSecondary, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun CompactNavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val bg = if (selected) primary.copy(alpha = 0.16f) else Color.Transparent
    val color = if (selected) primary else TextSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = color, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp)
    }
}

@Composable
private fun CompactHomeTab(
    state: LauncherUiState,
    elevatedColor: Color,
    onPrimaryAction: () -> Unit,
    onCancelAction: () -> Unit,
    onOpenVersions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAnnouncement: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val isInstalled = state.installedVersionIds.contains(state.config.selectedVersion)
    val isPartial = state.partialVersionIds.contains(state.config.selectedVersion)
    val logListState = rememberLazyListState()

    LaunchedEffect(state.consoleLogs.size) {
        if (state.consoleLogs.isNotEmpty()) {
            logListState.animateScrollToItem(state.consoleLogs.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Slim Update Announcement Ticker Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(primary.copy(alpha = 0.12f))
                .border(1.dp, primary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                .clickable { onOpenAnnouncement() }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                StatusPill(text = "UPDATE ${state.announcement.versionName}", color = primary)
                Text(
                    text = state.announcement.title,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("Changelog >", color = primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        // Main Version & Engine Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(primary.copy(alpha = 0.14f), secondary.copy(alpha = 0.08f))
                    )
                )
                .border(1.dp, primary.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "MINECRAFT ${state.config.selectedVersion}",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    when {
                        isInstalled -> StatusPill("FULL VERIFIED", secondary)
                        isPartial -> StatusPill("PARTIAL / VERIFY", Color(0xFF38BDF8))
                        else -> StatusPill("NOT INSTALLED", Color(0xFFF59E0B))
                    }
                }
                Text(
                    "${state.config.renderer.shortName} • ${state.config.javaRuntime.label} • ${state.config.ramAllocationMb}MB RAM",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallActionChip(text = "Version", icon = Icons.Rounded.SwapHoriz, onClick = onOpenVersions)
                SmallActionChip(text = "Renderer", icon = Icons.Rounded.Memory, onClick = onOpenSettings)
            }
        }

        // Console Log
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("SYSTEM & DOWNLOAD CONSOLE", color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text("Auto-Save Active", color = secondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(4.dp))
            LazyColumn(state = logListState, modifier = Modifier.fillMaxSize()) {
                items(state.consoleLogs) { log ->
                    Text(
                        text = log,
                        color = when {
                            log.contains("[Error]") -> Color(0xFFF87171)
                            log.contains("[Done]") -> secondary
                            log.contains("[Stage") || log.contains("[Bridge]") -> primary
                            else -> Color(0xFFCBD5E1)
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    )
                }
            }
        }

        // Bottom Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(state.statusText, color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { if (state.isBusy) state.progress else 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = secondary,
                    trackColor = Color.White.copy(alpha = 0.08f)
                )
            }

            if (state.isBusy) {
                OutlinedButton(
                    onClick = onCancelAction,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", modifier = Modifier.size(15.dp), tint = Color(0xFFF87171))
                    Spacer(Modifier.width(4.dp))
                    Text("CANCEL", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF87171))
                }
            }

            Button(
                onClick = onPrimaryAction,
                enabled = !state.isBusy,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isInstalled) secondary else primary,
                    contentColor = Color.Black
                ),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(
                    imageVector = if (isInstalled) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = when {
                        state.isBusy -> "SYNCING..."
                        isInstalled -> "PLAY"
                        isPartial -> "VERIFY / RESUME"
                        else -> "INSTALL"
                    },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun CompactVersionsTab(
    state: LauncherUiState,
    elevatedColor: Color,
    onToggleSnapshots: (Boolean) -> Unit,
    onSelectVersion: (String) -> Unit,
    onDownloadVersion: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val filtered = remember(state.versions, state.showSnapshots) {
        if (state.showSnapshots) state.versions else state.versions.filter { it.type == "release" }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Version Manager (Full Client + Libs + Assets)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Snapshots", color = TextSecondary, fontSize = 11.sp)
                Switch(
                    checked = state.showSnapshots,
                    onCheckedChange = onToggleSnapshots,
                    modifier = Modifier.height(24.dp)
                )
                IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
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
                items(filtered) { version ->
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(version.id, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            StatusPill(
                                text = version.type.uppercase(),
                                color = if (version.type == "release") secondary else primary
                            )
                            if (isComplete) {
                                StatusPill(text = "VERIFIED", color = secondary)
                            } else if (isPartial) {
                                StatusPill(text = "PARTIAL", color = Color(0xFF38BDF8))
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(version.releaseTime, color = TextSecondary, fontSize = 10.sp)
                            if (!isComplete) {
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
private fun CompactModulesTab(elevatedColor: Color, pathsSummary: String) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Foundation Modules & External Storage", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModuleMiniCard(
                title = "Full Mojang Sync",
                desc = "Parallel multi-threaded downloader + SHA-1 verifier untuk file hasil copy launcher lain.",
                badge = "ACTIVE",
                badgeColor = secondary,
                elevatedColor = elevatedColor,
                modifier = Modifier.weight(1f)
            )
            ModuleMiniCard(
                title = "Virtual Touch HUD",
                desc = "Layer overlay kontrol sentuh (WASD, Mouse, Hotbar) di atas LWJGL SurfaceView.",
                badge = "NEXT STEP",
                badgeColor = primary,
                elevatedColor = elevatedColor,
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("EXTERNAL STORAGE PATH (COPY VIA ZARCHIVER)", color = primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(pathsSummary, color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text("• /minecraft/versions    -> Paste folder versi (misal 1.20.4) ke sini", color = TextSecondary, fontSize = 10.sp)
            Text("• /minecraft/libraries   -> Paste folder libraries dari launcher lain", color = TextSecondary, fontSize = 10.sp)
            Text("• /minecraft/assets      -> Paste folder assets (indexes & objects)", color = TextSecondary, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ModuleMiniCard(
    title: String,
    desc: String,
    badge: String,
    badgeColor: Color,
    elevatedColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(elevatedColor)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StatusPill(text = badge, color = badgeColor)
        Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(desc, color = TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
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
    onScaleChange: (Float) -> Unit,
    onJvmArgsChange: (String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Renderer, Engine & Launcher Theme", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            StatusPill(text = "AUTO-SAVED", color = MaterialTheme.colorScheme.secondary)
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(elevatedColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Java Runtime:", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                JavaRuntimeOption.entries.forEach { rt ->
                    val selected = state.config.javaRuntime == rt
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) primary.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.25f))
                            .border(1.dp, if (selected) primary else Color.Transparent, RoundedCornerShape(6.dp))
                            .clickable { onRuntimeChange(rt) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(rt.label, color = if (selected) primary else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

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
    announcement: UpdateAnnouncement,
    elevatedColor: Color,
    onDismiss: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Column {
                    Text("What's New in ${announcement.versionName}", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("${announcement.title} • ${announcement.date}", color = primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                announcement.highlights.forEach { item ->
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("•", color = secondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(item, color = TextPrimary, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color.Black),
                modifier = Modifier.height(32.dp)
            ) {
                Text("Got It", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    )
}
