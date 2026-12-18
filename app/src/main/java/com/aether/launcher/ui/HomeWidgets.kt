package com.aether.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DayLabels = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

internal fun formatPlaytime(ms: Long): String {
    val totalMin = ms / 60_000L
    return when {
        ms <= 0L -> "0"
        totalMin < 1L -> "<1m"
        totalMin < 60L -> "${totalMin}m"
        else -> "${totalMin / 60}j${if (totalMin % 60 > 0) " ${totalMin % 60}m" else ""}"
    }
}

/** Bar chart playtime Senin..Minggu. Kalau belum ada data, semua batang bernilai 0. */
@Composable
internal fun PlaytimeChartCard(
    weekMs: List<Long>,
    todayIndex: Int,
    allInstances: Boolean,
    onScopeChange: (Boolean) -> Unit,
    elevatedColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val values = if (weekMs.size == 7) weekMs else List(7) { 0L }
    val total = values.sum()
    val maxValue = maxOf(values.max(), 30L * 60_000L)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(elevatedColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Playtime minggu ini", color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Total ${formatPlaytime(total)}",
                    color = scheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
            SegmentedControl(
                options = listOf("Semua", "Instance ini"),
                selectedIndex = if (allInstances) 0 else 1,
                onSelect = { onScopeChange(it == 0) }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val barArea = (maxHeight - 34.dp).coerceAtLeast(16.dp)
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                for (i in 0 until 7) {
                    val v = values[i]
                    val isToday = i == todayIndex
                    val barHeight = if (v <= 0L) 3.dp else (barArea * (v.toFloat() / maxValue)).coerceAtLeast(4.dp)
                    val barColor = when {
                        v <= 0L -> scheme.onSurface.copy(alpha = 0.14f)
                        isToday -> scheme.primary
                        else -> scheme.primary.copy(alpha = 0.55f)
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            formatPlaytime(v),
                            color = scheme.onSurfaceVariant,
                            fontSize = 9.sp,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(barHeight)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(barColor)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            DayLabels[i],
                            color = if (isToday) scheme.primary else scheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/** Log launcher/game: selalu terlihat, auto-scroll ke baris terbaru. */
@Composable
internal fun LogOutputCard(
    logs: List<String>,
    statusText: String,
    isBusy: Boolean,
    progress: Float,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val listState = rememberLazyListState()

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) listState.scrollToItem(logs.size - 1)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF121417))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Log", color = Color(0xFFE6E9EE), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(
                statusText,
                color = Color(0xFF9BA3B0),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        if (isBusy) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                color = primary,
                trackColor = Color.White.copy(alpha = 0.08f)
            )
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(logs) { log ->
                Text(
                    text = log,
                    color = when {
                        log.contains("[Error]") || log.contains("ERROR") || log.contains("CRASH") -> Color(0xFFF87171)
                        log.contains("[Done]") -> primary
                        log.contains("[Runtime]") || log.contains("[Fabric]") || log.contains("[Mods]") ||
                            log.contains("[Bridge]") || log.contains("[Auth]") || log.contains("[Modpack]") -> Color(0xFF38BDF8)
                        else -> Color(0xFFCBD5E1)
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }
}
