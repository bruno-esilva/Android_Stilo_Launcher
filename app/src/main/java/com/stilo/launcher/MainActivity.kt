package com.stilo.launcher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stilo.launcher.domain.NavigationApp
import com.stilo.launcher.ui.DashboardScreen
import com.stilo.launcher.ui.DashboardViewModel
import com.stilo.launcher.ui.components.AppDrawerDialog
import com.stilo.launcher.ui.components.SettingsDialog

class MainActivity : ComponentActivity() {

    private val viewModel: DashboardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableImmersiveMode()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Mantém o launcher fixo em primeiro plano
            }
        })

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val apps by viewModel.installedApps.collectAsStateWithLifecycle()

            var showAppDrawer by remember { mutableStateOf(false) }
            var showSettings by remember { mutableStateOf(false) }

            DashboardScreen(
                state = state,
                onSlotMetricChange = viewModel::updateSlotMetric,
                onReadMessage = viewModel::speakMessage,
                onDismissBanner = viewModel::dismissBanner,
                onPlayPause = viewModel::togglePlayPause,
                onNextTrack = viewModel::nextTrack,
                onPrevTrack = viewModel::prevTrack,
                onOpenAppDrawer = {
                    viewModel.loadInstalledApps()
                    showAppDrawer = true
                },
                onOpenNavigation = { openNavigationApp(state.navigation.app) },
                onSwitchNavigationApp = viewModel::toggleNavigationApp,
                onOpenSettings = { showSettings = true }
            )

            if (showAppDrawer) {
                AppDrawerDialog(
                    apps = apps,
                    onLaunchApp = { pkg ->
                        showAppDrawer = false
                        launchApp(pkg)
                    },
                    onDismiss = { showAppDrawer = false }
                )
            }

            if (showSettings) {
                SettingsDialog(
                    simulationRunning = state.simulationRunning,
                    currentNavApp = state.navigation.app,
                    onToggleSimulation = viewModel::toggleSimulation,
                    onSwitchNavigationApp = viewModel::toggleNavigationApp,
                    onSimulateWhatsApp = viewModel::triggerSimulatedWhatsApp,
                    onSimulateOverheat = viewModel::triggerOverheatAlertTest,
                    onResetCards = viewModel::resetCardsToDefault,
                    onOpenAndroidSettings = {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    },
                    onDismiss = { showSettings = false }
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveMode()
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun openNavigationApp(preferred: NavigationApp) {
        val ordered = if (preferred == NavigationApp.WAZE) {
            listOf(NavigationApp.WAZE.packageName, NavigationApp.GOOGLE_MAPS.packageName)
        } else {
            listOf(NavigationApp.GOOGLE_MAPS.packageName, NavigationApp.WAZE.packageName)
        }
        for (pkg in ordered) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                startActivity(intent)
                return
            }
        }
        Toast.makeText(this, "Waze ou Google Maps não encontrado", Toast.LENGTH_SHORT).show()
    }

    private fun launchApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            startActivity(intent)
        } else {
            Toast.makeText(this, "Não foi possível abrir o app", Toast.LENGTH_SHORT).show()
        }
    }
}
