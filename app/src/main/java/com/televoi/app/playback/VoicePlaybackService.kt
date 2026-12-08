package com.televoi.app.playback

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.televoi.app.R
import com.televoi.app.TelevoiApp
import com.televoi.app.bluetooth.BluetoothAudioMatcher
import com.televoi.app.tdlib.VoiceMessageCandidate
import com.televoi.app.tdlib.VoiceMessageMatcher
import com.televoi.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

class VoicePlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    private val playedMessageIds = mutableSetOf<Long>()
    private val queuedMessageIds = mutableSetOf<Long>()
    private val playbackQueue = ArrayDeque<VoiceMessageCandidate>()

    private lateinit var app: TelevoiApp
    private lateinit var audioManager: AudioManager
    private lateinit var voicePlayer: VoicePlayer

    private var wakeLock: PowerManager.WakeLock? = null
    private var idleTimerJob: Job? = null
    private var liveUpdatesJob: Job? = null
    private var currentCandidate: VoiceMessageCandidate? = null
    private var currentWasSkipped = false
    private val isTdAcquired = AtomicBoolean(false)
    private val isShuttingDown = AtomicBoolean(false)

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val settings = app.settingsRepository.currentSettings
            val stillConnected = BluetoothAudioMatcher.isTargetBluetoothAudioActive(
                audioManager = audioManager,
                targetAddress = settings.targetBluetoothAddress,
                targetName = settings.targetBluetoothName
            )
            if (!stillConnected) {
                Log.i(TAG, "Target Bluetooth device disconnected; stopping playback immediately")
                serviceScope.launch {
                    stopAndShutdown("target Bluetooth disconnected")
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as TelevoiApp
        audioManager = requireNotNull(getSystemService(AudioManager::class.java))

        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "televoi:VoicePlaybackService"
        )?.apply {
            setReferenceCounted(false)
            acquire(MAX_WAKELOCK_MS)
        }

        voicePlayer = VoicePlayer(
            context = this,
            onPlaybackStarted = { handlePlaybackStarted() },
            onPlaybackCompleted = { handlePlaybackFinished(completedNormally = !currentWasSkipped) },
            onPlaybackError = { error ->
                Log.e(TAG, "ExoPlayer playback error", error)
                handlePlaybackFinished(completedNormally = false)
            },
            onBecomingNoisyOrFocusLost = {
                Log.i(TAG, "Audio became noisy or focus lost; stopping playback")
                serviceScope.launch {
                    stopAndShutdown("audio became noisy or focus lost")
                }
            }
        )

        audioManager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper()))
        startCollectingIncomingVoiceMessages()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must call startForeground immediately on every startForegroundService delivery
        promoteToForeground(getString(R.string.playback_notification_title))

        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch { stopAndShutdown("user tapped Stop") }
                return START_NOT_STICKY
            }

            ACTION_SKIP -> {
                currentWasSkipped = true
                voicePlayer.skip()
                return START_NOT_STICKY
            }

            else -> {
                val senderTitle = intent?.getStringExtra(EXTRA_SENDER_TITLE)
                serviceScope.launch {
                    handleTrigger(senderTitle)
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isShuttingDown.set(true)
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        idleTimerJob?.cancel()
        liveUpdatesJob?.cancel()
        voicePlayer.release()
        if (isTdAcquired.compareAndSet(true, false)) {
            app.appScope.launch {
                app.tdLibManager.release(TD_LEASE_OWNER)
            }
        }
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startCollectingIncomingVoiceMessages() {
        liveUpdatesJob = serviceScope.launch {
            app.tdLibManager.incomingVoiceMessages.collect { candidate ->
                if (isShuttingDown.get()) return@collect
                val nowSeconds = System.currentTimeMillis() / 1000L
                val accepted = queueMutex.withLock {
                    VoiceMessageMatcher.filterAndRank(
                        candidates = listOf(candidate),
                        playedMessageIds = playedMessageIds + queuedMessageIds,
                        senderTitle = null,
                        nowEpochSeconds = nowSeconds
                    )
                }
                if (accepted.isNotEmpty()) {
                    enqueueCandidates(accepted)
                }
            }
        }
    }

    private suspend fun handleTrigger(senderTitle: String?) {
        if (isShuttingDown.get()) return
        cancelIdleTimer()

        val acquired = if (isTdAcquired.compareAndSet(false, true)) {
            val ok = app.tdLibManager.acquire(TD_LEASE_OWNER)
            if (!ok) {
                isTdAcquired.set(false)
            }
            ok
        } else {
            true
        }

        if (!acquired) {
            Log.w(TAG, "Unable to acquire TDLib session (missing API credentials)")
            stopAndShutdown("missing TDLib credentials")
            return
        }

        updateNotificationText("Connecting to Telegram…")
        val ready = app.tdLibManager.waitUntilReady(timeoutMs = TD_READY_TIMEOUT_MS)
        if (!ready) {
            Log.w(TAG, "TDLib did not reach Ready + Connected state within timeout")
            restartIdleTimerIfIdle()
            return
        }

        val knownIds = queueMutex.withLock { playedMessageIds + queuedMessageIds }
        var matched = app.tdLibManager.findRecentVoiceMessages(
            senderTitle = senderTitle,
            playedMessageIds = knownIds
        )

        // Notification can arrive slightly before MTProto sync delivers the latest message.
        if (matched.isEmpty() && !hasActiveOrQueuedWork()) {
            delay(SYNC_RETRY_DELAY_MS)
            val refreshedIds = queueMutex.withLock { playedMessageIds + queuedMessageIds }
            matched = app.tdLibManager.findRecentVoiceMessages(
                senderTitle = senderTitle,
                playedMessageIds = refreshedIds
            )
        }

        if (matched.isNotEmpty()) {
            // Queue the top matching voice note (plus any other fresh voice notes from the same chat)
            val primaryChatId = matched.first().chatId
            val toQueue = matched.filter { it.chatId == primaryChatId }
                .sortedBy { it.dateSeconds }
            enqueueCandidates(toQueue)
        } else {
            restartIdleTimerIfIdle()
        }
    }

    private suspend fun enqueueCandidates(candidates: List<VoiceMessageCandidate>) {
        var shouldStartNext = false
        queueMutex.withLock {
            for (candidate in candidates) {
                if (candidate.messageId !in playedMessageIds && candidate.messageId !in queuedMessageIds) {
                    queuedMessageIds.add(candidate.messageId)
                    playbackQueue.addLast(candidate)
                }
            }
            if (currentCandidate == null && playbackQueue.isNotEmpty()) {
                shouldStartNext = true
            }
        }
        if (shouldStartNext) {
            playNextInQueue()
        }
    }

    private suspend fun playNextInQueue() {
        if (isShuttingDown.get()) return

        val next = queueMutex.withLock {
            if (currentCandidate != null) return
            playbackQueue.removeFirstOrNull()?.also {
                currentCandidate = it
                currentWasSkipped = false
            }
        }

        if (next == null) {
            updateNotificationText("Idle — closing soon")
            restartIdleTimer()
            return
        }

        cancelIdleTimer()

        val settings = app.settingsRepository.currentSettings
        val btStillConnected = BluetoothAudioMatcher.isTargetBluetoothAudioActive(
            audioManager = audioManager,
            targetAddress = settings.targetBluetoothAddress,
            targetName = settings.targetBluetoothName
        )
        if (!btStillConnected) {
            Log.i(TAG, "Aborting playback: target Bluetooth device is not connected")
            stopAndShutdown("Bluetooth disconnected before playback")
            return
        }

        val senderLabel = next.chatTitle.ifBlank { "Telegram" }
        updateNotificationText("Downloading voice note from $senderLabel…")

        val localPath = app.tdLibManager.downloadVoiceFile(next.fileId)
        if (localPath.isNullOrBlank()) {
            Log.w(TAG, "Failed to download voice note fileId=${next.fileId}")
            queueMutex.withLock {
                queuedMessageIds.remove(next.messageId)
                currentCandidate = null
            }
            playNextInQueue()
            return
        }

        updateNotificationText("Playing voice message from $senderLabel")
        voicePlayer.playFile(localPath)
    }

    private fun handlePlaybackStarted() {
        val candidate = currentCandidate ?: return
        serviceScope.launch {
            queueMutex.withLock {
                playedMessageIds.add(candidate.messageId)
            }
            app.tdLibManager.markVoiceListened(candidate.chatId, candidate.messageId)
        }
    }

    private fun handlePlaybackFinished(completedNormally: Boolean) {
        val finished = currentCandidate ?: return
        serviceScope.launch {
            queueMutex.withLock {
                playedMessageIds.add(finished.messageId)
                queuedMessageIds.remove(finished.messageId)
                currentCandidate = null
            }

            if (completedNormally && app.settingsRepository.currentSettings.markAsReadAfterListened) {
                app.tdLibManager.markMessageRead(finished.chatId, finished.messageId)
            }

            app.tdLibManager.deleteLocalFile(finished.fileId)
            playNextInQueue()
        }
    }

    private suspend fun hasActiveOrQueuedWork(): Boolean = queueMutex.withLock {
        currentCandidate != null || playbackQueue.isNotEmpty() || voicePlayer.isPlayingOrBuffering()
    }

    private suspend fun restartIdleTimerIfIdle() {
        if (!hasActiveOrQueuedWork()) {
            restartIdleTimer()
        }
    }

    private fun cancelIdleTimer() {
        idleTimerJob?.cancel()
        idleTimerJob = null
    }

    private fun restartIdleTimer() {
        cancelIdleTimer()
        val timeoutSeconds = app.settingsRepository.currentSettings.idleTimeoutSeconds
        idleTimerJob = serviceScope.launch {
            delay(timeoutSeconds * 1000L)
            if (!hasActiveOrQueuedWork()) {
                stopAndShutdown("idle timeout (${timeoutSeconds}s) expired")
            }
        }
    }

    private suspend fun stopAndShutdown(reason: String) {
        if (!isShuttingDown.compareAndSet(false, true)) return
        Log.i(TAG, "Shutting down VoicePlaybackService: $reason")
        cancelIdleTimer()
        liveUpdatesJob?.cancel()
        queueMutex.withLock {
            playbackQueue.clear()
            queuedMessageIds.clear()
            currentCandidate = null
        }
        voicePlayer.release()
        if (isTdAcquired.compareAndSet(true, false)) {
            app.tdLibManager.release(TD_LEASE_OWNER)
        }
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun promoteToForeground(contentText: String) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(contentText),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
    }

    private fun updateNotificationText(contentText: String) {
        if (isShuttingDown.get()) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val skipIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoicePlaybackService::class.java).setAction(ACTION_SKIP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, VoicePlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, TelevoiApp.PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_voice_notification)
            .setContentTitle(getString(R.string.playback_notification_title))
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(0, getString(R.string.action_skip), skipIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "VoicePlaybackService"
        private const val NOTIFICATION_ID = 4101
        private const val TD_LEASE_OWNER = "VoicePlaybackService"
        private const val TD_READY_TIMEOUT_MS = 15_000L
        private const val SYNC_RETRY_DELAY_MS = 1_500L
        private const val MAX_WAKELOCK_MS = 5 * 60 * 1000L

        const val ACTION_TRIGGER = "com.televoi.app.action.TRIGGER_VOICE_PLAYBACK"
        const val ACTION_SKIP = "com.televoi.app.action.SKIP_VOICE_PLAYBACK"
        const val ACTION_STOP = "com.televoi.app.action.STOP_VOICE_PLAYBACK"

        const val EXTRA_SENDER_TITLE = "extra_sender_title"
        const val EXTRA_POST_TIME = "extra_post_time"

        fun createTriggerIntent(
            context: Context,
            senderTitle: String?,
            postTimeMillis: Long
        ): Intent = Intent(context, VoicePlaybackService::class.java).apply {
            action = ACTION_TRIGGER
            putExtra(EXTRA_SENDER_TITLE, senderTitle)
            putExtra(EXTRA_POST_TIME, postTimeMillis)
        }
    }
}
