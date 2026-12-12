package com.stilo.launcher.ui

import android.app.Application
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stilo.launcher.data.preferences.CardPrefsStore
import com.stilo.launcher.data.simulation.TelemetrySimulator
import com.stilo.launcher.domain.DashboardState
import com.stilo.launcher.domain.InstalledApp
import com.stilo.launcher.domain.MediaState
import com.stilo.launcher.domain.MetricType
import com.stilo.launcher.domain.WhatsAppMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsStore = CardPrefsStore(application)
    private val simulator = TelemetrySimulator()

    private val _state = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps.asStateFlow()

    private var simJob: Job? = null
    private var bannerJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val playlist = listOf(
        MediaState("Ainda Gosto Dela", "Skank", true, 0.35f),
        MediaState("Tempo Perdido", "Legião Urbana", true, 0.12f),
        MediaState("Anna Júlia", "Los Hermanos", true, 0.60f),
        MediaState("Primeiros Erros", "Capital Inicial", true, 0.25f)
    )
    private var currentTrackIndex = 0
    private var mockMsgCounter = 3

    init {
        initTts(application)
        observeSavedSlots()
        startSimulation()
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

    private fun observeSavedSlots() {
        viewModelScope.launch {
            prefsStore.selectedSlots.collect { slots ->
                _state.update { it.copy(selectedSlots = slots) }
            }
        }
    }

    fun toggleSimulation() {
        val running = !_state.value.simulationRunning
        _state.update { it.copy(simulationRunning = running, obdConnected = running) }
        if (running) startSimulation() else simJob?.cancel()
    }

    private fun startSimulation() {
        simJob?.cancel()
        simJob = viewModelScope.launch {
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
        _state.update { it.copy(media = it.media.copy(isPlaying = !it.media.isPlaying)) }
    }

    fun nextTrack() {
        currentTrackIndex = (currentTrackIndex + 1) % playlist.size
        _state.update { it.copy(media = playlist[currentTrackIndex]) }
    }

    fun prevTrack() {
        currentTrackIndex = if (currentTrackIndex - 1 < 0) playlist.lastIndex else currentTrackIndex - 1
        _state.update { it.copy(media = playlist[currentTrackIndex]) }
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
        tts?.stop()
        tts?.shutdown()
        super.onCleared()
    }
}
