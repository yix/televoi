package com.televoi.app.bluetooth

data class TargetBluetoothDevice(
    val address: String,
    val name: String
) {
    /**
     * Stable identifier used to deduplicate and toggle devices even when BLE addresses are absent.
     */
    val storageKey: String
        get() {
            val normalizedAddress = address.trim()
            return if (normalizedAddress.isNotEmpty()) {
                normalizedAddress.uppercase()
            } else {
                "NAME:${name.trim().lowercase()}"
            }
        }

    fun displayName(): String = name.trim().ifEmpty { address.trim() }

    fun matches(otherAddress: String?, otherName: String?): Boolean {
        val targetAddr = address.trim().takeIf { it.isNotEmpty() }
        val targetNm = name.trim().takeIf { it.isNotEmpty() }
        val candidateAddr = otherAddress?.trim()?.takeIf { it.isNotEmpty() }
        val candidateNm = otherName?.trim()?.takeIf { it.isNotEmpty() }

        val addressMatch = targetAddr != null &&
            candidateAddr != null &&
            candidateAddr.equals(targetAddr, ignoreCase = true)

        val nameMatch = targetNm != null &&
            candidateNm != null &&
            candidateNm.equals(targetNm, ignoreCase = true)

        return addressMatch || nameMatch
    }

    fun encode(): String = "${address.trim()}|${name.trim()}"

    companion object {
        fun decode(encoded: String): TargetBluetoothDevice? {
            val sep = encoded.indexOf('|')
            if (sep < 0) {
                val trimmed = encoded.trim()
                if (trimmed.isEmpty()) return null
                return TargetBluetoothDevice(address = trimmed, name = trimmed)
            }
            val addr = encoded.substring(0, sep).trim()
            val nm = encoded.substring(sep + 1).trim()
            if (addr.isEmpty() && nm.isEmpty()) return null
            return TargetBluetoothDevice(address = addr, name = nm)
        }
    }
}

data class BluetoothDeviceItem(
    val address: String,
    val name: String,
    val isConnectedAudioOutput: Boolean
) {
    fun toTarget(): TargetBluetoothDevice = TargetBluetoothDevice(
        address = address.trim(),
        name = name.trim()
    )
}

/**
 * Pure snapshot of an Android AudioDeviceInfo so matching logic is unit-testable on the JVM.
 */
data class AudioOutputSnapshot(
    val type: Int,
    val address: String?,
    val productName: String?
)
