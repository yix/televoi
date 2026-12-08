package com.televoi.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndDevices()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val colorScheme = if (darkTheme) {
                dynamicDarkColorScheme(this)
            } else {
                dynamicLightColorScheme(this)
            }
            MaterialTheme(colorScheme = colorScheme) {
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val permissions by viewModel.permissions.collectAsStateWithLifecycle()
                val authState by viewModel.authState.collectAsStateWithLifecycle()
                val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
                val authError by viewModel.authError.collectAsStateWithLifecycle()
                val bluetoothDevices by viewModel.bluetoothDevices.collectAsStateWithLifecycle()

                MainScreen(
                    settings = settings,
                    permissions = permissions,
                    authState = authState,
                    authBusy = authBusy,
                    authError = authError,
                    bluetoothDevices = bluetoothDevices,
                    onOpenNotificationListenerSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onRequestBluetoothConnect = {
                        permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    },
                    onRequestPostNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onRequestBatteryExemption = {
                        requestBatteryOptimizationExemption()
                    },
                    onConnectTdLib = viewModel::acquireUiTdSession,
                    onSaveApiCredentials = viewModel::saveApiCredentials,
                    onSubmitPhoneNumber = viewModel::submitPhoneNumber,
                    onSubmitAuthCode = viewModel::submitAuthCode,
                    onSubmitPassword = viewModel::submitPassword,
                    onLogOut = viewModel::logOut,
                    onRefreshBluetoothDevices = viewModel::refreshBluetoothDevices,
                    onToggleBluetoothDevice = viewModel::toggleBluetoothDevice,
                    onRemoveTargetBluetoothDevice = viewModel::removeTargetBluetoothDevice,
                    onClearBluetoothDevices = viewModel::clearBluetoothDevices,
                    onToggleServiceEnabled = viewModel::setServiceEnabled,
                    onToggleMarkAsRead = viewModel::setMarkAsReadAfterListened,
                    onIdleTimeoutChanged = viewModel::setIdleTimeoutSeconds,
                    onAddKeyword = viewModel::addVoiceKeyword,
                    onRemoveKeyword = viewModel::removeVoiceKeyword,
                    onResetKeywords = viewModel::resetVoiceKeywords
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onUiStarted()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionsAndDevices()
    }

    override fun onStop() {
        viewModel.onUiStopped()
        super.onStop()
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryOptimizationExemption() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}
