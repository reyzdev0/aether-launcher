package com.aether.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.launcher.ui.LauncherScreen
import com.aether.launcher.ui.theme.AetherLauncherTheme
import com.aether.launcher.viewmodel.LauncherViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AetherLauncherTheme {
                val launcherViewModel: LauncherViewModel = viewModel()
                LauncherScreen(viewModel = launcherViewModel)
            }
        }
    }
}
