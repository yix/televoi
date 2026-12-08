package com.televoi.app.notification

import android.app.ForegroundServiceStartNotAllowedException
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
import com.televoi.app.TelevoiApp
import com.televoi.app.bluetooth.BluetoothAudioMatcher
import com.televoi.app.playback.VoicePlaybackService

class TelegramNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        // 1. Fast-fail package check
        if (!NotificationParser.isSupportedPackage(sbn.packageName)) return

        // 2. Cached settings check (zero disk I/O) & active phone/VoIP call check
        val app = application as? TelevoiApp ?: return
        val settings = app.settingsRepository.currentSettings
        if (!settings.serviceEnabled) return
        if (!settings.hasValidCredentials) return

        val audioManager = getSystemService(AudioManager::class.java) ?: return
        if (audioManager.mode != AudioManager.MODE_NORMAL) return

        // 3. Bluetooth audio output route check
        if (!BluetoothAudioMatcher.isTargetBluetoothAudioActive(
                audioManager = audioManager,
                targetAddress = settings.targetBluetoothAddress,
                targetName = settings.targetBluetoothName
            )
        ) {
            return
        }

        // 4. Voice message notification detection (ignores group summaries & stale thread messages)
        val snapshot = NotificationParser.extractSnapshot(sbn)
        val parsed = NotificationParser.parseVoiceNotification(snapshot, settings.voiceKeywords)
            ?: return

        // 5. Dispatch to on-demand foreground playback service
        val intent = VoicePlaybackService.createTriggerIntent(
            context = this,
            senderTitle = parsed.senderTitle,
            postTimeMillis = parsed.postTimeMillis
        )
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.e(
                TAG,
                "Blocked from starting VoicePlaybackService in background. " +
                    "Ensure Battery Optimization exemption is enabled for Televoi.",
                e
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start VoicePlaybackService", e)
        }
    }

    private companion object {
        const val TAG = "TelevoiNotifListener"
    }
}
