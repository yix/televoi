package com.televoi.app.data

import com.televoi.app.BuildConfig
import com.televoi.app.bluetooth.TargetBluetoothDevice

data class AppSettings(
    val apiIdOverride: Int = 0,
    val apiHashOverride: String = "",
    val targetBluetoothDevices: Set<TargetBluetoothDevice> = emptySet(),
    val voiceKeywords: Set<String> = DEFAULT_VOICE_KEYWORDS,
    val idleTimeoutSeconds: Int = DEFAULT_IDLE_TIMEOUT_SECONDS,
    val serviceEnabled: Boolean = false,
    val markAsReadAfterListened: Boolean = false
) {
    val effectiveApiId: Int
        get() = if (apiIdOverride > 0) apiIdOverride else BuildConfig.TELEGRAM_API_ID

    val effectiveApiHash: String
        get() = apiHashOverride.ifBlank { BuildConfig.TELEGRAM_API_HASH }

    val hasValidCredentials: Boolean
        get() = effectiveApiId > 0 && effectiveApiHash.isNotBlank()

    val hasBuildConfigCredentials: Boolean
        get() = BuildConfig.TELEGRAM_API_ID > 0 && BuildConfig.TELEGRAM_API_HASH.isNotBlank()

    companion object {
        val DEFAULT_VOICE_KEYWORDS: Set<String> = setOf(
            "Voice message",
            "Голосовое сообщение"
        )
        const val DEFAULT_IDLE_TIMEOUT_SECONDS: Int = 30
        const val MIN_IDLE_TIMEOUT_SECONDS: Int = 10
        const val MAX_IDLE_TIMEOUT_SECONDS: Int = 120
    }
}
