package com.televoi.app.notification

import com.televoi.app.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationParserTest {

    private val defaultKeywords = AppSettings.DEFAULT_VOICE_KEYWORDS

    @Test
    fun `matches standard English voice message notification`() {
        val snapshot = NotificationSnapshot(
            packageName = "org.telegram.messenger",
            isGroupSummary = false,
            postTimeMillis = 1_700_000_000_000L,
            title = "Alice",
            conversationTitle = null,
            text = "Voice message (0:14)",
            bigText = null,
            messagingStyleLatestText = null,
            messagingStyleLatestSender = null,
            messagingStyleConversationTitle = null
        )

        val result = NotificationParser.parseVoiceNotification(snapshot, defaultKeywords)

        assertNotNull(result)
        assertEquals("Alice", result?.senderTitle)
        assertEquals("Voice message (0:14)", result?.matchedText)
        assertEquals(1_700_000_000_000L, result?.postTimeMillis)
    }

    @Test
    fun `matches localized Russian voice message in Telegram X via bigText`() {
        val snapshot = NotificationSnapshot(
            packageName = "org.thunderdog.challegram",
            isGroupSummary = false,
            postTimeMillis = 1_700_000_001_000L,
            title = "Иван",
            conversationTitle = null,
            text = null,
            bigText = "Голосовое сообщение",
            messagingStyleLatestText = null,
            messagingStyleLatestSender = null,
            messagingStyleConversationTitle = null
        )

        val result = NotificationParser.parseVoiceNotification(snapshot, defaultKeywords)

        assertNotNull(result)
        assertEquals("Иван", result?.senderTitle)
    }

    @Test
    fun `matches MessagingStyle when latest message is a voice note`() {
        val snapshot = NotificationSnapshot(
            packageName = "org.telegram.messenger.web",
            isGroupSummary = false,
            postTimeMillis = 1_700_000_002_000L,
            title = "Team Chat",
            conversationTitle = "Team Chat",
            text = "Bob: Voice message",
            bigText = null,
            messagingStyleLatestText = "Voice message",
            messagingStyleLatestSender = "Bob",
            messagingStyleConversationTitle = "Team Chat"
        )

        val result = NotificationParser.parseVoiceNotification(snapshot, defaultKeywords)

        assertNotNull(result)
        assertEquals("Team Chat", result?.senderTitle)
    }

    @Test
    fun `does not re-trigger MessagingStyle when latest message is text even if bigText contains old voice message`() {
        val snapshot = NotificationSnapshot(
            packageName = "org.telegram.messenger",
            isGroupSummary = false,
            postTimeMillis = 1_700_000_003_000L,
            title = "Alice",
            conversationTitle = "Alice",
            text = "Voice message",
            bigText = "Voice message\nAlso see this link",
            messagingStyleLatestText = "Also see this link",
            messagingStyleLatestSender = "Alice",
            messagingStyleConversationTitle = "Alice"
        )

        val result = NotificationParser.parseVoiceNotification(snapshot, defaultKeywords)

        assertNull(result)
    }

    @Test
    fun `ignores group summary notifications`() {
        val snapshot = NotificationSnapshot(
            packageName = "org.telegram.messenger",
            isGroupSummary = true,
            postTimeMillis = 1_700_000_004_000L,
            title = "2 new messages",
            conversationTitle = null,
            text = "Voice message",
            bigText = null,
            messagingStyleLatestText = null,
            messagingStyleLatestSender = null,
            messagingStyleConversationTitle = null
        )

        assertNull(NotificationParser.parseVoiceNotification(snapshot, defaultKeywords))
    }

    @Test
    fun `ignores unsupported packages`() {
        val snapshot = NotificationSnapshot(
            packageName = "com.whatsapp",
            isGroupSummary = false,
            postTimeMillis = 1_700_000_005_000L,
            title = "Alice",
            conversationTitle = null,
            text = "Voice message",
            bigText = null,
            messagingStyleLatestText = null,
            messagingStyleLatestSender = null,
            messagingStyleConversationTitle = null
        )

        assertNull(NotificationParser.parseVoiceNotification(snapshot, defaultKeywords))
    }

    @Test
    fun `supports custom case-insensitive keywords`() {
        val snapshot = NotificationSnapshot(
            packageName = "org.telegram.messenger",
            isGroupSummary = false,
            postTimeMillis = 1_700_000_006_000L,
            title = "Pierre",
            conversationTitle = null,
            text = "Message vocal (0:08)",
            bigText = null,
            messagingStyleLatestText = null,
            messagingStyleLatestSender = null,
            messagingStyleConversationTitle = null
        )

        val result = NotificationParser.parseVoiceNotification(
            snapshot,
            setOf("message vocal")
        )

        assertNotNull(result)
        assertEquals("Pierre", result?.senderTitle)
    }
}
