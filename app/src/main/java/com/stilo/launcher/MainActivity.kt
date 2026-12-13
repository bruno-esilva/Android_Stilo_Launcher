package com.stilo.launcher

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.stilo.launcher.domain.NavigationApp
import com.stilo.launcher.ui.DashboardScreen
import com.stilo.launcher.ui.DashboardViewModel
import com.stilo.launcher.ui.components.AppDrawerDialog
import com.stilo.launcher.ui.components.SettingsDialog

class MainActivity : ComponentActivity() {

    private val viewModel: DashboardViewModel by viewModels()

    private val btPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPairedBluetoothDevices()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableImmersiveMode()
        requestBluetoothPermissions()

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
                onOpenSettings = {
                    viewModel.refreshPairedBluetoothDevices()
                    showSettings = true
                }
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
                    obdMode = state.obdMode,
                    obdProtocol = state.obdProtocol,
                    obdStatusText = state.obdStatusText,
                    obdLogs = state.obdLogs,
                    isScanning21xx = state.isScanning21xx,
                    isReadingDtcs = state.isReadingDtcs,
                    dtcStatusMessage = state.dtcStatusMessage,
                    dtcCodes = state.dtcCodes,
                    notificationSyncEnabled = state.notificationSyncEnabled,
                    whatsappFilterEnabled = state.whatsappFilterEnabled,
                    whatsappAllowedContacts = state.whatsappAllowedContacts,
                    pairedDevices = state.pairedDevices,
                    selectedBtAddress = state.selectedBtAddress,
                    currentNavApp = state.navigation.app,
                    onSelectSimulation = viewModel::startSimulationMode,
                    onSelectProtocol = viewModel::selectObdProtocol,
                    onConnectBluetooth = { address -> viewModel.connectBluetoothObd(address) },
                    onRefreshBluetooth = {
                        requestBluetoothPermissions()
                        viewModel.refreshPairedBluetoothDevices()
                    },
                    onConnectUsb = { requestUsbAndConnect() },
                    onScan21xx = viewModel::requestScan21xx,
                    onReadDtcs = viewModel::requestReadDtcs,
                    onClearDtcs = viewModel::requestClearDtcs,
                    onResetTripFuel = viewModel::requestResetTripFuel,
                    onClearLogs = viewModel::clearObdLogs,
                    onSwitchNavigationApp = viewModel::toggleNavigationApp,
                    onSimulateWhatsApp = viewModel::triggerSimulatedWhatsApp,
                    onSimulateOverheat = viewModel::triggerOverheatAlertTest,
                    onResetCards = viewModel::resetCardsToDefault,
                    onOpenNotificationAccess = {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }.onFailure {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                    },
                    onToggleWhatsAppFilter = viewModel::setWhatsAppFilterEnabled,
                    onAddWhatsAppContact = viewModel::addWhatsAppAllowedContact,
                    onRemoveWhatsAppContact = viewModel::removeWhatsAppAllowedContact,
                    onSimulateDtc = viewModel::triggerSimulatedDtcTest,
                    onOpenAndroidSettings = {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    },
                    onDismiss = { showSettings = false }
                )
            }
        }
    }

    private fun requestBluetoothPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        btPermissionLauncher.launch(perms)
    }

    private fun requestUsbAndConnect() {
        val usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        if (drivers.isEmpty()) {
            Toast.makeText(this, "Nenhum ELM327 USB detectado", Toast.LENGTH_SHORT).show()
            return
        }
        val device = drivers.first().device
        if (!usbManager.hasPermission(device)) {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            val pi = PendingIntent.getBroadcast(this, 0, Intent("com.stilo.launcher.USB_PERMISSION"), flags)
            usbManager.requestPermission(device, pi)
            Toast.makeText(this, "Aceite a permissão USB e toque em USB novamente", Toast.LENGTH_LONG).show()
        } else {
            viewModel.connectUsbObd()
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
