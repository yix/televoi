package com.televoi.app.tdlib

object VoiceMessageMatcher {

    const val DEFAULT_MAX_AGE_SECONDS: Long = 60L

    /**
     * Filters and ranks voice message candidates against deduplication, freshness, mute,
     * outgoing direction, and senderTitle preference rules.
     */
    fun filterAndRank(
        candidates: List<VoiceMessageCandidate>,
        playedMessageIds: Set<Long>,
        senderTitle: String?,
        nowEpochSeconds: Long,
        maxAgeSeconds: Long = DEFAULT_MAX_AGE_SECONDS
    ): List<VoiceMessageCandidate> {
        val normalizedSender = senderTitle?.trim()?.takeIf { it.isNotEmpty() }

        val eligible = candidates.filter { msg ->
            if (msg.isOutgoing) return@filter false
            if (msg.isMuted) return@filter false
            if (msg.messageId in playedMessageIds) return@filter false
            if (msg.fileId <= 0) return@filter false
            val ageSeconds = nowEpochSeconds - msg.dateSeconds.toLong()
            ageSeconds in -10L..maxAgeSeconds
        }

        if (eligible.isEmpty()) return emptyList()

        return eligible.sortedWith(
            compareByDescending<VoiceMessageCandidate> { matchScore(it.chatTitle, normalizedSender) }
                .thenByDescending { it.dateSeconds }
                .thenByDescending { it.messageId }
        )
    }

    internal fun matchScore(chatTitle: String, senderTitle: String?): Int {
        if (senderTitle == null) return 0
        val normalizedChat = chatTitle.trim()
        if (normalizedChat.isEmpty()) return 0

        return when {
            normalizedChat.equals(senderTitle, ignoreCase = true) -> 3
            normalizedChat.contains(senderTitle, ignoreCase = true) ||
                senderTitle.contains(normalizedChat, ignoreCase = true) -> 2
            else -> 0
        }
    }
}
