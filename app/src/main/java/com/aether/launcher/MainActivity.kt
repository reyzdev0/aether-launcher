package com.aether.launcher

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.launcher.ui.LauncherScreen
import com.aether.launcher.ui.theme.AetherLauncherTheme
import com.aether.launcher.utils.DeviceCompatibility
import com.aether.launcher.viewmodel.LauncherViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Safe EdgeToEdge untuk Android 8.0 - 15 (mencegah crash SystemBar pada Helio P35 / Android 9-11)
        try {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
            )
        } catch (_: Throwable) {
            // Fallback aman jika ROM OEM memblokir translucent system bars
        }

        super.onCreate(savedInstanceState)

        setContent {
            val context = LocalContext.current
            var crashLogText by remember { mutableStateOf<String?>(null) }

            // Cek apakah ada log crash dari sesi sebelumnya agar mudah didebug
            LaunchedEffect(Unit) {
                val logDir = context.getExternalFilesDir(null) ?: context.filesDir
                val crashFile = File(logDir, "aether_crash_log.txt")
                if (crashFile.exists()) {
                    crashLogText = crashFile.readText()
                }
            }

            if (crashLogText != null) {
                CrashFallbackScreen(
                    logText = crashLogText!!,
                    onDismiss = {
                        val logDir = context.getExternalFilesDir(null) ?: context.filesDir
                        File(logDir, "aether_crash_log.txt").delete()
                        crashLogText = null
                    }
                )
            } else {
                val launcherViewModel: LauncherViewModel = viewModel()
                val state by launcherViewModel.uiState.collectAsState()

                AetherLauncherTheme(preset = state.themePreset) {
                    LauncherScreen(viewModel = launcherViewModel)
                }
            }
        }
    }
}

@Composable
private fun CrashFallbackScreen(logText: String, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0xFF0F172A))
            .padding(16.dp)
    ) {
        Text(
            text = "Terdeteksi Error Sebelumnya (${DeviceCompatibility.getDeviceSummary()})",
            color = androidx.compose.ui.graphics.Color(0xFFF43F5E),
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(androidx.compose.ui.graphics.Color(0xFF1E293B))
                .padding(8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = logText,
                color = androidx.compose.ui.graphics.Color(0xFFE2E8F0),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onDismiss) {
            Text("Hapus Log & Lanjut Masuk Launcher")
        }
    }
}
