package com.wiredin.theftprotection.protection

enum class ProtectionState {
    IDLE,
    CALIBRATING,
    PROTECTED,
    POSSIBLE_SEPARATION,
    WARNING,
    SUSPICIOUS,
    ALARM,
    DISCONNECTED,
    UNSUPPORTED,
    ERROR
}

/** The "Bonded To Current Status" field shown in the info card - derived from ProtectionState. */
enum class BondedStatus { SAFE, SUSPICIOUS, UNKNOWN }

fun ProtectionState.toBondedStatus(): BondedStatus = when (this) {
    ProtectionState.PROTECTED, ProtectionState.POSSIBLE_SEPARATION -> BondedStatus.SAFE
    ProtectionState.WARNING, ProtectionState.SUSPICIOUS, ProtectionState.ALARM -> BondedStatus.SUSPICIOUS
    else -> BondedStatus.UNKNOWN
}
