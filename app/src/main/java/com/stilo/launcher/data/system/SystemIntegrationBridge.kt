package com.stilo.launcher.data.system

import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import com.stilo.launcher.domain.MediaState
import com.stilo.launcher.domain.NavigationPreviewState
import com.stilo.launcher.domain.WhatsAppMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

object SystemIntegrationBridge {

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val _liveMedia = MutableStateFlow<MediaState?>(null)
    val liveMedia: StateFlow<MediaState?> = _liveMedia.asStateFlow()

    private val _liveNavigation = MutableStateFlow<NavigationPreviewState?>(null)
    val liveNavigation: StateFlow<NavigationPreviewState?> = _liveNavigation.asStateFlow()

    private val _incomingWhatsApp = MutableSharedFlow<WhatsAppMessage>(extraBufferCapacity = 16)
    val incomingWhatsApp: SharedFlow<WhatsAppMessage> = _incomingWhatsApp.asSharedFlow()

    @Volatile
    private var activeMediaController: MediaController? = null

    fun setListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
        if (!connected) {
            activeMediaController = null
            _liveMedia.value = null
            _liveNavigation.value = null
        }
    }

    fun setActiveMediaController(controller: MediaController?) {
        activeMediaController = controller
    }

    fun updateMedia(media: MediaState?) {
        _liveMedia.value = media
    }

    fun updateNavigation(navigation: NavigationPreviewState?) {
        _liveNavigation.value = navigation
    }

    fun emitWhatsAppMessage(message: WhatsAppMessage) {
        _incomingWhatsApp.tryEmit(message)
    }

    fun sendPlayPause(context: Context): Boolean {
        val controller = activeMediaController
        if (controller != null) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            return true
        }
        return dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun sendNextTrack(context: Context): Boolean {
        val controller = activeMediaController
        if (controller != null) {
            controller.transportControls.skipToNext()
            return true
        }
        return dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun sendPrevTrack(context: Context): Boolean {
        val controller = activeMediaController
        if (controller != null) {
            controller.transportControls.skipToPrevious()
            return true
        }
        return dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    private fun dispatchMediaKey(context: Context, keyCode: Int): Boolean {
        return runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false
            val now = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            true
        }.getOrDefault(false)
    }
}
