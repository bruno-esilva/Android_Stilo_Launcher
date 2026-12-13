package com.stilo.launcher.data.system

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.stilo.launcher.domain.ManeuverDirection
import com.stilo.launcher.domain.MediaState
import com.stilo.launcher.domain.NavigationApp
import com.stilo.launcher.domain.NavigationPreviewState
import com.stilo.launcher.domain.WhatsAppMessage
import java.util.Locale

class StiloNotificationListenerService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var currentController: MediaController? = null

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            bindBestMediaController(controllers.orEmpty())
        }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushCurrentMediaState()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushCurrentMediaState()
        }

        override fun onSessionDestroyed() {
            refreshActiveMediaSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        SystemIntegrationBridge.setListenerConnected(true)
        setupMediaSessionTracking()
        scanActiveNotificationsForNavigation()
    }

    override fun onListenerDisconnected() {
        teardownMediaSessionTracking()
        SystemIntegrationBridge.setListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        teardownMediaSessionTracking()
        super.onDestroy()
    }

    private fun setupMediaSessionTracking() {
        runCatching {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = manager
            val component = ComponentName(this, StiloNotificationListenerService::class.java)
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            bindBestMediaController(manager.getActiveSessions(component))
        }
    }

    private fun refreshActiveMediaSessions() {
        runCatching {
            val manager = mediaSessionManager ?: return
            val component = ComponentName(this, StiloNotificationListenerService::class.java)
            bindBestMediaController(manager.getActiveSessions(component))
        }
    }

    private fun teardownMediaSessionTracking() {
        runCatching { currentController?.unregisterCallback(controllerCallback) }
        currentController = null
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        SystemIntegrationBridge.setActiveMediaController(null)
    }

    private fun bindBestMediaController(controllers: List<MediaController>) {
        val chosen = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.metadata != null
        } ?: controllers.firstOrNull()

        if (currentController?.sessionToken != chosen?.sessionToken) {
            runCatching { currentController?.unregisterCallback(controllerCallback) }
            currentController = chosen
            runCatching { currentController?.registerCallback(controllerCallback) }
        }

        SystemIntegrationBridge.setActiveMediaController(currentController)
        pushCurrentMediaState()
    }

    private fun pushCurrentMediaState() {
        val ctrl = currentController
        if (ctrl == null) {
            SystemIntegrationBridge.updateMedia(null)
            return
        }
        val meta = ctrl.metadata
        val pb = ctrl.playbackState

        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: "Mídia em reprodução"
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ctrl.packageName
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val position = pb?.position ?: 0L
        val progress = if (duration > 0L) {
            (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING

        SystemIntegrationBridge.updateMedia(
            MediaState(
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                progress = progress,
                isLiveSynced = true,
                sourcePackage = ctrl.packageName
            )
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        when (item.packageName) {
            NavigationApp.WAZE.packageName -> parseNavigationNotification(item, NavigationApp.WAZE)
            NavigationApp.GOOGLE_MAPS.packageName -> parseNavigationNotification(item, NavigationApp.GOOGLE_MAPS)
            "com.whatsapp", "com.whatsapp.w4b" -> parseWhatsAppNotification(item)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg == NavigationApp.WAZE.packageName || pkg == NavigationApp.GOOGLE_MAPS.packageName) {
            scanActiveNotificationsForNavigation()
        }
    }

    private fun scanActiveNotificationsForNavigation() {
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val navNotif = active.firstOrNull {
            it.packageName == NavigationApp.WAZE.packageName ||
                it.packageName == NavigationApp.GOOGLE_MAPS.packageName
        }
        if (navNotif == null) {
            SystemIntegrationBridge.updateNavigation(null)
            return
        }
        val app = if (navNotif.packageName == NavigationApp.WAZE.packageName) {
            NavigationApp.WAZE
        } else {
            NavigationApp.GOOGLE_MAPS
        }
        parseNavigationNotification(navNotif, app)
    }

    private fun parseNavigationNotification(sbn: StatusBarNotification, app: NavigationApp) {
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()

        val allLines = listOf(title, text, subText, bigText).filter { it.isNotBlank() }
        if (allLines.isEmpty()) return

        val joined = allLines.joinToString(" • ")

        // Detecta distância da próxima manobra (ex.: "350 m", "1,2 km", "200m")
        val distRegex = Regex("(\\d+(?:[.,]\\d+)?\\s*(?:km|m))\\b", RegexOption.IGNORE_CASE)
        val distMatches = distRegex.findAll(joined).map { it.groupValues[1].trim() }.toList()

        val distanceToManeuver = distMatches.firstOrNull() ?: "--"
        val remainingDistance = if (distMatches.size >= 2) distMatches.last() else (distMatches.firstOrNull() ?: "--")

        // Detecta minutos restantes (ex.: "17 min", "1 h 12 min")
        val minMatch = Regex("(\\d+)\\s*min", RegexOption.IGNORE_CASE).find(joined)
        val hourMatch = Regex("(\\d+)\\s*h", RegexOption.IGNORE_CASE).find(joined)
        val remainingMinutes = (hourMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0) * 60 +
            (minMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0)

        // Detecta ETA (ex.: "14:52")
        val etaMatch = Regex("\\b([0-2]?\\d:[0-5]\\d)\\b").find(joined)
        val eta = etaMatch?.groupValues?.get(1) ?: "--:--"

        // Escolhe o texto principal mais informativo para a instrução
        val instruction = when {
            title.isNotBlank() && !distRegex.matches(title) && text.isNotBlank() -> "$title — $text"
            text.isNotBlank() -> text
            title.isNotBlank() -> title
            else -> bigText
        }.take(90)

        val lower = joined.lowercase(Locale("pt", "BR"))
        val direction = when {
            lower.contains("direita") || lower.contains("right") -> ManeuverDirection.RIGHT
            lower.contains("esquerda") || lower.contains("left") -> ManeuverDirection.LEFT
            else -> ManeuverDirection.STRAIGHT
        }

        SystemIntegrationBridge.updateNavigation(
            NavigationPreviewState(
                app = app,
                isActive = true,
                isLiveSynced = true,
                nextInstruction = instruction,
                distanceToManeuver = distanceToManeuver,
                eta = eta,
                remainingDistance = remainingDistance,
                remainingMinutes = remainingMinutes,
                direction = direction,
                routeProgress = 0.55f
            )
        )
    }

    private fun parseWhatsAppNotification(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() || text.isBlank()) return
        if (title.equals("WhatsApp", ignoreCase = true)) return

        SystemIntegrationBridge.emitWhatsAppMessage(
            WhatsAppMessage(
                id = "${sbn.key}_${sbn.postTime}",
                sender = title,
                preview = text,
                timeAgo = "Agora"
            )
        )
    }
}
