package com.aether.launcher.game

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.launcher.core.ControlLayouts
import com.aether.launcher.ui.AppButton
import com.aether.launcher.ui.SelectChip
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

/** Data & aksi yang dibutuhkan floating menu. */
internal class FloatingMenuState(
    val screenSize: IntSize,
    val initialX: Float,
    val initialY: Float,
    val surfaceScale: Float,
    val layoutName: String?,
    val libraryNames: List<String>,
    val editLayoutMode: Boolean,
    val xmxMb: Int,
    val onPositionSaved: (Float, Float) -> Unit,
    val onSurfaceScale: (Float) -> Unit,
    val onPreset: (String) -> Unit,
    val onLibrary: (String) -> Unit,
    val onToggleEdit: () -> Unit,
    val onExit: () -> Unit
)

private fun readRssMb(): Long {
    return try {
        File("/proc/self/status").readLines()
            .firstOrNull { it.startsWith("VmRSS:") }
            ?.filter { it.isDigit() }
            ?.toLongOrNull()
            ?.div(1024L) ?: 0L
    } catch (_: Exception) {
        0L
    }
}

/**
 * Tombol melayang yang bisa di-drag. Posisinya disimpan (fraksi layar) saat jari dilepas.
 * Ketuk tombol untuk membuka menu: Atur Resolusi, Custom Kontrol, RAM Usage, Keluar Game.
 */
@Composable
internal fun FloatingGameMenu(state: FloatingMenuState) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    var fx by remember { mutableStateOf(state.initialX.coerceIn(0f, 0.95f)) }
    var fy by remember { mutableStateOf(state.initialY.coerceIn(0f, 0.9f)) }
    val screenW = state.screenSize.width.coerceAtLeast(1)
    val screenH = state.screenSize.height.coerceAtLeast(1)

    // Tombol melayang
    Box(
        modifier = Modifier
            .offset { IntOffset((fx * screenW).roundToInt(), (fy * screenH).roundToInt()) }
            .size(44.dp)
            .clip(CircleShape)
            .background(scheme.primary.copy(alpha = 0.88f))
            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { open = true })
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { state.onPositionSaved(fx, fy) }
                ) { change, dragAmount ->
                    change.consume()
                    fx = (fx + dragAmount.x / screenW).coerceIn(0f, 0.95f)
                    fy = (fy + dragAmount.y / screenH).coerceIn(0f, 0.9f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Menu, contentDescription = "Menu game", tint = scheme.onPrimary, modifier = Modifier.size(22.dp))
    }

    if (open) {
        GameMenuPanel(state = state, onClose = { open = false })
    }
}

@Composable
private fun GameMenuPanel(state: FloatingMenuState, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var scale by remember { mutableStateOf(state.surfaceScale) }
    var confirmExit by remember { mutableStateOf(false) }
    var rssMb by remember { mutableStateOf(0L) }
    var availMb by remember { mutableStateOf(0L) }
    var totalMb by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        while (true) {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            availMb = info.availMem / (1024L * 1024L)
            totalMb = info.totalMem / (1024L * 1024L)
            rssMb = readRssMb()
            delay(1000L)
        }
    }

    // Latar gelap: ketuk di luar panel untuk menutup
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.62f)
                .widthIn(max = 480.dp)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { }
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Menu game", color = scheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }

            // ---- Atur Resolusi
            MenuSection("Atur resolusi", "${(scale * 100).roundToInt()}% dari resolusi layar. Turunkan untuk FPS lebih tinggi.") {
                Slider(
                    value = scale,
                    onValueChange = { scale = it },
                    onValueChangeFinished = { state.onSurfaceScale(scale) },
                    valueRange = 0.4f..1.0f
                )
            }

            // ---- Custom Kontrol
            MenuSection(
                "Custom kontrol",
                "Layout aktif: ${state.layoutName ?: "global"}. Perubahan disimpan untuk instance ini."
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ControlLayouts.PRESET_NAMES.forEach { name ->
                        SelectChip(text = name, selected = state.layoutName == name, onClick = { state.onPreset(name) })
                    }
                    state.libraryNames.forEach { name ->
                        SelectChip(text = name, selected = state.layoutName == name, onClick = { state.onLibrary(name) })
                    }
                }
                AppButton(
                    text = if (state.editLayoutMode) "Selesai edit posisi" else "Edit posisi tombol",
                    onClick = {
                        state.onToggleEdit()
                        onClose()
                    },
                    primary = !state.editLayoutMode
                )
            }

            // ---- RAM Usage
            MenuSection("RAM usage", null) {
                val xmx = state.xmxMb.coerceAtLeast(1)
                val usedFraction = (rssMb.toFloat() / xmx).coerceIn(0f, 1f)
                Text(
                    "Game (proses): $rssMb MB  •  Batas JVM: ${state.xmxMb} MB",
                    color = scheme.onSurface,
                    fontSize = 11.sp
                )
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                    color = if (usedFraction > 0.9f) Color(0xFFF87171) else scheme.primary,
                    trackColor = scheme.onSurface.copy(alpha = 0.10f)
                )
                Text(
                    "RAM perangkat: ${availMb} MB bebas dari ${totalMb} MB",
                    color = scheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }

            // ---- Keluar
            Button(
                onClick = {
                    if (confirmExit) state.onExit() else confirmExit = true
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(40.dp)
            ) {
                Text(
                    if (confirmExit) "Ketuk lagi untuk keluar" else "Keluar game",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MenuSection(title: String, description: String?, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = scheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (description != null) {
            Text(description, color = scheme.onSurfaceVariant, fontSize = 10.sp)
        }
        content()
    }
}
