package com.televoi.app.bluetooth

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothAudioMatcherTest {

    @Test
    fun `matches connected A2DP device by MAC address case-insensitively`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                address = "",
                productName = "Phone"
            ),
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                address = "aa:bb:cc:dd:ee:ff",
                productName = "WH-1000XM5"
            )
        )

        assertTrue(
            BluetoothAudioMatcher.isTargetConnected(
                outputs = outputs,
                targetAddress = "AA:BB:CC:DD:EE:FF",
                targetName = "Other Name"
            )
        )
    }

    @Test
    fun `falls back to productName when BLE headset address is empty or rotated`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BLE_HEADSET,
                address = "",
                productName = "Pixel Buds Pro"
            )
        )

        assertTrue(
            BluetoothAudioMatcher.isTargetConnected(
                outputs = outputs,
                targetAddress = "11:22:33:44:55:66",
                targetName = "pixel buds pro"
            )
        )
    }

    @Test
    fun `matches SCO Bluetooth device`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                address = "DE:AD:BE:EF:00:01",
                productName = "Car Handsfree"
            )
        )

        assertTrue(
            BluetoothAudioMatcher.isTargetConnected(
                outputs = outputs,
                targetAddress = "DE:AD:BE:EF:00:01",
                targetName = "Car Handsfree"
            )
        )
    }

    @Test
    fun `returns false for non-Bluetooth outputs even if name matches`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_WIRED_HEADSET,
                address = "AA:BB:CC:DD:EE:FF",
                productName = "WH-1000XM5"
            )
        )

        assertFalse(
            BluetoothAudioMatcher.isTargetConnected(
                outputs = outputs,
                targetAddress = "AA:BB:CC:DD:EE:FF",
                targetName = "WH-1000XM5"
            )
        )
    }

    @Test
    fun `returns false when no target device is configured`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                address = "AA:BB:CC:DD:EE:FF",
                productName = "WH-1000XM5"
            )
        )

        assertFalse(
            BluetoothAudioMatcher.isTargetConnected(
                outputs = outputs,
                targetAddress = null,
                targetName = null
            )
        )
    }

    @Test
    fun `returns false when a different Bluetooth device is connected`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                address = "99:88:77:66:55:44",
                productName = "Kitchen Speaker"
            )
        )

        assertFalse(
            BluetoothAudioMatcher.isTargetConnected(
                outputs = outputs,
                targetAddress = "AA:BB:CC:DD:EE:FF",
                targetName = "WH-1000XM5"
            )
        )
    }
}
