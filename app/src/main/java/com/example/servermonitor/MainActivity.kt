package com.example.servermonitor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.servermonitor.ui.ServerMonitorViewModel
import com.example.servermonitor.ui.screens.ServerDashboardScreen
import com.example.servermonitor.ui.theme.ServerMonitorTheme

class MainActivity : FragmentActivity() {

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* No-op: alerts work automatically when granted */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enableHighestRefreshRate()
        com.example.servermonitor.notifications.BackgroundHealthWorker.syncSchedule(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val initialTab = intent?.getIntExtra(
            com.example.servermonitor.widget.ServerMonitorWidgetProvider.EXTRA_OPEN_TAB,
            0
        ) ?: 0

        setContent {
            val vm: ServerMonitorViewModel = viewModel(
                factory = ServerMonitorViewModel.factory(applicationContext)
            )
            val uiState = vm.uiState.collectAsStateWithLifecycle().value
            ServerMonitorTheme(dynamicColor = uiState.serverConfig.dynamicColorsEnabled) {
                ServerDashboardScreen(viewModel = vm, initialTab = initialTab)
            }
        }
    }

    private fun enableHighestRefreshRate() {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return

        val currentMode = display.mode
        val bestMode = display.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate }

        if (bestMode != null && bestMode.modeId != currentMode.modeId) {
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
            }
        }
    }
}
