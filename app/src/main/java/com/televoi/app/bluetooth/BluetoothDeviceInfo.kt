package com.televoi.app.bluetooth

data class BluetoothDeviceItem(
    val address: String,
    val name: String,
    val isConnectedAudioOutput: Boolean
)

/**
 * Pure snapshot of an Android AudioDeviceInfo so matching logic is unit-testable on the JVM.
 */
data class AudioOutputSnapshot(
    val type: Int,
    val address: String?,
    val productName: String?
)
