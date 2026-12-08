package com.televoi.app.tdlib

data class VoiceMessageCandidate(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val chatTitle: String,
    val dateSeconds: Int,
    val durationSeconds: Int,
    val isOutgoing: Boolean,
    val isMuted: Boolean
)
