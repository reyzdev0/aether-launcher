package com.aether.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.model.AccountType
import com.aether.launcher.ui.theme.*
import com.aether.launcher.viewmodel.LauncherUiState
import com.aether.launcher.viewmodel.LauncherViewModel

@Composable
fun LauncherScreen(viewModel: LauncherViewModel) {
    val state by viewModel.uiState.collectAsState()
    var showAccountDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepObsidian)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Modern Navigation Rail
        NavigationSidebar(
            activeTab = state.activeTab,
            onTabSelected = viewModel::selectTab,
            profileName = state.currentProfile.username,
            onProfileClick = { showAccountDialog = true }
        )

        // Main Content Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(SurfaceDark)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(20.dp))
                .padding(20.dp)
        ) {
            when (state.activeTab) {
                0 -> HomeDashboardTab(state = state, onLaunch = viewModel::launchGame, onSelectVersionTab = { viewModel.selectTab(1) })
                1 -> VersionsManagerTab(
                    state = state,
                    onToggleSnapshots = viewModel::toggleSnapshots,
                    onSelectVersion = viewModel::selectVersion,
                    onRefresh = viewModel::loadMojangVersions
                )
                2 -> ModsAndControlsTab()
                3 -> SettingsTab(
                    state = state,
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
        AccountManagerDialog(
            state = state,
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
}

@Composable
private fun NavigationSidebar(
    activeTab: Int,
    onTabSelected: (Int) -> Unit,
    profileName: String,
    onProfileClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(210.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceDark)
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Brand Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(listOf(AetherCyan, AetherViolet))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = DeepObsidian)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("AETHER", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = TextPrimary, letterSpacing = 1.2.sp)
                    Text("JAVA LAUNCHER", fontSize = 10.sp, color = AetherCyan, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(8.dp))

            NavItem("Play", Icons.Rounded.PlayArrow, activeTab == 0) { onTabSelected(0) }
            NavItem("Versions", Icons.Rounded.Layers, activeTab == 1) { onTabSelected(1) }
            NavItem("Mods & HUD", Icons.Rounded.Extension, activeTab == 2) { onTabSelected(2) }
            NavItem("Settings", Icons.Rounded.Tune, activeTab == 3) { onTabSelected(3) }
        }

        // Bottom Profile Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated)
                .clickable { onProfileClick() }
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(AetherEmerald.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = AetherEmerald)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(profileName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                Text("Switch Account", color = TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) AetherCyan.copy(alpha = 0.15f) else Color.Transparent
    val contentColor = if (selected) AetherCyan else TextSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = contentColor, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp)
    }
}

