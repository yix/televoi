package com.televoi.app.notification

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

data class ParsedVoiceNotification(
    val senderTitle: String?,
    val matchedText: String,
    val postTimeMillis: Long
)

/**
 * Pure input snapshot extracted from StatusBarNotification so parsing rules can be unit-tested on JVM.
 */
data class NotificationSnapshot(
    val packageName: String,
    val isGroupSummary: Boolean,
    val postTimeMillis: Long,
    val title: String?,
    val conversationTitle: String?,
    val text: String?,
    val bigText: String?,
    val messagingStyleLatestText: String?,
    val messagingStyleLatestSender: String?,
    val messagingStyleConversationTitle: String?
)

object NotificationParser {

    val TELEGRAM_PACKAGES: Set<String> = setOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram"
    )

    fun isSupportedPackage(packageName: String?): Boolean =
        packageName != null && packageName in TELEGRAM_PACKAGES

    fun extractSnapshot(sbn: StatusBarNotification): NotificationSnapshot {
        val notification = sbn.notification
        val extras = notification.extras
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

        val messagingStyle = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(notification)
        val latestMessage = messagingStyle?.messages?.lastOrNull()

        return NotificationSnapshot(
            packageName = sbn.packageName,
            isGroupSummary = isGroupSummary,
            postTimeMillis = sbn.postTime,
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            conversationTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            messagingStyleLatestText = latestMessage?.text?.toString(),
            messagingStyleLatestSender = latestMessage?.person?.name?.toString(),
            messagingStyleConversationTitle = messagingStyle?.conversationTitle?.toString()
        )
    }

    fun parseVoiceNotification(
        snapshot: NotificationSnapshot,
        voiceKeywords: Set<String>
    ): ParsedVoiceNotification? {
        if (!isSupportedPackage(snapshot.packageName)) return null
        if (snapshot.isGroupSummary) return null

        val activeKeywords = voiceKeywords.map { it.trim() }.filter { it.isNotEmpty() }
        if (activeKeywords.isEmpty()) return null

        // When MessagingStyle is present, inspect ONLY the latest message so an older
        // voice note in the conversation history does not re-trigger on a subsequent text message.
        val candidateTexts: List<String> = if (!snapshot.messagingStyleLatestText.isNullOrBlank()) {
            listOf(snapshot.messagingStyleLatestText)
        } else {
            listOfNotNull(snapshot.text, snapshot.bigText).filter { it.isNotBlank() }
        }

        val matchedText = candidateTexts.firstOrNull { candidate ->
            activeKeywords.any { keyword -> candidate.contains(keyword, ignoreCase = true) }
        } ?: return null

        val senderTitle = listOf(
            snapshot.messagingStyleConversationTitle,
            snapshot.conversationTitle,
            snapshot.title,
            snapshot.messagingStyleLatestSender
        ).firstOrNull { !it.isNullOrBlank() }?.trim()

        return ParsedVoiceNotification(
            senderTitle = senderTitle,
            matchedText = matchedText,
            postTimeMillis = snapshot.postTimeMillis
        )
    }
}
