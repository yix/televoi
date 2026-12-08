package com.televoi.app.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.core.content.ContextCompat

object BluetoothAudioMatcher {

    val SUPPORTED_BT_AUDIO_TYPES: Set<Int> = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO
    )

    fun isTargetConnected(
        outputs: List<AudioOutputSnapshot>,
        targetAddress: String?,
        targetName: String?
    ): Boolean {
        val normalizedTargetAddress = targetAddress?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedTargetName = targetName?.trim()?.takeIf { it.isNotEmpty() }
        if (normalizedTargetAddress == null && normalizedTargetName == null) {
            return false
        }

        return outputs.any { device ->
            if (device.type !in SUPPORTED_BT_AUDIO_TYPES) {
                return@any false
            }
            val deviceAddress = device.address?.trim()?.takeIf { it.isNotEmpty() }
            val deviceName = device.productName?.trim()?.takeIf { it.isNotEmpty() }

            val addressMatch = normalizedTargetAddress != null &&
                deviceAddress != null &&
                deviceAddress.equals(normalizedTargetAddress, ignoreCase = true)

            val nameMatch = normalizedTargetName != null &&
                deviceName != null &&
                deviceName.equals(normalizedTargetName, ignoreCase = true)

            // Match by hardware address first; if address is unavailable or randomized (e.g. BLE),
            // allow exact case-insensitive productName fallback.
            addressMatch || nameMatch
        }
    }

    fun isTargetBluetoothAudioActive(
        audioManager: AudioManager,
        targetAddress: String?,
        targetName: String?
    ): Boolean {
        val snapshots = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { info ->
            AudioOutputSnapshot(
                type = info.type,
                address = info.address,
                productName = info.productName?.toString()
            )
        }
        return isTargetConnected(snapshots, targetAddress, targetName)
    }

    @SuppressLint("MissingPermission")
    fun listAvailableBluetoothAudioDevices(context: Context): List<BluetoothDeviceItem> {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val bluetoothManager = context.getSystemService(BluetoothManager::class.java)

        val connectedOutputs = audioManager
            ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.filter { it.type in SUPPORTED_BT_AUDIO_TYPES }
            .orEmpty()

        val resultByKey = LinkedHashMap<String, BluetoothDeviceItem>()

        for (output in connectedOutputs) {
            val address = output.address?.trim().orEmpty()
            val name = output.productName?.toString()?.trim().orEmpty()
                .ifEmpty { address.ifEmpty { "Bluetooth Audio" } }
            val key = address.ifEmpty { "name:${name.lowercase()}" }.uppercase()
            resultByKey[key] = BluetoothDeviceItem(
                address = address,
                name = name,
                isConnectedAudioOutput = true
            )
        }

        val hasBtConnect = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

        if (hasBtConnect) {
            val bonded = bluetoothManager?.adapter?.bondedDevices.orEmpty()
            for (device in bonded) {
                val majorClass = device.bluetoothClass?.majorDeviceClass
                val isAudioCapable = majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                    majorClass == BluetoothClass.Device.Major.WEARABLE ||
                    majorClass == BluetoothClass.Device.Major.UNCATEGORIZED
                if (!isAudioCapable) continue

                val address = device.address?.trim().orEmpty()
                val name = device.name?.trim().orEmpty().ifEmpty { address }
                val key = address.ifEmpty { "name:${name.lowercase()}" }.uppercase()

                val existing = resultByKey[key]
                if (existing != null) {
                    if (existing.name == existing.address && name.isNotBlank()) {
                        resultByKey[key] = existing.copy(name = name)
                    }
                } else {
                    resultByKey[key] = BluetoothDeviceItem(
                        address = address,
                        name = name,
                        isConnectedAudioOutput = false
                    )
                }
            }
        }

        return resultByKey.values.sortedWith(
            compareByDescending<BluetoothDeviceItem> { it.isConnectedAudioOutput }
                .thenBy { it.name.lowercase() }
        )
    }
}
