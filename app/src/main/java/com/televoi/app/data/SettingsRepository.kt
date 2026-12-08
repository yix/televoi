package com.televoi.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.televoi.app.bluetooth.TargetBluetoothDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

private val Context.televoiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "televoi_settings"
)

class SettingsRepository(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val dataStore = context.applicationContext.televoiDataStore

    val settingsFlow: StateFlow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            val targetDevices = parseTargetDevices(prefs)
            AppSettings(
                apiIdOverride = prefs[KEY_API_ID] ?: 0,
                apiHashOverride = prefs[KEY_API_HASH] ?: "",
                targetBluetoothDevices = targetDevices,
                voiceKeywords = prefs[KEY_VOICE_KEYWORDS]?.takeIf { it.isNotEmpty() }
                    ?: AppSettings.DEFAULT_VOICE_KEYWORDS,
                idleTimeoutSeconds = (prefs[KEY_IDLE_TIMEOUT_SECONDS]
                    ?: AppSettings.DEFAULT_IDLE_TIMEOUT_SECONDS)
                    .coerceIn(AppSettings.MIN_IDLE_TIMEOUT_SECONDS, AppSettings.MAX_IDLE_TIMEOUT_SECONDS),
                serviceEnabled = prefs[KEY_SERVICE_ENABLED] ?: false,
                markAsReadAfterListened = prefs[KEY_MARK_AS_READ] ?: false
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = AppSettings()
        )

    val currentSettings: AppSettings
        get() = settingsFlow.value

    suspend fun setApiCredentials(apiId: Int, apiHash: String) {
        dataStore.edit { prefs ->
            if (apiId > 0) {
                prefs[KEY_API_ID] = apiId
            } else {
                prefs.remove(KEY_API_ID)
            }
            val trimmedHash = apiHash.trim()
            if (trimmedHash.isNotEmpty()) {
                prefs[KEY_API_HASH] = trimmedHash
            } else {
                prefs.remove(KEY_API_HASH)
            }
        }
    }

    suspend fun toggleTargetBluetoothDevice(device: TargetBluetoothDevice) {
        dataStore.edit { prefs ->
            val current = parseTargetDevices(prefs).toMutableList()
            val existingIndex = current.indexOfFirst { it.storageKey == device.storageKey }
            if (existingIndex >= 0) {
                current.removeAt(existingIndex)
            } else {
                current.add(device)
            }
            writeTargetDevices(prefs, current)
        }
    }

    suspend fun removeTargetBluetoothDevice(device: TargetBluetoothDevice) {
        dataStore.edit { prefs ->
            val updated = parseTargetDevices(prefs)
                .filterNot { it.storageKey == device.storageKey }
            writeTargetDevices(prefs, updated)
        }
    }

    suspend fun clearTargetBluetoothDevices() {
        dataStore.edit { prefs ->
            writeTargetDevices(prefs, emptyList())
        }
    }

    suspend fun setVoiceKeywords(keywords: Set<String>) {
        val cleaned = keywords.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs[KEY_VOICE_KEYWORDS] = AppSettings.DEFAULT_VOICE_KEYWORDS
            } else {
                prefs[KEY_VOICE_KEYWORDS] = cleaned
            }
        }
    }

    suspend fun setIdleTimeoutSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            AppSettings.MIN_IDLE_TIMEOUT_SECONDS,
            AppSettings.MAX_IDLE_TIMEOUT_SECONDS
        )
        dataStore.edit { prefs ->
            prefs[KEY_IDLE_TIMEOUT_SECONDS] = clamped
        }
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SERVICE_ENABLED] = enabled
        }
    }

    suspend fun setMarkAsReadAfterListened(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_MARK_AS_READ] = enabled
        }
    }

    private fun parseTargetDevices(prefs: Preferences): Set<TargetBluetoothDevice> {
        val storedSet = prefs[KEY_TARGET_BT_DEVICES]
        if (storedSet != null) {
            return storedSet.mapNotNull { TargetBluetoothDevice.decode(it) }.toSet()
        }
        // Backward-compatible migration from single-device preferences
        val legacyAddress = prefs[KEY_LEGACY_TARGET_BT_ADDRESS]?.trim().orEmpty()
        val legacyName = prefs[KEY_LEGACY_TARGET_BT_NAME]?.trim().orEmpty()
        return if (legacyAddress.isNotEmpty() || legacyName.isNotEmpty()) {
            setOf(TargetBluetoothDevice(address = legacyAddress, name = legacyName))
        } else {
            emptySet()
        }
    }

    private fun writeTargetDevices(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        devices: Collection<TargetBluetoothDevice>
    ) {
        prefs[KEY_TARGET_BT_DEVICES] = devices.map { it.encode() }.toSet()
        prefs.remove(KEY_LEGACY_TARGET_BT_ADDRESS)
        prefs.remove(KEY_LEGACY_TARGET_BT_NAME)
    }

    private companion object {
        val KEY_API_ID = intPreferencesKey("api_id")
        val KEY_API_HASH = stringPreferencesKey("api_hash")
        val KEY_TARGET_BT_DEVICES = stringSetPreferencesKey("target_bt_devices")
        val KEY_LEGACY_TARGET_BT_ADDRESS = stringPreferencesKey("target_bt_address")
        val KEY_LEGACY_TARGET_BT_NAME = stringPreferencesKey("target_bt_name")
        val KEY_VOICE_KEYWORDS = stringSetPreferencesKey("voice_keywords")
        val KEY_IDLE_TIMEOUT_SECONDS = intPreferencesKey("idle_timeout_seconds")
        val KEY_SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        val KEY_MARK_AS_READ = booleanPreferencesKey("mark_as_read_after_listened")
    }
}
