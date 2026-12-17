package com.aether.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aether.launcher.model.MinecraftVersion
import com.aether.launcher.viewmodel.LauncherUiState

private val Amber = Color(0xFFF59E0B)

/**
 * Dialog saat sebuah versi Minecraft diklik di tab Instances:
 * pilih Vanilla atau Fabric, lalu install / pakai.
 */
@Composable
internal fun InstanceDialog(
    version: MinecraftVersion,
    state: LauncherUiState,
    onDismiss: () -> Unit,
    onPrepareFabric: (String) -> Unit,
    onSelectLoader: (String) -> Unit,
    onUseVersion: (String) -> Unit,
    onInstallVanilla: (String) -> Unit,
    onInstallFabric: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var choice by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(version.id) { onPrepareFabric(version.id) }

    val vanillaInstalled = state.installedVersionIds.contains(version.id)
    val loadersForThis = state.fabricTargetMcVersion == version.id
    val loadingLoaders = state.isLoadingFabric || !loadersForThis
    val hasLoaders = !loadingLoaders && state.fabricLoaders.isNotEmpty()
    val existingFabric = state.localModdedVersions.firstOrNull {
        it.loaderTag == "FABRIC" && it.releaseTime == "Base: ${version.id}"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .widthIn(max = 500.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Minecraft ${version.id}",
                        color = scheme.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (vanillaInstalled) "Vanilla terpasang" else "Belum terpasang",
                        color = if (vanillaInstalled) scheme.primary else scheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LoaderChoiceCard(
                    title = "Vanilla",
                    subtitle = "Game asli tanpa mod",
                    selected = choice == 0,
                    modifier = Modifier.weight(1f),
                    onClick = { choice = 0 }
                )
                LoaderChoiceCard(
                    title = "Fabric",
                    subtitle = when {
                        loadingLoaders -> "Mengecek loader..."
                        hasLoaders -> "Mod dari Modrinth"
                        else -> "Tidak tersedia"
                    },
                    selected = choice == 1,
                    modifier = Modifier.weight(1f),
                    onClick = { choice = 1 }
                )
            }

            if (choice == 0) {
                Text(
                    "Install Minecraft ${version.id} resmi dari Mojang. Cocok kalau cuma mau main tanpa mod.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                if (vanillaInstalled) {
                    AppButton(
                        text = "Use this version",
                        onClick = { onUseVersion(version.id) },
                        modifier = Modifier.fillMaxWidth(),
                        height = 38.dp
                    )
                } else {
                    AppButton(
                        text = "Install Vanilla",
                        onClick = { onInstallVanilla(version.id) },
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        height = 38.dp
                    )
                }
            } else {
                when {
                    loadingLoaders -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(color = scheme.primary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Mengambil daftar Fabric loader...", color = scheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    !hasLoaders -> Text(
                        "Fabric belum mendukung Minecraft ${version.id}. Coba versi rilis yang lebih umum.",
                        color = Amber,
                        fontSize = 11.sp
                    )
                    else -> {
                        Text("Loader version", color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.fabricLoaders.take(10).forEach { loader ->
                                SelectChip(
                                    text = loader.version,
                                    selected = state.selectedFabricLoader == loader.version,
                                    onClick = { onSelectLoader(loader.version) }
                                )
                            }
                        }
                        if (!vanillaInstalled) {
                            Text(
                                "Minecraft ${version.id} akan diunduh sekalian.",
                                color = scheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        AppButton(
                            text = if (existingFabric != null) "Reinstall Fabric" else "Install Fabric",
                            onClick = { onInstallFabric(version.id) },
                            enabled = !state.isBusy && state.selectedFabricLoader.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            height = 38.dp
                        )
                        if (existingFabric != null) {
                            AppButton(
                                text = "Use installed (${existingFabric.id})",
                                onClick = { onUseVersion(existingFabric.id) },
                                primary = false,
                                modifier = Modifier.fillMaxWidth(),
                                height = 34.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoaderChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) scheme.primary.copy(alpha = 0.12f) else scheme.onSurface.copy(alpha = 0.05f))
            .border(
                1.5.dp,
                if (selected) scheme.primary else Color.Transparent,
                RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            title,
            color = if (selected) scheme.primary else scheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Text(subtitle, color = scheme.onSurfaceVariant, fontSize = 10.sp)
    }
}
