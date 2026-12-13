package com.stilo.launcher.ui

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stilo.launcher.data.obd.BluetoothObdTransport
import com.stilo.launcher.data.obd.ObdPollingEngine
import com.stilo.launcher.data.obd.ObdUpdate
import com.stilo.launcher.data.obd.UsbObdTransport
import com.stilo.launcher.data.preferences.CardPrefsStore
import com.stilo.launcher.data.simulation.TelemetrySimulator
import com.stilo.launcher.data.system.SystemIntegrationBridge
import com.stilo.launcher.domain.DtcItem
import com.stilo.launcher.domain.DashboardState
import com.stilo.launcher.domain.InstalledApp
import com.stilo.launcher.domain.ManeuverDirection
import com.stilo.launcher.domain.MediaState
import com.stilo.launcher.domain.MetricType
import com.stilo.launcher.domain.NavigationApp
import com.stilo.launcher.domain.ObdConnectionMode
import com.stilo.launcher.domain.ObdProtocol
import com.stilo.launcher.domain.PairedBtDevice
import com.stilo.launcher.domain.WhatsAppMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsStore = CardPrefsStore(application)
    private val simulator = TelemetrySimulator()
    private val obdEngine = ObdPollingEngine()
    private val scan21xxTrigger = AtomicBoolean(false)
    private val readDtcTrigger = AtomicBoolean(false)
    private val clearDtcTrigger = AtomicBoolean(false)
    private val resetTripFuelTrigger = AtomicBoolean(false)

    private val _state = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps.asStateFlow()

    private var telemetryJob: Job? = null
    private var navSimJob: Job? = null
    private var bannerJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val logTimeFmt = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR"))

    private val playlist = listOf(
        MediaState("Ainda Gosto Dela", "Skank", true, 0.35f),
        MediaState("Tempo Perdido", "Legião Urbana", true, 0.12f),
        MediaState("Anna Júlia", "Los Hermanos", true, 0.60f),
        MediaState("Primeiros Erros", "Capital Inicial", true, 0.25f)
    )
    private var currentTrackIndex = 0
    private var mockMsgCounter = 3

    private data class NavStep(
        val instruction: String,
        val startMeters: Int,
        val direction: ManeuverDirection
    )

    private val simulatedRoute = listOf(
        NavStep("Vire à direita na Av. Radial Leste", 400, ManeuverDirection.RIGHT),
        NavStep("Siga em frente pela Marginal Tietê", 950, ManeuverDirection.STRAIGHT),
        NavStep("Vire à esquerda na Av. Celso Garcia", 300, ManeuverDirection.LEFT),
        NavStep("Mantenha-se à direita — Saída Penha", 600, ManeuverDirection.RIGHT)
    )

    init {
        initTts(application)
        observeSavedSlots()
        observeSystemIntegrations()
        startSimulationMode()
        startNavigationSimulation()
        startMediaProgressTicker()
        loadInstalledApps()
    }

    private fun initTts(application: Application) {
        tts = TextToSpeech(application) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("pt", "BR")
                ttsReady = true
            }
        }
    }

    private fun observeSystemIntegrations() {
        viewModelScope.launch {
            SystemIntegrationBridge.listenerConnected.collect { connected ->
                _state.update { it.copy(notificationSyncEnabled = connected) }
            }
        }
        viewModelScope.launch {
            SystemIntegrationBridge.liveMedia.collect { live ->
                if (live != null) {
                    _state.update { it.copy(media = live) }
                } else if (_state.value.media.isLiveSynced) {
                    _state.update { it.copy(media = MediaState()) }
                }
            }
        }
        viewModelScope.launch {
            SystemIntegrationBridge.liveNavigation.collect { liveNav ->
                if (liveNav != null) {
                    _state.update { it.copy(navigation = liveNav) }
                } else if (_state.value.navigation.isLiveSynced) {
                    _state.update { current ->
                        current.copy(
                            navigation = current.navigation.copy(
                                isLiveSynced = false,
                                isActive = false,
                                distanceToManeuver = "--",
                                nextInstruction = "Sem rota ativa — toque para abrir",
                                eta = "--:--",
                                remainingDistance = "--",
                                remainingMinutes = 0
                            )
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            SystemIntegrationBridge.incomingWhatsApp.collect { msg ->
                if (!isWhatsAppSenderAllowed(msg.sender)) return@collect
                _state.update { current ->
                    current.copy(
                        messages = listOf(msg) + current.messages.take(4),
                        activeBanner = msg
                    )
                }
                bannerJob?.cancel()
                bannerJob = viewModelScope.launch {
                    delay(6500L)
                    dismissBanner()
                }
            }
        }
    }

    private fun observeSavedSlots() {
        viewModelScope.launch {
            prefsStore.selectedSlots.collect { slots ->
                _state.update { it.copy(selectedSlots = slots) }
            }
        }
        viewModelScope.launch {
            prefsStore.whatsappFilterEnabled.collect { enabled ->
                _state.update { it.copy(whatsappFilterEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            prefsStore.whatsappAllowedContacts.collect { contacts ->
                _state.update { it.copy(whatsappAllowedContacts = contacts) }
            }
        }
    }

    private fun isWhatsAppSenderAllowed(sender: String): Boolean {
        val cur = _state.value
        if (!cur.whatsappFilterEnabled) return true
        val allowed = cur.whatsappAllowedContacts
        if (allowed.isEmpty()) return false
        val normalizedSender = sender.trim().lowercase(Locale("pt", "BR"))
        return allowed.any { contact ->
            normalizedSender.contains(contact.trim().lowercase(Locale("pt", "BR")))
        }
    }

    fun setWhatsAppFilterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setWhatsAppFilterEnabled(enabled)
        }
    }

    fun addWhatsAppAllowedContact(name: String) {
        viewModelScope.launch {
            prefsStore.addWhatsAppAllowedContact(name)
        }
    }

    fun removeWhatsAppAllowedContact(name: String) {
        viewModelScope.launch {
            prefsStore.removeWhatsAppAllowedContact(name)
        }
    }

    private fun appendObdLog(entry: String) {
        val line = "[${logTimeFmt.format(Date())}] $entry"
        _state.update { current ->
            current.copy(obdLogs = (current.obdLogs + line).takeLast(150))
        }
    }

    fun clearObdLogs() {
        _state.update { it.copy(obdLogs = emptyList()) }
    }

    fun requestReadDtcs() {
        val cur = _state.value
        if (cur.obdMode == ObdConnectionMode.SIMULATION) {
            appendObdLog("Conecte no ELM327 antes de ler os erros da ECU")
            return
        }
        if (cur.isReadingDtcs) return
        readDtcTrigger.set(true)
        appendObdLog("Leitura de erros (DTC) enfileirada...")
    }

    fun requestClearDtcs() {
        val cur = _state.value
        if (cur.obdMode == ObdConnectionMode.SIMULATION) {
            appendObdLog("Conecte no ELM327 antes de apagar erros da ECU")
            return
        }
        if (cur.isReadingDtcs) return
        clearDtcTrigger.set(true)
        appendObdLog("Limpeza de erros (DTC) enfileirada...")
    }

    fun requestResetTripFuel() {
        resetTripFuelTrigger.set(true)
        _state.update { current ->
            val updated = current.values.toMutableMap()
            updated[MetricType.AVG_FUEL] = "--"
            current.copy(values = updated)
        }
    }

    fun requestScan21xx() {
        val cur = _state.value
        if (cur.obdMode == ObdConnectionMode.SIMULATION) {
            appendObdLog("Conecte no ELM327 (Bluetooth ou USB) antes de varrer 21 XX")
            return
        }
        if (cur.obdProtocol != ObdProtocol.FIAT_KWP) {
            appendObdLog("Selecione o protocolo Fiat KWP antes de varrer 21 XX")
            return
        }
        if (cur.isScanning21xx) return
        scan21xxTrigger.set(true)
        appendObdLog("Varredura 21 00..21 FF enfileirada (aguarde ~25s)...")
    }

    fun selectObdProtocol(protocol: ObdProtocol) {
        _state.update { it.copy(obdProtocol = protocol) }
        appendObdLog("Protocolo selecionado: ${protocol.shortLabel}")
        val cur = _state.value
        when (cur.obdMode) {
            ObdConnectionMode.BLUETOOTH -> cur.selectedBtAddress?.let { connectBluetoothObd(it) }
            ObdConnectionMode.USB -> connectUsbObd()
            ObdConnectionMode.SIMULATION -> Unit
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshPairedBluetoothDevices() {
        val btManager = getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        val list = runCatching {
            adapter?.bondedDevices?.map { dev ->
                PairedBtDevice(
                    name = dev.name ?: "Dispositivo sem nome",
                    address = dev.address
                )
            }?.sortedBy { it.name.lowercase() } ?: emptyList()
        }.getOrDefault(emptyList())

        _state.update { it.copy(pairedDevices = list) }
    }

    fun startSimulationMode() {
        telemetryJob?.cancel()
        _state.update {
            it.copy(
                obdMode = ObdConnectionMode.SIMULATION,
                simulationRunning = true,
                obdConnected = true,
                obdStatusText = "Modo Simulação ativo"
            )
        }
        telemetryJob = viewModelScope.launch {
            simulator.stream().collect { sim ->
                _state.update { current ->
                    current.copy(
                        rpm = sim.rpm,
                        speedKmh = sim.speedKmh,
                        gear = sim.gear,
                        values = sim.metrics
                    )
                }
            }
        }
    }

    private fun emptyMetrics(): Map<MetricType, String> =
        MetricType.entries.associateWith { "--" }

    fun connectBluetoothObd(address: String) {
        val btManager = getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update { it.copy(obdConnected = false, obdStatusText = "Ative o Bluetooth primeiro") }
            return
        }

        val protocol = _state.value.obdProtocol
        telemetryJob?.cancel()
        _state.update {
            it.copy(
                obdMode = ObdConnectionMode.BLUETOOTH,
                simulationRunning = false,
                selectedBtAddress = address,
                obdConnected = false,
                obdStatusText = "Conectando via Bluetooth...",
                rpm = 0,
                speedKmh = 0,
                gear = 0,
                values = emptyMetrics()
            )
        }

        val transport = BluetoothObdTransport(adapter, address)
        telemetryJob = viewModelScope.launch {
            obdEngine.stream(transport, protocol, scan21xxTrigger, readDtcTrigger, clearDtcTrigger, resetTripFuelTrigger).collect { update ->
                applyObdUpdate(update)
            }
        }
    }

    fun connectUsbObd() {
        val protocol = _state.value.obdProtocol
        telemetryJob?.cancel()
        _state.update {
            it.copy(
                obdMode = ObdConnectionMode.USB,
                simulationRunning = false,
                obdConnected = false,
                obdStatusText = "Procurando ELM327 USB...",
                rpm = 0,
                speedKmh = 0,
                gear = 0,
                values = emptyMetrics()
            )
        }

        val transport = UsbObdTransport(getApplication())
        telemetryJob = viewModelScope.launch {
            obdEngine.stream(transport, protocol, scan21xxTrigger, readDtcTrigger, clearDtcTrigger, resetTripFuelTrigger).collect { update ->
                applyObdUpdate(update)
            }
        }
    }

    private fun applyObdUpdate(update: ObdUpdate) {
        when (update) {
            is ObdUpdate.Status -> {
                _state.update {
                    it.copy(
                        obdConnected = update.connected,
                        obdStatusText = update.message
                    )
                }
            }
            is ObdUpdate.Log -> {
                appendObdLog(update.entry)
            }
            is ObdUpdate.ScanState -> {
                _state.update { it.copy(isScanning21xx = update.scanning) }
            }
            is ObdUpdate.DtcState -> {
                _state.update { current ->
                    current.copy(
                        isReadingDtcs = update.reading,
                        dtcCodes = update.dtcs ?: current.dtcCodes,
                        dtcStatusMessage = update.message ?: current.dtcStatusMessage
                    )
                }
            }
            is ObdUpdate.Telemetry -> {
                _state.update { current ->
                    val mergedValues = current.values.toMutableMap()
                    mergedValues.putAll(update.metrics)
                    current.copy(
                        obdConnected = true,
                        rpm = update.rpm ?: current.rpm,
                        speedKmh = update.speedKmh ?: current.speedKmh,
                        values = mergedValues
                    )
                }
            }
        }
    }

    fun toggleNavigationApp() {
        _state.update { current ->
            val nextApp = if (current.navigation.app == NavigationApp.WAZE) {
                NavigationApp.GOOGLE_MAPS
            } else {
                NavigationApp.WAZE
            }
            current.copy(navigation = current.navigation.copy(app = nextApp))
        }
    }

    private fun startNavigationSimulation() {
        navSimJob?.cancel()
        navSimJob = viewModelScope.launch {
            var stepIdx = 0
            var metersLeft = simulatedRoute[0].startMeters
            var totalKm = 8.4f
            val timeFmt = SimpleDateFormat("HH:mm", Locale("pt", "BR"))

            while (true) {
                val speedKmh = _state.value.speedKmh.coerceAtLeast(18)
                val deltaMeters = (speedKmh / 3.6f * 1.2f).toInt().coerceAtLeast(10)
                metersLeft -= deltaMeters
                totalKm = (totalKm - deltaMeters / 1000f).coerceAtLeast(0.4f)

                if (metersLeft <= 20) {
                    stepIdx = (stepIdx + 1) % simulatedRoute.size
                    metersLeft = simulatedRoute[stepIdx].startMeters
                    if (totalKm <= 0.6f) totalKm = 8.4f
                }

                val currentStep = simulatedRoute[stepIdx]
                val distLabel = if (metersLeft >= 1000) {
                    String.format(Locale("pt", "BR"), "%.1f km", metersLeft / 1000f)
                } else {
                    "${(metersLeft / 10) * 10} m"
                }

                val minutesLeft = ((totalKm / 30f) * 60f).toInt().coerceAtLeast(2)
                val etaCal = Calendar.getInstance().apply { add(Calendar.MINUTE, minutesLeft) }
                val progress = 1f - (metersLeft.toFloat() / currentStep.startMeters.toFloat()).coerceIn(0f, 1f)

                if (_state.value.navigation.isLiveSynced || _state.value.notificationSyncEnabled) {
                    delay(1500L)
                    continue
                }
                _state.update { current ->
                    current.copy(
                        navigation = current.navigation.copy(
                            nextInstruction = currentStep.instruction,
                            distanceToManeuver = distLabel,
                            eta = timeFmt.format(etaCal.time),
                            remainingDistance = String.format(Locale("pt", "BR"), "%.1f km", totalKm),
                            remainingMinutes = minutesLeft,
                            direction = currentStep.direction,
                            routeProgress = progress
                        )
                    )
                }
                delay(1200L)
            }
        }
    }

    private fun startMediaProgressTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _state.update { current ->
                    if (!current.media.isPlaying) current
                    else {
                        val next = current.media.progress + 0.01f
                        current.copy(
                            media = current.media.copy(progress = if (next >= 1f) 0f else next)
                        )
                    }
                }
            }
        }
    }

    fun updateSlotMetric(slotIndex: Int, metric: MetricType) {
        viewModelScope.launch {
            prefsStore.saveSlot(slotIndex, metric)
        }
    }

    fun resetCardsToDefault() {
        viewModelScope.launch {
            prefsStore.resetDefaults()
        }
    }

    fun triggerSimulatedWhatsApp() {
        val sampleSenders = listOf("Daniel", "Mariana Silva", "Grupo Família", "Oficina Auto")
        val sampleTexts = listOf(
            "Já saiu de casa? O café já está pronto!",
            "Quando chegar na esquina me avisa que eu abro o portão.",
            "Passa no mercado e pega pão se der tempo.",
            "Testando notificação flutuante no Stilo Launcher!"
        )
        val idx = mockMsgCounter % sampleSenders.size
        val msg = WhatsAppMessage(
            id = (mockMsgCounter++).toString(),
            sender = sampleSenders[idx],
            preview = sampleTexts[idx],
            timeAgo = "Agora"
        )
        _state.update { current ->
            current.copy(
                messages = listOf(msg) + current.messages.take(4),
                activeBanner = msg
            )
        }
        bannerJob?.cancel()
        bannerJob = viewModelScope.launch {
            delay(6500L)
            dismissBanner()
        }
    }

    fun triggerOverheatAlertTest() {
        _state.update { current ->
            val updated = current.values.toMutableMap()
            updated[MetricType.COOLANT_TEMP] = "104"
            current.copy(values = updated)
        }
    }

    fun dismissBanner() {
        _state.update { it.copy(activeBanner = null) }
    }

    fun speakMessage(message: WhatsAppMessage) {
        if (ttsReady) {
            tts?.speak(
                "Mensagem de ${message.sender}. ${message.preview}",
                TextToSpeech.QUEUE_FLUSH,
                null,
                message.id
            )
        }
    }

    fun togglePlayPause() {
        val dispatched = SystemIntegrationBridge.sendPlayPause(getApplication())
        if (!dispatched || !_state.value.media.isLiveSynced) {
            _state.update { it.copy(media = it.media.copy(isPlaying = !it.media.isPlaying)) }
        }
    }

    fun nextTrack() {
        val dispatched = SystemIntegrationBridge.sendNextTrack(getApplication())
        if (!dispatched && !_state.value.media.isLiveSynced) {
            currentTrackIndex = (currentTrackIndex + 1) % playlist.size
            _state.update { it.copy(media = playlist[currentTrackIndex]) }
        }
    }

    fun prevTrack() {
        val dispatched = SystemIntegrationBridge.sendPrevTrack(getApplication())
        if (!dispatched && !_state.value.media.isLiveSynced) {
            currentTrackIndex = if (currentTrackIndex - 1 < 0) playlist.lastIndex else currentTrackIndex - 1
            _state.update { it.copy(media = playlist[currentTrackIndex]) }
        }
    }

    fun triggerSimulatedDtcTest() {
        val sample = listOf(
            DtcItem("P0105", "Presente (Teste)", "Sensor de pressão absoluta (MAP)"),
            DtcItem("P0300", "Intermitente (Teste)", "Falha de ignição aleatória/múltiplos cilindros")
        )
        _state.update {
            it.copy(
                dtcCodes = sample,
                dtcStatusMessage = "${sample.size} erro(s) simulado(s) no painel"
            )
        }
    }

    fun clearSimulatedDtcs() {
        _state.update { it.copy(dtcCodes = emptyList(), dtcStatusMessage = null) }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = getApplication<Application>().packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = pm.queryIntentActivities(intent, 0)
                .map { resolveInfo ->
                    InstalledApp(
                        label = resolveInfo.loadLabel(pm).toString(),
                        packageName = resolveInfo.activityInfo.packageName,
                        icon = runCatching { resolveInfo.loadIcon(pm) }.getOrNull()
                    )
                }
                .filter { it.packageName != getApplication<Application>().packageName }
                .sortedBy { it.label.lowercase() }

            _installedApps.value = apps
        }
    }

    override fun onCleared() {
        telemetryJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        super.onCleared()
    }
}
