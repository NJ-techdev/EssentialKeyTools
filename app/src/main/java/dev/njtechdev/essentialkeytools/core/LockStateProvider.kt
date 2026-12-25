package dev.njtechdev.essentialkeytools.core

import dev.njtechdev.essentialkeytools.settings.LockMode

fun interface LockStateProvider {
    fun isDeviceLocked(): Boolean
}

fun LockStateProvider.currentMode(): LockMode =
    if (isDeviceLocked()) LockMode.LOCKED else LockMode.UNLOCKED