@Composable
private fun HomeDashboardTab(
    state: LauncherUiState,
    onLaunch: () -> Unit,
    onSelectVersionTab: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        // Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF132A3A), Color(0xFF1E1B4B))
                    )
                )
                .border(1.dp, AetherCyan.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "MINECRAFT: JAVA EDITION",
                        color = AetherCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Ready for Adventure, ${state.currentProfile.username}",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Renderer: ${state.config.renderer}  •  RAM: ${state.config.ramAllocationMb} MB",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                OutlinedButton(
                    onClick = onSelectVersionTab,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                ) {
                    Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Version ${state.config.selectedVersion}", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Live Runtime Console Preview
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DeepObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Text("LIVE RUNTIME LOG", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.consoleLogs) { log ->
                    Text(
                        text = log,
                        color = if (log.contains("Warning")) Color(0xFFFBBF24) else Color(0xFFCBD5E1),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 1.dp)
                    )
                }
            }
        }

        // Bottom Launch Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(state.launchStatusText, color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { if (state.isLaunching) state.launchProgress else 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = AetherEmerald,
                    trackColor = SurfaceElevated
                )
            }

            Button(
                onClick = onLaunch,
                enabled = !state.isLaunching,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AetherEmerald,
                    contentColor = DeepObsidian
                ),
                modifier = Modifier
                    .height(50.dp)
                    .width(180.dp)
            ) {
                Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.isLaunching) "LAUNCHING..." else "PLAY",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun VersionsManagerTab(
    state: LauncherUiState,
    onToggleSnapshots: (Boolean) -> Unit,
    onSelectVersion: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val filteredVersions = remember(state.versions, state.showSnapshots) {
        if (state.showSnapshots) state.versions
        else state.versions.filter { it.type == "release" }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Version Manager", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Synced with Mojang Piston Meta API", fontSize = 12.sp, color = TextSecondary)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Snapshots", color = TextSecondary, fontSize = 13.sp)
                Switch(checked = state.showSnapshots, onCheckedChange = onToggleSnapshots)
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = AetherCyan)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (state.isLoadingVersions) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AetherCyan)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredVersions) { version ->
                    val isSelected = version.id == state.config.selectedVersion
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) AetherCyan.copy(alpha = 0.14f) else SurfaceElevated)
                            .border(
                                1.dp,
                                if (isSelected) AetherCyan else Color.Transparent,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectVersion(version.id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(version.id, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (version.type == "release") AetherEmerald.copy(alpha = 0.2f)
                                        else AetherViolet.copy(alpha = 0.2f)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    version.type.uppercase(),
                                    color = if (version.type == "release") AetherEmerald else AetherViolet,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(version.releaseTime, color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModsAndControlsTab() {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Modloaders & Custom Controls", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text("Configure Fabric, Quilt, Forge, and on-screen touch button layouts.", fontSize = 12.sp, color = TextSecondary)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(
                title = "Fabric / Quilt Installer",
                desc = "One-click modloader profile generator for Sodium & Iris shaders.",
                badge = "READY FOR HOOK",
                modifier = Modifier.weight(1f)
            )
            FeatureCard(
                title = "Touch HUD Editor",
                desc = "Customize virtual mouse, WASD, hotbar, and macro buttons.",
                badge = "OVERLAY MODULE",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FeatureCard(title: String, desc: String, badge: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(badge, color = AetherCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(desc, color = TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun SettingsTab(
    state: LauncherUiState,
    onRamChange: (Int) -> Unit,
    onRendererChange: (String) -> Unit,
    onRuntimeChange: (String) -> Unit,
    onScaleChange: (Float) -> Unit,
    onJvmArgsChange: (String) -> Unit
) {
    val renderers = listOf("GL4ES (OpenGL 2.1)", "Zink (Vulkan -> OpenGL 4.6)", "ANGLE (OpenGL ES)")
    val runtimes = listOf("Internal JRE 21 (ARM64)", "Internal JRE 17 (ARM64)", "Internal JRE 8 (Legacy)")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Engine & JVM Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        // RAM Allocation Slider
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated)
                .padding(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Memory Allocation (RAM)", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("${state.config.ramAllocationMb} MB", color = AetherCyan, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = state.config.ramAllocationMb.toFloat(),
                onValueChange = { onRamChange((it.toInt() / 256) * 256) },
                valueRange = 1024f..8192f,
                steps = 27
            )
        }

        // Renderer Selection
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Graphics Renderer", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                renderers.forEach { item ->
                    FilterChip(
                        selected = state.config.renderer == item,
                        onClick = { onRendererChange(item) },
                        label = { Text(item, fontSize = 12.sp) }
                    )
                }
            }
        }

        // Java Runtime Selection
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Java Runtime Environment", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                runtimes.forEach { item ->
                    FilterChip(
                        selected = state.config.javaRuntime == item,
                        onClick = { onRuntimeChange(item) },
                        label = { Text(item, fontSize = 12.sp) }
                    )
                }
            }
        }

        // Resolution Scale
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated)
                .padding(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Resolution Scale", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("${(state.config.resolutionScale * 100).toInt()}%", color = AetherEmerald, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = state.config.resolutionScale,
                onValueChange = onScaleChange,
                valueRange = 0.5f..1.0f
            )
        }

        // Custom JVM Flags
        OutlinedTextField(
            value = state.config.jvmArgs,
            onValueChange = onJvmArgsChange,
            label = { Text("Custom JVM Arguments") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
    }
}

@Composable
private fun AccountManagerDialog(
    state: LauncherUiState,
    onDismiss: () -> Unit,
    onSelectProfile: (com.aether.launcher.model.PlayerProfile) -> Unit,
    onAddOffline: (String) -> Unit
) {
    var newUsername by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Account Manager", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.profiles.forEach { profile ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceElevated)
                            .clickable { onSelectProfile(profile) }
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(profile.username, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text(profile.accountType.label, color = TextSecondary, fontSize = 11.sp)
                        }
                        if (profile == state.currentProfile) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AetherEmerald)
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                OutlinedTextField(
                    value = newUsername,
                    onValueChange = { newUsername = it },
                    label = { Text("New Offline Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onAddOffline(newUsername) }) {
                Text("Add Offline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
