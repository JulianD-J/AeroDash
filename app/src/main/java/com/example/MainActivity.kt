package com.example

import android.content.ComponentCallbacks2
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.screens.DashboardScreen
import com.example.util.SystemHealthHelper
import com.example.viewmodel.DashboardViewModel

class MainActivity : ComponentActivity(), ComponentCallbacks2 {

    private val dashboardViewModel: DashboardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            enableEdgeToEdge()
        } catch (_: Throwable) {}
        setContent {
            val state by dashboardViewModel.uiState.collectAsState()

            LaunchedEffect(state.immersiveModeEnabled) {
                applyImmersiveMode(state.immersiveModeEnabled)
            }

            LaunchedEffect(state.targetWindowBrightness) {
                SystemHealthHelper.applyWindowBrightness(this@MainActivity, state.targetWindowBrightness)
            }

            DashboardScreen(viewModel = dashboardViewModel)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        dashboardViewModel.onTrimMemory(level)
    }

    private fun applyImmersiveMode(enabled: Boolean) {
        try {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (enabled) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        } catch (_: Throwable) {}
    }
}
