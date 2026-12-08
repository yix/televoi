package com.televoi.app.playback

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/**
 * Thin Media3 ExoPlayer wrapper for playing downloaded Telegram .ogg voice notes.
 * Manages transient audio focus externally so music pauses and resumes cleanly,
 * and stops automatically if audio becomes noisy (e.g., Bluetooth headphones disconnect).
 */
class VoicePlayer(
    private val context: Context,
    private val onPlaybackStarted: () -> Unit,
    private val onPlaybackCompleted: () -> Unit,
    private val onPlaybackError: (Throwable) -> Unit,
    private val onBecomingNoisyOrFocusLost: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioFocusController = AudioFocusController(
        context = context,
        onFocusLost = {
            stop()
            onBecomingNoisyOrFocusLost()
        }
    )

    private var player: ExoPlayer? = null
    private var notifiedStarted = false
    @Volatile
    private var isActivePlayback = false

    fun playFile(localPath: String) {
        isActivePlayback = true
        runOnMain {
            val file = File(localPath)
            if (!file.exists()) {
                isActivePlayback = false
                onPlaybackError(IllegalStateException("Voice file does not exist: $localPath"))
                return@runOnMain
            }

            val exo = ensurePlayer()
            notifiedStarted = false

            audioFocusController.requestTransientFocus()
            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    fun skip() {
        runOnMain {
            if (!isActivePlayback) return@runOnMain
            isActivePlayback = false
            player?.stop()
            player?.clearMediaItems()
            audioFocusController.abandonFocus()
            onPlaybackCompleted()
        }
    }

    fun stop() {
        isActivePlayback = false
        runOnMain {
            player?.stop()
            player?.clearMediaItems()
            audioFocusController.abandonFocus()
        }
    }

    fun release() {
        isActivePlayback = false
        runOnMain {
            audioFocusController.abandonFocus()
            player?.release()
            player = null
        }
    }

    fun isPlayingOrBuffering(): Boolean = isActivePlayback

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }

        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        return ExoPlayer.Builder(context)
            .setAudioAttributes(attrs, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying && !notifiedStarted && isActivePlayback) {
                            notifiedStarted = true
                            onPlaybackStarted()
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED && isActivePlayback) {
                            isActivePlayback = false
                            audioFocusController.abandonFocus()
                            onPlaybackCompleted()
                        }
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (!playWhenReady &&
                            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY &&
                            isActivePlayback
                        ) {
                            isActivePlayback = false
                            exo.stop()
                            exo.clearMediaItems()
                            audioFocusController.abandonFocus()
                            onBecomingNoisyOrFocusLost()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (isActivePlayback) {
                            isActivePlayback = false
                            audioFocusController.abandonFocus()
                            onPlaybackError(error)
                        }
                    }
                })
                player = exo
            }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
