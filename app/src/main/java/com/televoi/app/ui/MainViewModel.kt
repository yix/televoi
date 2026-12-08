package com.televoi.app.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.televoi.app.TelevoiApp
import com.televoi.app.bluetooth.BluetoothAudioMatcher
import com.televoi.app.bluetooth.BluetoothDeviceItem
import com.televoi.app.data.AppSettings
import com.televoi.app.tdlib.TdAuthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PermissionStatus(
    val notificationListenerGranted: Boolean = false,
    val bluetoothConnectGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val batteryOptimizationExempt: Boolean = false
) {
    val allRequiredGranted: Boolean
        get() = notificationListenerGranted &&
            bluetoothConnectGranted &&
            postNotificationsGranted &&
            batteryOptimizationExempt
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TelevoiApp
    private val settingsRepository = app.settingsRepository
    private val tdLibManager = app.tdLibManager

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
    val authState: StateFlow<TdAuthState> = tdLibManager.authState

    private val _permissions = MutableStateFlow(PermissionStatus())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _bluetoothDevices = MutableStateFlow<List<BluetoothDeviceItem>>(emptyList())
    val bluetoothDevices: StateFlow<List<BluetoothDeviceItem>> = _bluetoothDevices.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private var uiLeaseHeld = false

    init {
        refreshPermissionsAndDevices()
    }

    fun onUiStarted() {
        refreshPermissionsAndDevices()
        if (settings.value.hasValidCredentials && !uiLeaseHeld) {
            acquireUiTdSession()
        }
    }

    fun onUiStopped() {
        // Keep the TDLib session alive while the user switches apps to copy their login code or 2FA password.
        val state = authState.value
        val midLogin = state is TdAuthState.WaitingCode || state is TdAuthState.WaitingPassword
        if (uiLeaseHeld && !midLogin) {
            releaseUiTdSession()
        }
    }

    override fun onCleared() {
        if (uiLeaseHeld) {
            uiLeaseHeld = false
            app.appScope.launch {
                tdLibManager.release(UI_LEASE_OWNER)
            }
        }
        super.onCleared()
    }

    fun refreshPermissionsAndDevices() {
        val context = getApplication<Application>()
        val notifListenerGranted = NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)

        val btConnectGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

        val postNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val powerManager = context.getSystemService(PowerManager::class.java)
        val batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        _permissions.value = PermissionStatus(
            notificationListenerGranted = notifListenerGranted,
            bluetoothConnectGranted = btConnectGranted,
            postNotificationsGranted = postNotifGranted,
            batteryOptimizationExempt = batteryExempt
        )

        refreshBluetoothDevices()
    }

    fun refreshBluetoothDevices() {
        viewModelScope.launch {
            val devices = withContext(Dispatchers.IO) {
                BluetoothAudioMatcher.listAvailableBluetoothAudioDevices(getApplication())
            }
            _bluetoothDevices.value = devices
        }
    }

    fun acquireUiTdSession() {
        viewModelScope.launch {
            _authError.value = null
            if (!settings.value.hasValidCredentials) {
                _authError.value = "Set a valid Telegram api_id and api_hash first."
                return@launch
            }
            if (!uiLeaseHeld) {
                val acquired = tdLibManager.acquire(UI_LEASE_OWNER)
                uiLeaseHeld = acquired
                if (!acquired) {
                    _authError.value = "Unable to initialize TDLib session."
                }
            }
        }
    }

    private fun releaseUiTdSession() {
        uiLeaseHeld = false
        app.appScope.launch {
            tdLibManager.release(UI_LEASE_OWNER)
        }
    }

    fun saveApiCredentials(apiIdText: String, apiHashText: String) {
        viewModelScope.launch {
            val parsedId = apiIdText.trim().toIntOrNull() ?: 0
            settingsRepository.setApiCredentials(parsedId, apiHashText.trim())
            _authError.value = null
            if (uiLeaseHeld) {
                tdLibManager.release(UI_LEASE_OWNER)
                uiLeaseHeld = false
            }
            if (settings.value.hasValidCredentials) {
                acquireUiTdSession()
            }
        }
    }

    fun submitPhoneNumber(phone: String) {
        runAuthAction { tdLibManager.submitPhoneNumber(phone.trim()) }
    }

    fun submitAuthCode(code: String) {
        runAuthAction { tdLibManager.submitAuthCode(code.trim()) }
    }

    fun submitPassword(password: String) {
        runAuthAction { tdLibManager.submitPassword(password) }
    }

    fun logOut() {
        runAuthAction { tdLibManager.logOut() }
    }

    private fun runAuthAction(action: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            val result = action()
            result.onFailure { err ->
                _authError.value = err.message ?: "Telegram request failed"
            }
            _authBusy.value = false
        }
    }

    fun toggleBluetoothDevice(device: BluetoothDeviceItem) {
        viewModelScope.launch {
            settingsRepository.toggleTargetBluetoothDevice(device.toTarget())
        }
    }

    fun removeTargetBluetoothDevice(device: com.televoi.app.bluetooth.TargetBluetoothDevice) {
        viewModelScope.launch {
            settingsRepository.removeTargetBluetoothDevice(device)
        }
    }

    fun clearBluetoothDevices() {
        viewModelScope.launch {
            settingsRepository.clearTargetBluetoothDevices()
        }
    }

    fun setServiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setServiceEnabled(enabled)
        }
    }

    fun setMarkAsReadAfterListened(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setMarkAsReadAfterListened(enabled)
        }
    }

    fun setIdleTimeoutSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setIdleTimeoutSeconds(seconds)
        }
    }

    fun addVoiceKeyword(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            settingsRepository.setVoiceKeywords(settings.value.voiceKeywords + trimmed)
        }
    }

    fun removeVoiceKeyword(keyword: String) {
        viewModelScope.launch {
            val updated = settings.value.voiceKeywords - keyword
            if (updated.isNotEmpty()) {
                settingsRepository.setVoiceKeywords(updated)
            }
        }
    }

    fun resetVoiceKeywords() {
        viewModelScope.launch {
            settingsRepository.setVoiceKeywords(AppSettings.DEFAULT_VOICE_KEYWORDS)
        }
    }

    fun clearAuthError() {
        _authError.update { null }
    }

    private companion object {
        const val UI_LEASE_OWNER = "MainUi"
    }
}
