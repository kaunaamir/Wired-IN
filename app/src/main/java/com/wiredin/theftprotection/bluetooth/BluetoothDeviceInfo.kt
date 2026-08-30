package com.wiredin.theftprotection.bluetooth

/**
 * Snapshot of everything Android's public APIs let us know about a candidate/selected device.
 * Every field is nullable-safe; nothing here is fabricated. If a value can't legitimately be
 * obtained, the field is null and the UI must show an "unavailable" placeholder, never a fake one.
 */
data class BluetoothDeviceInfo(
    val address: String?,        // MAC, or null if the OS hides it on this API level
    val name: String?,           // device.name, may be null
    val alias: String?,          // device.alias (API 30+) - falls back to name upstream
    val bondState: BondState,
    val isConnected: Boolean,
    val supportsBle: Boolean,
    val classicProfileConnected: Boolean
)

enum class BondState { BONDED, BONDING, NONE, UNKNOWN }

/** Classification of filtered signal quality for display purposes ("Good", "Weak", etc). */
enum class SignalQuality { EXCELLENT, GOOD, FAIR, WEAK, VERY_WEAK, UNKNOWN }
