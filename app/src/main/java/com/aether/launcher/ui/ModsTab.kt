package com.aether.launcher.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.model.ModItem
import com.aether.launcher.model.ModrinthProject
import com.aether.launcher.viewmodel.LauncherUiState

private val AmberColor = Color(0xFFF59E0B)

private fun formatCount(n: Long): String = when {
    n >= 1_000_000L -> String.format("%.1fM", n / 1_000_000f)
    n >= 1_000L -> String.format("%.1fk", n / 1_000f)
    else -> n.toString()
}

@Composable
internal fun ModsTab(
    state: LauncherUiState,
    elevatedColor: Color,
    onQueryChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onInstall: (ModrinthProject) -> Unit,
    onDismissMessage: () -> Unit,
    onImportMod: (Uri) -> Unit,
    onToggleMod: (ModItem) -> Unit,
    onDeleteMod: (ModItem) -> Unit,
    onRefreshMods: () -> Unit,
    onOpenInstances: () -> Unit,
    modpackActions: ModpackActions
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val scheme = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Mods", color = scheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            SegmentedControl(
                options = listOf("Browse", "Installed (${state.installedMods.size})", "Modpack"),
                selectedIndex = page,
                onSelect = { page = it }
            )
            Spacer(Modifier.weight(1f))
            val label = if (state.modrinthTargetIsFabric) "Fabric  •  ${state.modrinthTargetMc}"
            else "Vanilla  •  ${state.modrinthTargetMc.ifBlank { state.config.selectedVersion }}"
            val color = if (state.modrinthTargetIsFabric) scheme.primary else AmberColor
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(color.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (!state.modrinthTargetIsFabric) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmberColor.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Instance yang dipilih belum pakai Fabric, jadi mod belum bisa diinstall. Pilih versi di Instances lalu install Fabric.",
                    color = scheme.onSurface,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                AppButton(text = "Open Instances", onClick = onOpenInstances, primary = false)
            }
        }

        if (state.modrinthMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.primary.copy(alpha = 0.12f))
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    state.modrinthMessage,
                    color = scheme.onSurface,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismissMessage, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
            }
        }

        if (page == 2) {
            ModpackPage(state = state, actions = modpackActions, elevatedColor = elevatedColor)
        } else if (page == 0) {
            BrowsePage(
                state = state,
                elevatedColor = elevatedColor,
                onQueryChange = onQueryChange,
                onSortChange = onSortChange,
                onLoadMore = onLoadMore,
                onInstall = onInstall
            )
        } else {
            InstalledPage(
                state = state,
                elevatedColor = elevatedColor,
                onImportMod = onImportMod,
                onToggleMod = onToggleMod,
                onDeleteMod = onDeleteMod,
                onRefreshMods = onRefreshMods
            )
        }
    }
}

@Composable
private fun BrowsePage(
    state: LauncherUiState,
    elevatedColor: Color,
    onQueryChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onInstall: (ModrinthProject) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val sortKeys = listOf("relevance", "downloads", "updated", "newest")
    val sortLabels = listOf("Relevance", "Downloads", "Updated", "Newest")
    val listState = rememberLazyListState()

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, state.modrinthResults.size) {
        if (nearEnd && state.modrinthHasMore && !state.isSearchingModrinth && state.modrinthResults.isNotEmpty()) {
            onLoadMore()
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = state.modrinthQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Search mods on Modrinth", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            )
            SegmentedControl(
                options = sortLabels,
                selectedIndex = sortKeys.indexOf(state.modrinthSort).coerceAtLeast(0),
                onSelect = { onSortChange(sortKeys[it]) }
            )
        }

        if (state.modrinthResults.isEmpty() && !state.isSearchingModrinth) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Tidak ada mod yang cocok.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items = state.modrinthResults, key = { it.projectId }) { project ->
                    ModrinthCard(
                        project = project,
                        elevatedColor = elevatedColor,
                        installed = state.modrinthInstalled.containsKey(project.projectId),
                        installing = state.installingModProjects.contains(project.projectId),
                        canInstall = state.modrinthTargetIsFabric,
                        onInstall = { onInstall(project) }
                    )
                }
                if (state.isSearchingModrinth) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = scheme.primary,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModrinthCard(
    project: ModrinthProject,
    elevatedColor: Color,
    installed: Boolean,
    installing: Boolean,
    canInstall: Boolean,
    onInstall: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(elevatedColor)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RemoteIcon(url = project.iconUrl, size = 48.dp)

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    project.title,
                    color = scheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (project.author.isNotBlank()) {
                    Text("by ${project.author}", color = scheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                }
            }
            Text(
                project.description,
                color = scheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp
            )
            Text(
                "${formatCount(project.downloads)} downloads",
                color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                fontSize = 10.sp
            )
        }

        when {
            installing -> CircularProgressIndicator(
                color = scheme.primary,
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp
            )
            installed -> Text(
                "Installed",
                color = scheme.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            else -> Button(
                onClick = onInstall,
                enabled = canInstall,
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    disabledContainerColor = scheme.onSurface.copy(alpha = 0.08f),
                    disabledContentColor = scheme.onSurface.copy(alpha = 0.35f)
                ),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Install", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun InstalledPage(
    state: LauncherUiState,
    elevatedColor: Color,
    onImportMod: (Uri) -> Unit,
    onToggleMod: (ModItem) -> Unit,
    onDeleteMod: (ModItem) -> Unit,
    onRefreshMods: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val jarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportMod(uri)
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "${state.installedMods.size} file di folder mods",
                color = scheme.onSurfaceVariant,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(scheme.onSurface.copy(alpha = 0.10f))
                    .clickable {
                        jarPicker.launch(arrayOf("application/java-archive", "application/octet-stream", "*/*"))
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(14.dp))
                Text("Import .jar", color = scheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onRefreshMods, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = scheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
            }
        }

        if (state.installedMods.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Belum ada mod. Install dari tab Browse atau import file .jar.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(items = state.installedMods, key = { it.fileName }) { mod ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(elevatedColor)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                mod.displayName,
                                color = if (mod.enabled) scheme.onSurface else scheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${mod.sizeKb} KB" + if (mod.enabled) "" else "  •  disabled",
                                color = scheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        Switch(checked = mod.enabled, onCheckedChange = { onToggleMod(mod) })
                        IconButton(onClick = { onDeleteMod(mod) }, modifier = Modifier.size(30.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
