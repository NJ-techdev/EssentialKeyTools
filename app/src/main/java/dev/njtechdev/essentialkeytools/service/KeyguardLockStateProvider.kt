package dev.njtechdev.essentialkeytools.service

import android.content.Context
import android.app.KeyguardManager
import dev.njtechdev.essentialkeytools.core.LockStateProvider

class KeyguardLockStateProvider(context: Context) : LockStateProvider {
    private val keyguardManager: KeyguardManager? =
        runCatching { context.getSystemService(KeyguardManager::class.java) }.getOrNull()

    override fun isDeviceLocked(): Boolean =
        runCatching { keyguardManager?.isKeyguardLocked }.getOrNull() ?: true // fail closed -> Locked mode
}
