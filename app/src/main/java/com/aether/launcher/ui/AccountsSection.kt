package com.aether.launcher.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.model.AccountType
import com.aether.launcher.model.PlayerProfile
import com.aether.launcher.viewmodel.LauncherUiState

internal class AccountActions(
    val addOffline: (String) -> Unit,
    val elyLogin: (String, String) -> Unit,
    val startMicrosoft: () -> Unit,
    val cancelMicrosoft: () -> Unit,
    val switchTo: (PlayerProfile) -> Unit,
    val remove: (PlayerProfile) -> Unit,
    val setClientId: (String) -> Unit,
    val dismissMessage: () -> Unit
)

@Composable
internal fun AccountsSection(state: LauncherUiState, actions: AccountActions, elevatedColor: Color) {
    val scheme = MaterialTheme.colorScheme
    var addType by rememberSaveable { mutableIntStateOf(0) }
    var toDelete by remember { mutableStateOf<PlayerProfile?>(null) }

    GroupTitle("Accounts")

    if (state.authMessage != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.primary.copy(alpha = 0.12f))
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(state.authMessage, color = scheme.onSurface, fontSize = 11.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = actions.dismissMessage, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.profiles.forEach { profile ->
            val active = profile.key == state.currentProfile.key
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) scheme.primary.copy(alpha = 0.10f) else elevatedColor)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SkinHead(profile = profile, size = 34.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(profile.username, color = scheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(profile.accountType.label, color = scheme.onSurfaceVariant, fontSize = 10.sp)
                        if (profile.capeUrl != null) Text("Cape", color = scheme.primary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (active) {
                    Text("Active", color = scheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                } else {
                    AppButton(text = "Use", onClick = { actions.switchTo(profile) }, primary = false)
                }
                IconButton(onClick = { toDelete = profile }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    SettingDivider()
    SettingBlock("Add account") {
        SegmentedControl(
            options = listOf("Offline", "Microsoft", "Ely.by"),
            selectedIndex = addType,
            onSelect = { addType = it }
        )
        when (addType) {
            0 -> OfflineForm(actions)
            1 -> MicrosoftForm(state, actions)
            else -> ElyByForm(state, actions)
        }
    }

    val target = toDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Hapus akun?", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = { Text("${target.username} (${target.accountType.label}) akan dihapus dari launcher ini.", fontSize = 12.sp) },
            confirmButton = {
                AppButton(text = "Hapus", onClick = {
                    actions.remove(target)
                    toDelete = null
                })
            },
            dismissButton = { AppButton(text = "Batal", onClick = { toDelete = null }, primary = false) }
        )
    }
}

@Composable
private fun OfflineForm(actions: AccountActions) {
    var name by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(16) },
            placeholder = { Text("Username (3-16 karakter)", fontSize = 11.sp) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
            modifier = Modifier.weight(1f)
        )
        AppButton(
            text = "Add",
            onClick = {
                actions.addOffline(name)
                name = ""
            },
            enabled = name.length >= 3,
            height = 38.dp
        )
    }
}

@Composable
private fun MicrosoftForm(state: LauncherUiState, actions: AccountActions) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var clientId by remember(state.msClientId) { mutableStateOf(state.msClientId) }
    val login = state.msLogin

    if (login != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.background)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (login.userCode.isNotBlank()) {
                Text("Buka ${login.verificationUri} lalu masukkan kode:", color = scheme.onSurfaceVariant, fontSize = 11.sp)
                Text(
                    login.userCode,
                    color = scheme.primary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(text = "Buka halaman login", onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(login.verificationUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                    AppButton(text = "Salin kode", onClick = { clipboard.setText(AnnotatedString(login.userCode)) }, primary = false)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(color = scheme.primary, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(login.status, color = scheme.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.weight(1f))
                AppButton(text = "Batal", onClick = actions.cancelMicrosoft, primary = false)
            }
        }
        return
    }

    Text(
        "Login memakai kode perangkat, tanpa memasukkan password di launcher. Butuh Azure App (Client ID) milik sendiri: " +
            "portal.azure.com > App registrations > akun pribadi Microsoft, aktifkan \"Allow public client flows\". " +
            "Client ID juga harus sudah disetujui Mojang untuk Minecraft API, kalau belum login akan ditolak (HTTP 403).",
        color = scheme.onSurfaceVariant,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            placeholder = { Text("Azure Application (client) ID", fontSize = 11.sp) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier.weight(1f)
        )
        AppButton(text = "Simpan", onClick = { actions.setClientId(clientId) }, primary = false, height = 38.dp)
    }
    AppButton(
        text = "Login dengan Microsoft",
        onClick = {
            if (clientId.trim() != state.msClientId) actions.setClientId(clientId)
            actions.startMicrosoft()
        },
        enabled = clientId.isNotBlank() && !state.authBusy,
        height = 38.dp
    )
}

@Composable
private fun ElyByForm(state: LauncherUiState, actions: AccountActions) {
    val scheme = MaterialTheme.colorScheme
    var user by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    Text(
        "Login lewat authserver.ely.by. Skin dan cape diambil dari skinsystem.ely.by. " +
            "Kalau akun memakai 2FA, tulis password sebagai password:kode.",
        color = scheme.onSurfaceVariant,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
    OutlinedTextField(
        value = user,
        onValueChange = { user = it },
        placeholder = { Text("Username atau email", fontSize = 11.sp) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = pass,
        onValueChange = { pass = it },
        placeholder = { Text("Password", fontSize = 11.sp) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(10.dp),
        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
        modifier = Modifier.fillMaxWidth()
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AppButton(
            text = "Login Ely.by",
            onClick = {
                actions.elyLogin(user, pass)
                pass = ""
            },
            enabled = user.isNotBlank() && pass.isNotBlank() && !state.authBusy,
            height = 38.dp
        )
        if (state.authBusy) {
            CircularProgressIndicator(color = scheme.primary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        }
    }
}
