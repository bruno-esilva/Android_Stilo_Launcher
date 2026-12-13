package com.stilo.launcher.domain

import android.graphics.drawable.Drawable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class ObdConnectionMode(val label: String) {
    SIMULATION("Simulação"),
    BLUETOOTH("Bluetooth"),
    USB("USB")
}

enum class ObdProtocol(val shortLabel: String, val atCommand: String, val description: String) {
    FIAT_KWP("Fiat KWP", "ATSP5", "Fiat KWP2000 (ATSH 81 10 F1 + ATFI)"),
    AUTO("Auto (SP0)", "ATSP0", "Detecção automática OBD2"),
    KWP_FAST("KWP (SP5)", "ATSP5", "ISO 14230-4 KWP Fast (OBD2)"),
    ISO_9141("ISO (SP3)", "ATSP3", "ISO 9141-2 (OBD2)")
}

data class DtcItem(
    val code: String,
    val statusLabel: String,
    val description: String
)

data class PairedBtDevice(
    val name: String,
    val address: String
)

enum class MetricType(
    val label: String,
    val unit: String,
    val icon: ImageVector,
    val warningThreshold: Float? = null
) {
    COOLANT_TEMP("ARREFECIMENTO", "°C", Icons.Rounded.Thermostat, warningThreshold = 100f),
    BATTERY_VOLTAGE("BATERIA", "V", Icons.Rounded.BatteryChargingFull),
    ENGINE_LOAD("CARGA DO MOTOR", "%", Icons.Rounded.Speed),
    INSTANT_FUEL("CONSUMO INST.", "km/L", Icons.Rounded.LocalGasStation),
    AVG_FUEL("CONSUMO MÉDIO", "km/L", Icons.Rounded.Analytics),
    FUEL_LEVEL("COMBUSTÍVEL", "%", Icons.Rounded.EvStation),
    INTAKE_TEMP("AR ADMISSÃO", "°C", Icons.Rounded.Air),
    THROTTLE_POS("BORBOLETA", "%", Icons.Rounded.Tune)
}

enum class NavigationApp(
    val displayName: String,
    val packageName: String
) {
    WAZE("Waze", "com.waze"),
    GOOGLE_MAPS("Google Maps", "com.google.android.apps.maps")
}

enum class ManeuverDirection {
    RIGHT, LEFT, STRAIGHT
}

data class NavigationPreviewState(
    val app: NavigationApp = NavigationApp.WAZE,
    val isActive: Boolean = true,
    val isLiveSynced: Boolean = false,
    val nextInstruction: String = "Vire à direita na Av. Radial Leste",
    val distanceToManeuver: String = "350 m",
    val eta: String = "14:52",
    val remainingDistance: String = "8,4 km",
    val remainingMinutes: Int = 17,
    val direction: ManeuverDirection = ManeuverDirection.RIGHT,
    val routeProgress: Float = 0.25f
)

data class WhatsAppMessage(
    val id: String,
    val sender: String,
    val preview: String,
    val timeAgo: String
)

data class MediaState(
    val title: String = "Nenhuma mídia ativa",
    val artist: String = "Toque Play ou abra seu player",
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val isLiveSynced: Boolean = false,
    val sourcePackage: String? = null
)

data class InstalledApp(
    val label: String,
    val packageName: String,
    val icon: Drawable? = null
)

data class DashboardState(
    val obdMode: ObdConnectionMode = ObdConnectionMode.SIMULATION,
    val obdProtocol: ObdProtocol = ObdProtocol.FIAT_KWP,
    val simulationRunning: Boolean = true,
    val obdConnected: Boolean = true,
    val obdStatusText: String = "Modo Simulação ativo",
    val obdLogs: List<String> = emptyList(),
    val isScanning21xx: Boolean = false,
    val isReadingDtcs: Boolean = false,
    val dtcStatusMessage: String? = null,
    val dtcCodes: List<DtcItem> = emptyList(),
    val notificationSyncEnabled: Boolean = false,
    val whatsappFilterEnabled: Boolean = false,
    val whatsappAllowedContacts: List<String> = emptyList(),
    val selectedBtAddress: String? = null,
    val pairedDevices: List<PairedBtDevice> = emptyList(),
    val gear: Int = 3,
    val rpm: Int = 2450,
    val maxRpm: Int = 7000,
    val redlineRpm: Int = 6500,
    val speedKmh: Int = 78,
    val values: Map<MetricType, String> = mapOf(
        MetricType.COOLANT_TEMP to "92",
        MetricType.BATTERY_VOLTAGE to "14.2",
        MetricType.ENGINE_LOAD to "38",
        MetricType.INSTANT_FUEL to "11.4",
        MetricType.AVG_FUEL to "9.8",
        MetricType.FUEL_LEVEL to "64",
        MetricType.INTAKE_TEMP to "36",
        MetricType.THROTTLE_POS to "22"
    ),
    val selectedSlots: List<MetricType> = listOf(
        MetricType.COOLANT_TEMP,
        MetricType.BATTERY_VOLTAGE,
        MetricType.ENGINE_LOAD,
        MetricType.INSTANT_FUEL,
        MetricType.AVG_FUEL,
        MetricType.THROTTLE_POS
    ),
    val media: MediaState = MediaState(),
    val navigation: NavigationPreviewState = NavigationPreviewState(),
    val messages: List<WhatsAppMessage> = listOf(
        WhatsAppMessage("1", "Mariana Silva", "Já estou chegando, onde vocês estão?", "Agora"),
        WhatsAppMessage("2", "Carlos (Família)", "O trânsito na rodovia está livre, pode vir", "5 min atrás")
    ),
    val activeBanner: WhatsAppMessage? = null
)
