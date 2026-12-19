package com.aether.launcher.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.model.*
import com.aether.launcher.viewmodel.LauncherUiState

private val SettingsAmber = Color(0xFFF59E0B)

private class SettingsSection(val title: String, val icon: ImageVector)

@Composable
internal fun SettingsTab(
    state: LauncherUiState,
    onThemeChange: (LauncherThemePreset) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onRamChange: (Int) -> Unit,
    onRendererChange: (RendererBackend) -> Unit,
    onAutoJavaChange: (Boolean) -> Unit,
    onRuntimeChange: (JavaRuntimeOption) -> Unit,
    onDownloadRuntime: (JavaRuntimeOption) -> Unit,
    onImportRuntime: (Uri, JavaRuntimeOption) -> Unit,
    onJre25UrlChange: (String) -> Unit,
    onImportNativeSo: (Uri) -> Unit,
    onScaleChange: (Float) -> Unit,
    onJvmArgsChange: (String) -> Unit,
    onUpdateControls: (ControlsSettings) -> Unit,
    onAddCustomButton: (String, String) -> Unit,
    onRemoveButton: (String) -> Unit,
    onResetControls: () -> Unit,
    accountActions: AccountActions,
    layoutActions: LayoutActions,
    elevatedColor: Color,
    onConsumeSectionRequest: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenAnnouncement: () -> Unit,
    onShowCrashReport: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val sections = remember {
        listOf(
            SettingsSection("Appearance", Icons.Rounded.Palette),
            SettingsSection("Accounts", Icons.Rounded.Person),
            SettingsSection("Java & Memory", Icons.Rounded.Terminal),
            SettingsSection("Graphics", Icons.Rounded.Memory),
            SettingsSection("Controls", Icons.Rounded.SportsEsports),
            SettingsSection("About", Icons.Rounded.Info)
        )
    }
    var section by rememberSaveable { mutableIntStateOf(0) }
    val scroll = remember(section) { ScrollState(0) }

    LaunchedEffect(state.settingsSectionRequest) {
        if (state.settingsSectionRequest in sections.indices) {
            section = state.settingsSectionRequest
            onConsumeSectionRequest()
        }
    }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            modifier = Modifier
                .width(138.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                "Settings",
                color = scheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )
            sections.forEachIndexed { index, item ->
                val selected = index == section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { section = index }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Icon(
                        item.icon,
                        contentDescription = null,
                        tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        item.title,
                        color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(scroll)
        ) {
            when (section) {
                0 -> AppearanceSection(state, onThemeChange, onOpacityChange)
                1 -> AccountsSection(state, accountActions, elevatedColor)
                2 -> JavaSection(
                    state, onAutoJavaChange, onRuntimeChange, onDownloadRuntime, onImportRuntime,
                    onJre25UrlChange, onRamChange, onJvmArgsChange
                )
                3 -> GraphicsSection(state, onRendererChange, onScaleChange, onImportNativeSo)
                4 -> ControlsSection(
                    state, layoutActions, onUpdateControls, onAddCustomButton, onRemoveButton, onResetControls
                )
                else -> AboutSection(state, onCheckUpdate, onOpenAnnouncement, onShowCrashReport)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    description: String?,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    SettingRow(title, description) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                valueText,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                modifier = Modifier.width(190.dp)
            )
        }
    }
}

// ------------------------------------------------------------------ Appearance

@Composable
private fun AppearanceSection(
    state: LauncherUiState,
    onThemeChange: (LauncherThemePreset) -> Unit,
    onOpacityChange: (Float) -> Unit
) {
    GroupTitle("Appearance")
    SettingBlock("Theme", "Warna dan mode launcher. Tersimpan otomatis.") {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LauncherThemePreset.entries.forEach { preset ->
                SelectChip(
                    text = preset.title,
                    selected = state.themePreset == preset,
                    onClick = { onThemeChange(preset) },
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(preset.primaryHex))
                        )
                    }
                )
            }
        }
    }
    SettingDivider()
    SliderRow(
        title = "Panel opacity",
        description = "Transparansi panel konten.",
        valueText = "${(state.glassOpacity * 100).toInt()}%",
        value = state.glassOpacity,
        range = 0.88f..1.0f,
        onChange = onOpacityChange
    )
}

// ------------------------------------------------------------------ Java & Memory

