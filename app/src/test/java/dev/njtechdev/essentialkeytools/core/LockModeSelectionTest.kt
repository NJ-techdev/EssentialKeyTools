package dev.njtechdev.essentialkeytools.core

import dev.njtechdev.essentialkeytools.actions.KeyAction
import dev.njtechdev.essentialkeytools.core.KeyGesture
import dev.njtechdev.essentialkeytools.settings.GestureActionMap
import dev.njtechdev.essentialkeytools.settings.LockMode
import dev.njtechdev.essentialkeytools.settings.Preset
import org.junit.Assert.assertEquals
import org.junit.Test

private class FakeLockStateProvider(private val locked: Boolean) : LockStateProvider {
    override fun isDeviceLocked(): Boolean = locked
}

class LockModeSelectionTest {

    @Test
    fun currentMode_lockedDevice_givesLOCKED() {
        val provider = FakeLockStateProvider(locked = true)

        assertEquals(LockMode.LOCKED, provider.currentMode())
    }

    @Test
    fun currentMode_unlockedDevice_givesUNLOCKED() {
        val provider = FakeLockStateProvider(locked = false)

        assertEquals(LockMode.UNLOCKED, provider.currentMode())
    }

    @Test
    fun withOnePreset_theSameGestureActionDiffersByMode() {
        val preset = Preset(
            id = "default",
            name = "Default",
            locked = GestureActionMap.EMPTY.with(KeyGesture.SINGLE_PRESS, KeyAction.ToggleFlashlight),
            unlocked = GestureActionMap.EMPTY.with(KeyGesture.SINGLE_PRESS, KeyAction.TakeScreenshot)
        )

        val gesture = KeyGesture.SINGLE_PRESS
        assertEquals(KeyAction.ToggleFlashlight, preset.mapFor(LockMode.LOCKED).actionFor(gesture))
        assertEquals(KeyAction.TakeScreenshot, preset.mapFor(LockMode.UNLOCKED).actionFor(gesture))
    }
}
