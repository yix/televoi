package com.televoi.app.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Requests AUDIOFOCUS_GAIN_TRANSIENT for speech playback so background music apps
 * pause temporarily and automatically resume when the voice note finishes.
 */
class AudioFocusController(
    context: Context,
    private val onFocusLost: () -> Unit
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var currentRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> onFocusLost()
        }
    }

    fun requestTransientFocus(): Boolean {
        val manager = audioManager ?: return false
        if (currentRequest != null) return true

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()

        val result = manager.requestAudioFocus(request)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            currentRequest = request
            return true
        }
        return false
    }

    fun abandonFocus() {
        val request = currentRequest ?: return
        currentRequest = null
        audioManager?.abandonAudioFocusRequest(request)
    }
}
