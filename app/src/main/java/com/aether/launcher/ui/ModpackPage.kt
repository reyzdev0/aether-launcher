package com.aether.launcher.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.viewmodel.LauncherUiState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Color

internal class ModpackActions(
    val exportFile: (Uri, String) -> Unit,
    val createCode: (String) -> Unit,
    val importFile: (Uri) -> Unit,
    val importCode: (String) -> Unit,
    val confirmImport: (Boolean) -> Unit,
    val cancelImport: () -> Unit,
    val setShareUrl: (String) -> Unit,
    val dismissMessage: () -> Unit
)

@Composable
internal fun ModpackPage(state: LauncherUiState, actions: ModpackActions, elevatedColor: Color) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var packName by rememberSaveable { mutableStateOf("") }
    var codeInput by rememberSaveable { mutableStateOf("") }
    var replaceMods by rememberSaveable { mutableStateOf(false) }
    var shareUrl by remember(state.shareUrl) { mutableStateOf(state.shareUrl) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) actions.exportFile(uri, packName.ifBlank { state.config.selectedVersion })
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) actions.importFile(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.modpackMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.primary.copy(alpha = 0.12f))
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(state.modpackMessage, color = scheme.onSurface, fontSize = 11.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = actions.dismissMessage, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
            }
        }

        if (state.modpackBusy) {
            LinearProgressIndicator(
                progress = { state.modpackProgress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = scheme.primary
            )
        }

        val pending = state.pendingPack
        if (pending != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(elevatedColor)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Import \"${pending.name}\"?", color = scheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Minecraft ${pending.minecraft} • ${pending.loader.replaceFirstChar { it.uppercase() }}" +
                        (if (pending.loaderVersion.isNotBlank()) " ${pending.loaderVersion}" else "") +
                        " • ${pending.mods.size} mod",
                    color = scheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(checked = replaceMods, onCheckedChange = { replaceMods = it })
                    Text(
                        "Ganti semua mod yang sudah ada (folder mods dikosongkan dulu)",
                        color = scheme.onSurface,
                        fontSize = 11.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(text = "Import", onClick = { actions.confirmImport(replaceMods) }, enabled = !state.modpackBusy)
                    AppButton(text = "Batal", onClick = actions.cancelImport, primary = false)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            // ---- Export
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(elevatedColor)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Export", color = scheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Mod, config, versi Minecraft, dan loader dari instance ${state.config.selectedVersion}.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
                OutlinedTextField(
                    value = packName,
                    onValueChange = { packName = it },
                    placeholder = { Text("Nama pack", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                    modifier = Modifier.fillMaxWidth()
                )
                AppButton(
                    text = "Simpan .aetherpack",
                    onClick = {
                        val base = packName.ifBlank { state.config.selectedVersion }
                        exportLauncher.launch("${base.replace(Regex("[^A-Za-z0-9._-]"), "_")}.aetherpack")
                    },
                    enabled = !state.modpackBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                AppButton(
                    text = "Buat kode share",
                    onClick = { actions.createCode(packName.ifBlank { state.config.selectedVersion }) },
                    enabled = !state.modpackBusy,
                    primary = false,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.lastShareCode != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.background)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            state.lastShareCode,
                            color = scheme.primary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                        AppButton(
                            text = "Salin",
                            onClick = { clipboard.setText(AnnotatedString(state.lastShareCode)) },
                            primary = false
                        )
                    }
                }
            }

            // ---- Import
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(elevatedColor)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Import", color = scheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Dari file .aetherpack atau kode 6 digit dari temanmu.", color = scheme.onSurfaceVariant, fontSize = 10.sp)
                AppButton(
                    text = "Buka file .aetherpack",
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.modpackBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { v -> codeInput = v.filter { it.isDigit() }.take(6) },
                        placeholder = { Text("000000", fontSize = 12.sp, fontFamily = FontFamily.Monospace) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                        modifier = Modifier.weight(1f)
                    )
                    AppButton(
                        text = "Import kode",
                        onClick = { actions.importCode(codeInput) },
                        enabled = codeInput.length == 6 && !state.modpackBusy,
                        height = 38.dp
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(elevatedColor)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Server share", color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(
                "Kode 6 digit butuh server kecil milik sendiri (gratis di Cloudflare Workers). Skrip dan petunjuknya ada di tools/share-backend/ pada repo.",
                color = scheme.onSurfaceVariant,
                fontSize = 10.sp,
                lineHeight = 14.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = shareUrl,
                    onValueChange = { shareUrl = it },
                    placeholder = { Text("https://aether-share.namamu.workers.dev", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f)
                )
                AppButton(text = "Simpan", onClick = { actions.setShareUrl(shareUrl) }, primary = false, height = 38.dp)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
