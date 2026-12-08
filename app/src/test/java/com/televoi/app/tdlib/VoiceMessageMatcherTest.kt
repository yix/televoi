package com.televoi.app.tdlib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMessageMatcherTest {

    private val now = 1_700_000_100L

    private fun candidate(
        id: Long,
        chatId: Long = id * 10,
        title: String = "Alice",
        date: Int = (now - 5).toInt(),
        isOutgoing: Boolean = false,
        isMuted: Boolean = false,
        fileId: Int = id.toInt()
    ) = VoiceMessageCandidate(
        chatId = chatId,
        messageId = id,
        fileId = fileId,
        chatTitle = title,
        dateSeconds = date,
        durationSeconds = 12,
        isOutgoing = isOutgoing,
        isMuted = isMuted
    )

    @Test
    fun `filters out outgoing, muted, already played, and stale messages`() {
        val candidates = listOf(
            candidate(id = 1, isOutgoing = true),
            candidate(id = 2, isMuted = true),
            candidate(id = 3),
            candidate(id = 4, date = (now - 61).toInt()),
            candidate(id = 5, date = (now - 10).toInt())
        )

        val result = VoiceMessageMatcher.filterAndRank(
            candidates = candidates,
            playedMessageIds = setOf(3L),
            senderTitle = "Alice",
            nowEpochSeconds = now
        )

        assertEquals(listOf(5L), result.map { it.messageId })
    }

    @Test
    fun `ranks exact senderTitle match ahead of partial match and unrelated newer message`() {
        val candidates = listOf(
            candidate(id = 1, title = "Charlie", date = (now - 1).toInt()),
            candidate(id = 2, title = "Alice Smith", date = (now - 2).toInt()),
            candidate(id = 3, title = "Alice", date = (now - 8).toInt())
        )

        val result = VoiceMessageMatcher.filterAndRank(
            candidates = candidates,
            playedMessageIds = emptySet(),
            senderTitle = "Alice",
            nowEpochSeconds = now
        )

        assertEquals(listOf(3L, 2L, 1L), result.map { it.messageId })
    }

    @Test
    fun `returns empty list when all messages are already played`() {
        val candidates = listOf(candidate(id = 10), candidate(id = 11))

        val result = VoiceMessageMatcher.filterAndRank(
            candidates = candidates,
            playedMessageIds = setOf(10L, 11L),
            senderTitle = "Alice",
            nowEpochSeconds = now
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun `allows slight positive clock skew up to 10 seconds`() {
        val candidates = listOf(
            candidate(id = 20, date = (now + 5).toInt()),
            candidate(id = 21, date = (now + 30).toInt())
        )

        val result = VoiceMessageMatcher.filterAndRank(
            candidates = candidates,
            playedMessageIds = emptySet(),
            senderTitle = null,
            nowEpochSeconds = now
        )

        assertEquals(listOf(20L), result.map { it.messageId })
    }
}
