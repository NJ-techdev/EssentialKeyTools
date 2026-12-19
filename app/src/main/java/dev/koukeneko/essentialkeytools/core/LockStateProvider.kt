package dev.koukeneko.essentialkeytools.core

import dev.koukeneko.essentialkeytools.settings.LockMode

fun interface LockStateProvider {
    fun isDeviceLocked(): Boolean
}

fun LockStateProvider.currentMode(): LockMode =
    if (isDeviceLocked()) LockMode.LOCKED else LockMode.UNLOCKED
