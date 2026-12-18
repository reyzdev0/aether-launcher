package com.aether.launcher.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.core.ControlLayouts
import com.aether.launcher.viewmodel.LauncherUiState

internal class LayoutActions(
    val applyPreset: (String) -> Unit,
    val applyLibrary: (String) -> Unit,
    val resetInstance: () -> Unit,
    val saveToLibrary: (String) -> Unit,
    val deleteLibrary: (String) -> Unit,
    val importFile: (Uri) -> Unit,
    val exportFile: (Uri, String) -> Unit,
    val dismissMessage: () -> Unit
)

/** Manajer layout kontrol: preset, layout per instance, impor/ekspor .json. */
@Composable
internal fun LayoutManager(state: LauncherUiState, actions: LayoutActions) {
    val scheme = MaterialTheme.colorScheme
    var newName by remember { mutableStateOf("") }
    var exportName by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) actions.importFile(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && exportName.isNotBlank()) actions.exportFile(uri, exportName)
    }

    if (state.layoutMessage != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.primary.copy(alpha = 0.12f))
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(state.layoutMessage, color = scheme.onSurface, fontSize = 11.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = actions.dismissMessage, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            }
        }
    }

    SettingBlock(
        "Layout untuk instance ini",
        "${state.config.selectedVersion} memakai: ${state.instanceLayoutName ?: "layout global"}. " +
            "Edit posisi tombol lewat menu floating saat di dalam game, hasilnya tersimpan per instance."
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ControlLayouts.PRESET_NAMES.forEach { name ->
                SelectChip(
                    text = name,
                    selected = state.instanceLayoutName == name,
                    onClick = { actions.applyPreset(name) }
                )
            }
            state.controlLibrary.forEach { name ->
                SelectChip(
                    text = name,
                    selected = state.instanceLayoutName == name,
                    onClick = { actions.applyLibrary(name) }
                )
            }
        }
        if (state.instanceLayoutName != null) {
            AppButton(text = "Pakai layout global", onClick = actions.resetInstance, primary = false)
        }
    }
    SettingDivider()
    SettingBlock("Perpustakaan layout", "File .json. Bisa dibagikan ke pemain lain atau diimpor dari luar.") {
        state.controlLibrary.forEach { name ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                AppButton(
                    text = "Export",
                    onClick = {
                        exportName = name
                        exportLauncher.launch("$name.json")
                    },
                    primary = false
                )
                AppButton(text = "Hapus", onClick = { actions.deleteLibrary(name) }, primary = false)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it.take(30) },
                placeholder = { Text("Nama layout baru", fontSize = 11.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                modifier = Modifier.weight(1f)
            )
            AppButton(
                text = "Simpan layout aktif",
                onClick = {
                    actions.saveToLibrary(newName)
                    newName = ""
                },
                enabled = newName.isNotBlank(),
                height = 38.dp
            )
        }
        AppButton(
            text = "Import .json",
            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            primary = false
        )
    }
}
