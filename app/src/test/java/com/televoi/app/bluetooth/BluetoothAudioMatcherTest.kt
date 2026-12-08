package com.televoi.app.bluetooth

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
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
                targets = listOf(
                    TargetBluetoothDevice(address = "AA:BB:CC:DD:EE:FF", name = "Other Name")
                )
            )
        )
    }

    @Test
    fun `matches when any of multiple selected target devices is connected`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                address = "DE:AD:BE:EF:00:02",
                productName = "Car Audio"
            )
        )
        val targets = setOf(
            TargetBluetoothDevice(address = "AA:BB:CC:DD:EE:FF", name = "WH-1000XM5"),
            TargetBluetoothDevice(address = "DE:AD:BE:EF:00:02", name = "Car Audio"),
            TargetBluetoothDevice(address = "", name = "Pixel Buds Pro")
        )

        assertTrue(BluetoothAudioMatcher.isTargetConnected(outputs, targets))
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
                targets = listOf(
                    TargetBluetoothDevice(address = "11:22:33:44:55:66", name = "pixel buds pro")
                )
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
                targets = listOf(
                    TargetBluetoothDevice(address = "DE:AD:BE:EF:00:01", name = "Car Handsfree")
                )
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
                targets = listOf(
                    TargetBluetoothDevice(address = "AA:BB:CC:DD:EE:FF", name = "WH-1000XM5")
                )
            )
        )
    }

    @Test
    fun `returns false when no target devices are configured`() {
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
                targets = emptySet()
            )
        )
    }

    @Test
    fun `returns false when multiple targets are configured but a different Bluetooth device is connected`() {
        val outputs = listOf(
            AudioOutputSnapshot(
                type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                address = "99:88:77:66:55:44",
                productName = "Kitchen Speaker"
            )
        )
        val targets = setOf(
            TargetBluetoothDevice(address = "AA:BB:CC:DD:EE:FF", name = "WH-1000XM5"),
            TargetBluetoothDevice(address = "DE:AD:BE:EF:00:02", name = "Car Audio")
        )

        assertFalse(BluetoothAudioMatcher.isTargetConnected(outputs, targets))
    }

    @Test
    fun `encodes and decodes TargetBluetoothDevice losslessly including pipes in name`() {
        val original = TargetBluetoothDevice(
            address = "AA:BB:CC:DD:EE:FF",
            name = "Sony | WH-1000XM5"
        )
        val decoded = TargetBluetoothDevice.decode(original.encode())
        assertEquals(original, decoded)

        val nameOnly = TargetBluetoothDevice(address = "", name = "Pixel Buds Pro")
        assertEquals(nameOnly, TargetBluetoothDevice.decode(nameOnly.encode()))
    }
}
