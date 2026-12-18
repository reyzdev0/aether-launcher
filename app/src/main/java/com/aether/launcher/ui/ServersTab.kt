package com.aether.launcher.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.model.ServerEntry
import com.aether.launcher.model.ServerStatus
import com.aether.launcher.viewmodel.LauncherUiState

private val Good = Color(0xFF34D399)
private val Mid = Color(0xFFF59E0B)
private val Bad = Color(0xFFF87171)

@Composable
internal fun ServersTab(
    state: LauncherUiState,
    elevatedColor: Color,
    onAdd: (String, String) -> Unit,
    onRemove: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var showAdd by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Servers", color = scheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Status dicek langsung lewat Server List Ping, tanpa masuk game.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            AppButton(text = "Add server", onClick = { showAdd = true })
        }

        if (state.servers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                    Text("Belum ada server. Tambah IP server untuk melihat statusnya.", color = scheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(items = state.servers, key = { it.id }) { server ->
                    ServerCard(
                        server = server,
                        status = state.serverStatus[server.id],
                        pinging = state.pingingServers.contains(server.id),
                        elevatedColor = elevatedColor,
                        onRemove = { onRemove(server.id) }
                    )
                }
            }
        }
    }

    if (showAdd) {
        AddServerDialog(
            onDismiss = { showAdd = false },
            onConfirm = { name, address ->
                onAdd(name, address)
                showAdd = false
            }
        )
    }
}

@Composable
private fun ServerCard(
    server: ServerEntry,
    status: ServerStatus?,
    pinging: Boolean,
    elevatedColor: Color,
    onRemove: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val favicon: ImageBitmap? = remember(status?.faviconBase64) {
        status?.faviconBase64?.let {
            try {
                val bytes = Base64.decode(it, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(elevatedColor)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (favicon != null) {
                Image(bitmap = favicon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Dns, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    server.name,
                    color = scheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val (label, color) = when {
                    pinging && status == null -> Pair("Checking", scheme.onSurfaceVariant)
                    status == null -> Pair("Unknown", scheme.onSurfaceVariant)
                    status.online -> Pair("Online", Good)
                    else -> Pair("Offline", Bad)
                }
                Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                if (server.port == 25565) server.host else "${server.host}:${server.port}",
                color = scheme.onSurfaceVariant,
                fontSize = 10.sp
            )
            when {
                status == null -> Unit
                status.online -> {
                    if (status.motd.isNotBlank()) {
                        Text(
                            status.motd,
                            color = scheme.onSurface.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 14.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${status.playersOnline}/${status.playersMax} players", color = scheme.onSurfaceVariant, fontSize = 10.sp)
                        val pingColor = when {
                            status.pingMs < 0 -> scheme.onSurfaceVariant
                            status.pingMs < 120 -> Good
                            status.pingMs < 300 -> Mid
                            else -> Bad
                        }
                        Text("${status.pingMs} ms", color = pingColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        if (status.versionName.isNotBlank()) {
                            Text(
                                status.versionName,
                                color = scheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
                else -> Text(status.error ?: "Tidak terhubung", color = Bad.copy(alpha = 0.9f), fontSize = 10.sp)
            }
        }

        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = Bad, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AddServerDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Add server", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama (opsional)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Alamat, mis. play.contoh.net atau 1.2.3.4:25570", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AppButton(text = "Add", onClick = { onConfirm(name, address) }, enabled = address.isNotBlank())
        },
        dismissButton = {
            AppButton(text = "Cancel", onClick = onDismiss, primary = false)
        }
    )
}
