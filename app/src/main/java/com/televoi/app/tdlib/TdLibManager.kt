package com.televoi.app.tdlib

import android.content.Context
import android.util.Log
import com.televoi.app.data.SettingsRepository
import io.github.tdlibandroid.ktx.TdClient
import io.github.tdlibandroid.ktx.TdException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import java.io.File

/**
 * App-scoped singleton managing an on-demand TDLib client shared cleanly between
 * MainActivity (authentication) and VoicePlaybackService (voice playback).
 *
 * Uses named reference counting so TDLib runs only while at least one lease is active
 * and closes cleanly when the last lease is released.
 */
class TdLibManager(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val appScope: CoroutineScope
) {
    private val tdFilesDir = File(context.applicationContext.filesDir, "tdlib")
    private val lifecycleMutex = Mutex()
    private val activeLeases = mutableSetOf<String>()

    private var client: TdClient? = null
    private var updatesJob: Job? = null
    private var closedSignal: CompletableDeferred<Unit>? = null

    private val _authState = MutableStateFlow<TdAuthState>(TdAuthState.Idle)
    val authState: StateFlow<TdAuthState> = _authState.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _incomingVoiceMessages = MutableSharedFlow<VoiceMessageCandidate>(
        extraBufferCapacity = 32
    )
    val incomingVoiceMessages: SharedFlow<VoiceMessageCandidate> = _incomingVoiceMessages.asSharedFlow()

    suspend fun acquire(owner: String): Boolean = lifecycleMutex.withLock {
        val settings = settingsRepository.currentSettings
        if (!settings.hasValidCredentials) {
            _authState.value = TdAuthState.WaitingCredentials
            return@withLock false
        }

        activeLeases.add(owner)
        if (client != null) {
            return@withLock true
        }

        startClientLocked(
            apiId = settings.effectiveApiId,
            apiHash = settings.effectiveApiHash
        )
        true
    }

    suspend fun release(owner: String) = lifecycleMutex.withLock {
        activeLeases.remove(owner)
        if (activeLeases.isNotEmpty()) {
            return@withLock
        }
        closeClientLocked()
    }

    suspend fun waitUntilReady(timeoutMs: Long = 15_000L): Boolean {
        val activeClient = lifecycleMutex.withLock { client } ?: return false
        try {
            withTimeoutOrNull(timeoutMs) {
                activeClient.awaitInit()
            } ?: return false
        } catch (e: Exception) {
            Log.e(TAG, "TDLib init failed", e)
            return false
        }

        val ready = withTimeoutOrNull(timeoutMs) {
            combine(authState, isConnected) { auth, connected ->
                auth is TdAuthState.Ready && connected
            }.filter { it }.first()
        }
        return ready == true
    }

    suspend fun submitPhoneNumber(phoneNumber: String): Result<Unit> = runClientCommand { td ->
        td.send(TdApi.SetAuthenticationPhoneNumber(phoneNumber, null))
        Unit
    }

    suspend fun submitAuthCode(code: String): Result<Unit> = runClientCommand { td ->
        td.send(TdApi.CheckAuthenticationCode(code))
        Unit
    }

    suspend fun submitPassword(password: String): Result<Unit> = runClientCommand { td ->
        td.send(TdApi.CheckAuthenticationPassword(password))
        Unit
    }

    suspend fun logOut(): Result<Unit> = runClientCommand { td ->
        td.send(TdApi.LogOut())
        Unit
    }

    suspend fun findRecentVoiceMessages(
        senderTitle: String?,
        playedMessageIds: Set<Long>,
        limit: Int = 10
    ): List<VoiceMessageCandidate> {
        val td = lifecycleMutex.withLock { client } ?: return emptyList()

        // Ensure recent main chats are loaded from server/cache; TDLib returns 404 when all are loaded.
        try {
            td.send(TdApi.LoadChats(TdApi.ChatListMain(), limit))
        } catch (e: TdException) {
            if (e.code != 404) {
                Log.w(TAG, "LoadChats failed (${e.code}): ${e.message}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "LoadChats error", e)
        }

        val chatIds = try {
            td.send(TdApi.GetChats(TdApi.ChatListMain(), limit)).chatIds
        } catch (e: Exception) {
            Log.e(TAG, "GetChats failed", e)
            return emptyList()
        }

        val candidates = mutableListOf<VoiceMessageCandidate>()
        for (chatId in chatIds) {
            val chat = try {
                td.send(TdApi.GetChat(chatId))
            } catch (e: Exception) {
                Log.w(TAG, "GetChat($chatId) failed", e)
                continue
            }
            val lastMessage = chat.lastMessage ?: continue
            extractVoiceCandidate(lastMessage, chat)?.let { candidates.add(it) }
        }

        val nowSeconds = System.currentTimeMillis() / 1000L
        return VoiceMessageMatcher.filterAndRank(
            candidates = candidates,
            playedMessageIds = playedMessageIds,
            senderTitle = senderTitle,
            nowEpochSeconds = nowSeconds
        )
    }

    suspend fun downloadVoiceFile(fileId: Int): String? {
        val td = lifecycleMutex.withLock { client } ?: return null
        return try {
            val file = td.send(
                TdApi.DownloadFile(
                    fileId,
                    /* priority = */ 32,
                    /* offset = */ 0L,
                    /* limit = */ 0L,
                    /* synchronous = */ true
                )
            )
            file.local?.path?.takeIf { it.isNotBlank() && file.local.isDownloadingCompleted }
        } catch (e: Exception) {
            Log.e(TAG, "DownloadFile($fileId) failed", e)
            null
        }
    }

    suspend fun markVoiceListened(chatId: Long, messageId: Long) {
        val td = lifecycleMutex.withLock { client } ?: return
        try {
            td.send(TdApi.OpenMessageContent(chatId, messageId))
        } catch (e: Exception) {
            Log.w(TAG, "OpenMessageContent($chatId, $messageId) failed", e)
        }
    }

    suspend fun markMessageRead(chatId: Long, messageId: Long) {
        val td = lifecycleMutex.withLock { client } ?: return
        try {
            td.send(TdApi.ViewMessages(chatId, longArrayOf(messageId), null, true))
        } catch (e: Exception) {
            Log.w(TAG, "ViewMessages($chatId, $messageId) failed", e)
        }
    }

    suspend fun deleteLocalFile(fileId: Int) {
        val td = lifecycleMutex.withLock { client } ?: return
        try {
            td.send(TdApi.DeleteFile(fileId))
        } catch (e: Exception) {
            Log.w(TAG, "DeleteFile($fileId) failed", e)
        }
    }

    private fun startClientLocked(apiId: Int, apiHash: String) {
        tdFilesDir.mkdirs()
        _authState.value = TdAuthState.Connecting
        _isConnected.value = false

        val closedDeferred = CompletableDeferred<Unit>()
        closedSignal = closedDeferred

        val newClient = TdClient(
            filesDir = tdFilesDir.absolutePath,
            verbosityLevel = 1,
            apiId = apiId,
            apiHash = apiHash,
            dispatcher = Dispatchers.IO
        )
        client = newClient

        updatesJob = appScope.launch(Dispatchers.IO) {
            newClient.updates.collect { update ->
                handleUpdate(newClient, update, closedDeferred)
            }
        }

        newClient.init()
    }

    private suspend fun closeClientLocked() {
        val active = client ?: return
        val closedDeferred = closedSignal
        client = null
        closedSignal = null
        _isConnected.value = false

        try {
            withTimeoutOrNull(CLOSE_TIMEOUT_MS) {
                active.send(TdApi.Close())
                closedDeferred?.await()
            }
        } catch (_: Exception) {
            // Best-effort graceful close before releasing native client
        }

        try {
            active.close()
        } catch (_: Exception) {
        }

        updatesJob?.cancel()
        updatesJob = null
        _authState.value = TdAuthState.Idle
    }

    private fun handleUpdate(
        td: TdClient,
        update: TdApi.Update,
        closedDeferred: CompletableDeferred<Unit>
    ) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> {
                handleAuthStateUpdate(update.authorizationState, closedDeferred)
            }

            is TdApi.UpdateConnectionState -> {
                _isConnected.value = update.state is TdApi.ConnectionStateReady
            }

            is TdApi.UpdateNewMessage -> {
                val message = update.message
                if (!message.isOutgoing && message.content is TdApi.MessageVoiceNote) {
                    appScope.launch(Dispatchers.IO) {
                        val chat = try {
                            td.send(TdApi.GetChat(message.chatId))
                        } catch (e: Exception) {
                            Log.w(TAG, "GetChat for UpdateNewMessage failed", e)
                            null
                        }
                        if (chat != null) {
                            extractVoiceCandidate(message, chat)?.let { candidate ->
                                _incomingVoiceMessages.tryEmit(candidate)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleAuthStateUpdate(
        state: TdApi.AuthorizationState,
        closedDeferred: CompletableDeferred<Unit>
    ) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                _authState.value = TdAuthState.Connecting
            }

            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _authState.value = TdAuthState.WaitingPhoneNumber
            }

            is TdApi.AuthorizationStateWaitCode -> {
                _authState.value = TdAuthState.WaitingCode()
            }

            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = TdAuthState.WaitingPassword(
                    passwordHint = state.passwordHint?.takeIf { it.isNotBlank() }
                )
            }

            is TdApi.AuthorizationStateReady -> {
                _authState.value = TdAuthState.Ready
            }

            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = TdAuthState.LoggingOut
            }

            is TdApi.AuthorizationStateClosed -> {
                closedDeferred.complete(Unit)
                appScope.launch(Dispatchers.IO) {
                    lifecycleMutex.withLock {
                        if (activeLeases.isEmpty()) {
                            _authState.value = TdAuthState.Idle
                        } else {
                            // After LogOut, TDLib transitions to AuthorizationStateClosed.
                            // Spin up a fresh client so the UI returns cleanly to phone-number entry.
                            val oldClient = client
                            client = null
                            updatesJob?.cancel()
                            updatesJob = null
                            try {
                                oldClient?.close()
                            } catch (_: Exception) {
                            }
                            val settings = settingsRepository.currentSettings
                            if (settings.hasValidCredentials) {
                                startClientLocked(
                                    apiId = settings.effectiveApiId,
                                    apiHash = settings.effectiveApiHash
                                )
                            } else {
                                _authState.value = TdAuthState.WaitingCredentials
                            }
                        }
                    }
                }
            }
        }
    }

    private fun extractVoiceCandidate(
        message: TdApi.Message,
        chat: TdApi.Chat
    ): VoiceMessageCandidate? {
        val voiceContent = message.content as? TdApi.MessageVoiceNote ?: return null
        val voiceNote = voiceContent.voiceNote ?: return null
        val fileId = voiceNote.voice?.id ?: return null
        val isMuted = (chat.notificationSettings?.muteFor ?: 0) > 0

        return VoiceMessageCandidate(
            chatId = message.chatId,
            messageId = message.id,
            fileId = fileId,
            chatTitle = chat.title.orEmpty(),
            dateSeconds = message.date,
            durationSeconds = voiceNote.duration,
            isOutgoing = message.isOutgoing,
            isMuted = isMuted
        )
    }

    private suspend fun <T> runClientCommand(block: suspend (TdClient) -> T): Result<T> {
        val td = lifecycleMutex.withLock { client }
            ?: return Result.failure(IllegalStateException("TDLib session is not active"))
        return try {
            Result.success(block(td))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "TdLibManager"
        const val CLOSE_TIMEOUT_MS = 3_000L
    }
}
