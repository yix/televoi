package com.televoi.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.televoi.app.bluetooth.BluetoothDeviceItem
import com.televoi.app.bluetooth.TargetBluetoothDevice
import com.televoi.app.data.AppSettings
import com.televoi.app.tdlib.TdAuthState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    settings: AppSettings,
    permissions: PermissionStatus,
    authState: TdAuthState,
    authBusy: Boolean,
    authError: String?,
    bluetoothDevices: List<BluetoothDeviceItem>,
    onOpenNotificationListenerSettings: () -> Unit,
    onRequestBluetoothConnect: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onConnectTdLib: () -> Unit,
    onSaveApiCredentials: (String, String) -> Unit,
    onSubmitPhoneNumber: (String) -> Unit,
    onSubmitAuthCode: (String) -> Unit,
    onSubmitPassword: (String) -> Unit,
    onLogOut: () -> Unit,
    onRefreshBluetoothDevices: () -> Unit,
    onToggleBluetoothDevice: (BluetoothDeviceItem) -> Unit,
    onRemoveTargetBluetoothDevice: (TargetBluetoothDevice) -> Unit,
    onClearBluetoothDevices: () -> Unit,
    onToggleServiceEnabled: (Boolean) -> Unit,
    onToggleMarkAsRead: (Boolean) -> Unit,
    onIdleTimeoutChanged: (Int) -> Unit,
    onAddKeyword: (String) -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onResetKeywords: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Televoi", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Wake-on-Notification Telegram Voice Player",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PermissionsCard(
                permissions = permissions,
                onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                onRequestBluetoothConnect = onRequestBluetoothConnect,
                onRequestPostNotifications = onRequestPostNotifications,
                onRequestBatteryExemption = onRequestBatteryExemption
            )

            TelegramAuthCard(
                settings = settings,
                authState = authState,
                authBusy = authBusy,
                authError = authError,
                onConnectTdLib = onConnectTdLib,
                onSaveApiCredentials = onSaveApiCredentials,
                onSubmitPhoneNumber = onSubmitPhoneNumber,
                onSubmitAuthCode = onSubmitAuthCode,
                onSubmitPassword = onSubmitPassword,
                onLogOut = onLogOut
            )

            BluetoothTargetCard(
                settings = settings,
                devices = bluetoothDevices,
                btPermissionGranted = permissions.bluetoothConnectGranted,
                onRefresh = onRefreshBluetoothDevices,
                onToggle = onToggleBluetoothDevice,
                onRemoveTarget = onRemoveTargetBluetoothDevice,
                onClearAll = onClearBluetoothDevices
            )

            TriggerSettingsCard(
                settings = settings,
                onToggleServiceEnabled = onToggleServiceEnabled,
                onToggleMarkAsRead = onToggleMarkAsRead,
                onIdleTimeoutChanged = onIdleTimeoutChanged,
                onAddKeyword = onAddKeyword,
                onRemoveKeyword = onRemoveKeyword,
                onResetKeywords = onResetKeywords
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PermissionsCard(
    permissions: PermissionStatus,
    onOpenNotificationListenerSettings: () -> Unit,
    onRequestBluetoothConnect: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBatteryExemption: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Permissions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            PermissionRow(
                label = "Notification Access",
                subtitle = "Detects incoming Telegram voice notes",
                granted = permissions.notificationListenerGranted,
                actionLabel = "Grant",
                onClick = onOpenNotificationListenerSettings
            )
            PermissionRow(
                label = "Bluetooth Connect",
                subtitle = "Identifies paired & active audio devices",
                granted = permissions.bluetoothConnectGranted,
                actionLabel = "Allow",
                onClick = onRequestBluetoothConnect
            )
            PermissionRow(
                label = "Notifications",
                subtitle = "Shows playback status & Skip/Stop controls",
                granted = permissions.postNotificationsGranted,
                actionLabel = "Allow",
                onClick = onRequestPostNotifications
            )
            PermissionRow(
                label = "Battery Optimization Exemption",
                subtitle = "Required to start playback while screen is locked",
                granted = permissions.batteryOptimizationExempt,
                actionLabel = "Exempt",
                onClick = onRequestBatteryExemption
            )
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = if (granted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(onClick = onClick) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun TelegramAuthCard(
    settings: AppSettings,
    authState: TdAuthState,
    authBusy: Boolean,
    authError: String?,
    onConnectTdLib: () -> Unit,
    onSaveApiCredentials: (String, String) -> Unit,
    onSubmitPhoneNumber: (String) -> Unit,
    onSubmitAuthCode: (String) -> Unit,
    onSubmitPassword: (String) -> Unit,
    onLogOut: () -> Unit
) {
    var showCredentialsEditor by rememberSaveable { mutableStateOf(!settings.hasValidCredentials) }
    var apiIdInput by remember(settings.apiIdOverride) {
        mutableStateOf(if (settings.apiIdOverride > 0) settings.apiIdOverride.toString() else "")
    }
    var apiHashInput by remember(settings.apiHashOverride) {
        mutableStateOf(settings.apiHashOverride)
    }

    var phoneInput by rememberSaveable { mutableStateOf("") }
    var codeInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by rememberSaveable { mutableStateOf("") }

    val statusText = when (authState) {
        TdAuthState.Idle -> "Disconnected (zero-idle)"
        TdAuthState.Connecting -> "Connecting to Telegram…"
        TdAuthState.WaitingCredentials -> "API credentials required"
        TdAuthState.WaitingPhoneNumber -> "Logged Out — enter phone number"
        is TdAuthState.WaitingCode -> "Enter Telegram login code"
        is TdAuthState.WaitingPassword -> "Enter 2FA password"
        TdAuthState.Ready -> "Logged In"
        TdAuthState.LoggingOut -> "Logging out…"
        is TdAuthState.Error -> "Error: ${authState.message}"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Telegram Account",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (authState is TdAuthState.Ready) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                TextButton(onClick = { showCredentialsEditor = !showCredentialsEditor }) {
                    Text(if (showCredentialsEditor) "Hide API" else "API Keys")
                }
            }

            if (showCredentialsEditor) {
                val sourceHint = when {
                    settings.apiIdOverride > 0 && settings.apiHashOverride.isNotBlank() ->
                        "Using custom API credentials stored in Settings."
                    settings.hasBuildConfigCredentials ->
                        "Using BuildConfig defaults from local.properties. Enter values below to override."
                    else ->
                        "Enter Telegram api_id and api_hash from my.telegram.org (or set them in local.properties)."
                }
                Text(
                    text = sourceHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = apiIdInput,
                    onValueChange = { apiIdInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("API ID") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiHashInput,
                    onValueChange = { apiHashInput = it },
                    label = { Text("API Hash") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveApiCredentials(apiIdInput, apiHashInput)
                            showCredentialsEditor = false
                        }
                    ) {
                        Text("Save Credentials")
                    }
                    if (settings.apiIdOverride > 0 || settings.apiHashOverride.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                apiIdInput = ""
                                apiHashInput = ""
                                onSaveApiCredentials("", "")
                            }
                        ) {
                            Text("Use Defaults")
                        }
                    }
                }
                HorizontalDivider()
            }

            when (authState) {
                TdAuthState.Idle,
                TdAuthState.WaitingCredentials,
                is TdAuthState.Error -> {
                    Button(
                        onClick = onConnectTdLib,
                        enabled = !authBusy && settings.hasValidCredentials
                    ) {
                        Text("Connect / Check Login")
                    }
                }

                TdAuthState.Connecting,
                TdAuthState.LoggingOut -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(statusText, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                TdAuthState.WaitingPhoneNumber -> {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Phone Number (e.g. +15551234567)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSubmitPhoneNumber(phoneInput) },
                        enabled = !authBusy && phoneInput.isNotBlank()
                    ) {
                        Text("Send Auth Code")
                    }
                }

                is TdAuthState.WaitingCode -> {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text("Verification Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSubmitAuthCode(codeInput)
                            codeInput = ""
                        },
                        enabled = !authBusy && codeInput.isNotBlank()
                    ) {
                        Text("Verify Code")
                    }
                }

                is TdAuthState.WaitingPassword -> {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = {
                            val hint = authState.passwordHint?.takeIf { it.isNotBlank() }
                            Text(if (hint != null) "2FA Password (hint: $hint)" else "2FA Password")
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSubmitPassword(passwordInput)
                            passwordInput = ""
                        },
                        enabled = !authBusy && passwordInput.isNotBlank()
                    ) {
                        Text("Unlock Account")
                    }
                }

                TdAuthState.Ready -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Session disconnects automatically when app is closed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onLogOut, enabled = !authBusy) {
                            Text("Log Out")
                        }
                    }
                }
            }

            if (!authError.isNullOrBlank()) {
                Text(
                    text = authError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BluetoothTargetCard(
    settings: AppSettings,
    devices: List<BluetoothDeviceItem>,
    btPermissionGranted: Boolean,
    onRefresh: () -> Unit,
    onToggle: (BluetoothDeviceItem) -> Unit,
    onRemoveTarget: (TargetBluetoothDevice) -> Unit,
    onClearAll: () -> Unit
) {
    val selectedKeys = remember(settings.targetBluetoothDevices) {
        settings.targetBluetoothDevices.map { it.storageKey }.toSet()
    }
    val availableKeys = remember(devices) {
        devices.map { it.toTarget().storageKey }.toSet()
    }
    val missingSelected = remember(settings.targetBluetoothDevices, availableKeys) {
        settings.targetBluetoothDevices
            .filter { it.storageKey !in availableKeys }
            .sortedBy { it.displayName().lowercase() }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bluetooth Trigger Devices",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val selectedSummary = if (settings.targetBluetoothDevices.isEmpty()) {
                        "None selected"
                    } else {
                        val names = settings.targetBluetoothDevices
                            .map { it.displayName() }
                            .sortedBy { it.lowercase() }
                            .joinToString(", ")
                        "Selected (${settings.targetBluetoothDevices.size}): $names"
                    }
                    Text(
                        text = selectedSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    if (settings.targetBluetoothDevices.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text("Clear")
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Bluetooth devices")
                    }
                }
            }

            if (missingSelected.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    missingSelected.forEach { saved ->
                        InputChip(
                            selected = true,
                            onClick = { onRemoveTarget(saved) },
                            label = { Text(saved.displayName()) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove ${saved.displayName()}",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }

            if (!btPermissionGranted) {
                Text(
                    text = "Grant Bluetooth Connect permission to list paired devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (devices.isEmpty()) {
                Text(
                    text = "No paired or connected Bluetooth audio devices found.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                devices.forEach { device ->
                    val isSelected = device.toTarget().storageKey in selectedKeys

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(device) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggle(device) }
                        )
                        Icon(
                            imageVector = if (device.isConnectedAudioOutput) {
                                Icons.Default.BluetoothConnected
                            } else {
                                Icons.Default.Bluetooth
                            },
                            contentDescription = null,
                            tint = if (device.isConnectedAudioOutput) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            val detail = buildString {
                                if (device.isConnectedAudioOutput) append("Connected")
                                else append("Paired")
                                if (device.address.isNotBlank()) {
                                    append(" • ")
                                    append(device.address)
                                }
                            }
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TriggerSettingsCard(
    settings: AppSettings,
    onToggleServiceEnabled: (Boolean) -> Unit,
    onToggleMarkAsRead: (Boolean) -> Unit,
    onIdleTimeoutChanged: (Int) -> Unit,
    onAddKeyword: (String) -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onResetKeywords: () -> Unit
) {
    var newKeyword by rememberSaveable { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Trigger & Playback Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Play Voice Messages", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Master switch for wake-on-notification playback",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.serviceEnabled,
                    onCheckedChange = onToggleServiceEnabled
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mark as Read After Listened", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Also clears unread badge & sends read receipt once playback finishes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.markAsReadAfterListened,
                    onCheckedChange = onToggleMarkAsRead
                )
            }

            HorizontalDivider()

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Idle Timeout", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${settings.idleTimeoutSeconds}s",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = settings.idleTimeoutSeconds.toFloat(),
                    onValueChange = { onIdleTimeoutChanged(it.roundToInt()) },
                    valueRange = AppSettings.MIN_IDLE_TIMEOUT_SECONDS.toFloat()..
                        AppSettings.MAX_IDLE_TIMEOUT_SECONDS.toFloat(),
                    steps = 10
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Voice Notification Keywords", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onResetKeywords) {
                    Text("Reset")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                settings.voiceKeywords.sorted().forEach { keyword ->
                    InputChip(
                        selected = false,
                        onClick = { onRemoveKeyword(keyword) },
                        label = { Text(keyword) },
                        trailingIcon = {
                            if (settings.voiceKeywords.size > 1) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove $keyword",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newKeyword,
                    onValueChange = { newKeyword = it },
                    label = { Text("Add keyword") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        onAddKeyword(newKeyword)
                        newKeyword = ""
                    },
                    enabled = newKeyword.isNotBlank()
                ) {
                    Text("Add")
                }
            }
        }
    }
}