@Composable
private fun JavaSection(
    state: LauncherUiState,
    onAutoJavaChange: (Boolean) -> Unit,
    onRuntimeChange: (JavaRuntimeOption) -> Unit,
    onDownloadRuntime: (JavaRuntimeOption) -> Unit,
    onImportRuntime: (Uri, JavaRuntimeOption) -> Unit,
    onJre25UrlChange: (String) -> Unit,
    onRamChange: (Int) -> Unit,
    onJvmArgsChange: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var pendingImport by remember { mutableStateOf(JavaRuntimeOption.JRE_21) }
    var jre25Url by remember(state.jre25Url) { mutableStateOf(state.jre25Url) }
    val runtimePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportRuntime(uri, pendingImport)
    }

    GroupTitle("Java & Memory")
    SettingBlock(
        "Java runtime",
        "Auto memilih JRE dari versi Minecraft. Minecraft 26.x ke atas selalu memakai JRE 25, apa pun pilihannya."
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onAutoJavaChange(true) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadioButton(selected = state.config.autoJava, onClick = { onAutoJavaChange(true) })
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto", color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    state.effectiveRuntimeNote.ifBlank { "Dipilih saat Play." },
                    color = scheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
            Text(state.effectiveRuntime.label, color = scheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        JavaRuntimeOption.entries.forEach { rt ->
            SettingDivider()
            val selected = !state.config.autoJava && state.config.javaRuntime == rt
            val installed = state.installedRuntimes.contains(rt)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadioButton(selected = selected, onClick = { onRuntimeChange(rt) })
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onRuntimeChange(rt) }
                ) {
                    Text(rt.label, color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(rt.description, color = scheme.onSurfaceVariant, fontSize = 10.sp)
                }
                Text(
                    if (installed) "Installed" else "Not installed",
                    color = if (installed) scheme.primary else SettingsAmber,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                AppButton(
                    text = if (installed) "Reinstall" else "Download",
                    onClick = { onDownloadRuntime(rt) },
                    enabled = !state.isBusy,
                    primary = !installed
                )
                AppButton(
                    text = "Import",
                    onClick = {
                        pendingImport = rt
                        runtimePicker.launch(arrayOf("*/*"))
                    },
                    enabled = !state.isBusy,
                    primary = false
                )
            }
        }
    }
    SettingDivider()
    SettingBlock(
        "URL download JRE 25 (opsional)",
        "Dipakai kalau JRE 25 Android tidak ditemukan otomatis. Isi dengan link langsung ke arsip .tar.xz / .tar.gz / .zip build Android ARM64."
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = jre25Url,
                onValueChange = { jre25Url = it },
                placeholder = { Text("https://.../jre25-arm64.tar.xz", fontSize = 11.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                modifier = Modifier.weight(1f)
            )
            AppButton(text = "Simpan", onClick = { onJre25UrlChange(jre25Url) }, primary = false, height = 38.dp)
        }
    }
    SettingDivider()
    SliderRow(
        title = "Memory allocation",
        description = "Jangan melebihi setengah RAM perangkat.",
        valueText = "${state.config.ramAllocationMb} MB",
        value = state.config.ramAllocationMb.toFloat(),
        range = 1024f..8192f,
        onChange = { onRamChange((it.toInt() / 256) * 256) }
    )
    SettingDivider()
    SettingBlock("JVM arguments", "Argumen tambahan untuk Java saat game dijalankan.") {
        OutlinedTextField(
            value = state.config.jvmArgs,
            onValueChange = onJvmArgsChange,
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ------------------------------------------------------------------ Graphics

@Composable
private fun GraphicsSection(
    state: LauncherUiState,
    onRendererChange: (RendererBackend) -> Unit,
    onScaleChange: (Float) -> Unit,
    onImportNativeSo: (Uri) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val nativePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportNativeSo(uri)
    }

    GroupTitle("Graphics")
    SettingBlock("Renderer", "Backend grafis yang dipakai saat game berjalan.") {
        RendererBackend.entries.forEachIndexed { index, backend ->
            if (index > 0) SettingDivider()
            val selected = state.config.renderer == backend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onRendererChange(backend) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadioButton(selected = selected, onClick = { onRendererChange(backend) })
                Column(modifier = Modifier.weight(1f)) {
                    Text(backend.fullName, color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        backend.soName,
                        color = scheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    backend.badge,
                    color = scheme.primary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
    SettingDivider()
    SliderRow(
        title = "Resolution scale",
        description = "Turunkan untuk FPS yang lebih tinggi.",
        valueText = "${(state.config.resolutionScale * 100).toInt()}%",
        value = state.config.resolutionScale,
        range = 0.5f..1.0f,
        onChange = onScaleChange
    )
    SettingDivider()
    SettingRow(
        title = "Native libraries",
        description = if (state.installedNativeSoFiles.isNotEmpty()) {
            "${state.installedNativeSoFiles.size} library siap dipakai."
        } else {
            "Belum ada. Diekstrak otomatis saat Play, atau import manual (.so / .apk / .zip)."
        }
    ) {
        AppButton(
            text = "Import",
            onClick = { nativePicker.launch(arrayOf("*/*")) },
            enabled = !state.isBusy,
            primary = false
        )
    }
}

// ------------------------------------------------------------------ Controls

@Composable
private fun ControlsSection(
    state: LauncherUiState,
    layoutActions: LayoutActions,
    onUpdateControls: (ControlsSettings) -> Unit,
    onAddCustomButton: (String, String) -> Unit,
    onRemoveButton: (String) -> Unit,
    onResetControls: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val controls = state.controls
    var newLabel by remember { mutableStateOf("") }
    var newKey by remember { mutableStateOf("KEY_F") }

    GroupTitle("Controls")
    SettingRow("Virtual mouse", "Pointer virtual untuk mengontrol menu game.") {
        Switch(
            checked = controls.virtualMouseEnabled,
            onCheckedChange = { onUpdateControls(controls.copy(virtualMouseEnabled = it)) }
        )
    }
    SettingDivider()
    SettingRow("On-screen buttons", "Tampilkan tombol kontrol di layar game.") {
        Switch(
            checked = controls.virtualControlsEnabled,
            onCheckedChange = { onUpdateControls(controls.copy(virtualControlsEnabled = it)) }
        )
    }
    SettingDivider()
    SettingRow("Touch gestures", "Aktifkan gestur sentuh pada layar game.") {
        Switch(
            checked = controls.touchGesturesEnabled,
            onCheckedChange = { onUpdateControls(controls.copy(touchGesturesEnabled = it)) }
        )
    }
    SettingDivider()
    SettingBlock("Cursor style") {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MouseCursorStyle.entries.forEach { style ->
                SelectChip(
                    text = style.label,
                    selected = controls.mouseCursorStyle == style,
                    onClick = { onUpdateControls(controls.copy(mouseCursorStyle = style)) }
                )
            }
        }
    }
    SettingDivider()
    SettingRow(
        "Dynamic cursor",
        "Cursor berubah mengikuti Minecraft: panah, tangan di atas tombol, I-beam di kolom teks (Minecraft 1.21.9+)."
    ) {
        Switch(
            checked = controls.dynamicCursor,
            onCheckedChange = { onUpdateControls(controls.copy(dynamicCursor = it)) }
        )
    }
    SettingDivider()
    SliderRow(
        title = "Mouse sensitivity",
        description = null,
        valueText = String.format("%.1fx", controls.mouseSensitivity),
        value = controls.mouseSensitivity,
        range = 0.3f..3.0f,
        onChange = { onUpdateControls(controls.copy(mouseSensitivity = it)) }
    )
    SettingDivider()
    SliderRow(
        title = "Button opacity",
        description = null,
        valueText = "${(controls.buttonOpacity * 100).toInt()}%",
        value = controls.buttonOpacity,
        range = 0.2f..1.0f,
        onChange = { onUpdateControls(controls.copy(buttonOpacity = it)) }
    )
    SettingDivider()
    SliderRow(
        title = "Button size",
        description = null,
        valueText = "${(controls.buttonScale * 100).toInt()}%",
        value = controls.buttonScale,
        range = 0.6f..1.5f,
        onChange = { onUpdateControls(controls.copy(buttonScale = it)) }
    )
    SettingDivider()
    LayoutManager(state, layoutActions)
    SettingDivider()
    SettingBlock("Custom buttons", "Tombol tambahan untuk layout global. Ketuk × pada chip untuk menghapus.") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newLabel,
                onValueChange = { newLabel = it },
                label = { Text("Label", fontSize = 10.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                modifier = Modifier.width(110.dp)
            )
            OutlinedTextField(
                value = newKey,
                onValueChange = { newKey = it },
                label = { Text("Key code (KEY_F, KEY_SLASH)", fontSize = 10.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                modifier = Modifier.weight(1f)
            )
            AppButton(
                text = "Add",
                onClick = {
                    onAddCustomButton(newLabel, newKey)
                    newLabel = ""
                },
                enabled = newLabel.isNotBlank() && newKey.isNotBlank(),
                height = 38.dp
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            controls.buttons.forEach { b ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(scheme.onSurface.copy(alpha = 0.07f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "${b.label} (${b.keyCode.removePrefix("KEY_")})",
                        color = scheme.onSurface,
                        fontSize = 10.sp
                    )
                    Text(
                        "×",
                        color = Color(0xFFF87171),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onRemoveButton(b.id) }
                    )
                }
            }
        }
        AppButton(text = "Reset layout", onClick = onResetControls, primary = false)
    }
}

// ------------------------------------------------------------------ About

@Composable
private fun AboutSection(
    state: LauncherUiState,
    onCheckUpdate: () -> Unit,
    onOpenAnnouncement: () -> Unit,
    onShowCrashReport: () -> Unit
) {
    GroupTitle("About")
    SettingRow("Aether Launcher", "Versi ${state.announcement.versionName}") {
        AppButton(text = "What's new", onClick = onOpenAnnouncement, primary = false)
    }
    SettingDivider()
    SettingRow("Laporan crash", "Penyebab game berhenti tiba-tiba, terisi otomatis dari Android dan log JVM.") {
        AppButton(text = "Lihat terakhir", onClick = onShowCrashReport, primary = false)
    }
    SettingDivider()
    SettingRow(
        title = "Updates",
        description = state.apkUpdateStatus.ifBlank { "Cek rilis terbaru di GitHub." }
    ) {
        AppButton(
            text = if (state.isCheckingUpdate) "Checking..." else "Check for updates",
            onClick = onCheckUpdate,
            enabled = !state.isCheckingUpdate
        )
    }
}
