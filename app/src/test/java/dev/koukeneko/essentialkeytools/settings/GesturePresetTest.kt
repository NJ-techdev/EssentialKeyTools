package dev.koukeneko.essentialkeytools.settings

import dev.koukeneko.essentialkeytools.actions.KeyAction
import dev.koukeneko.essentialkeytools.core.KeyGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturePresetTest {

    private fun singlePress(action: KeyAction) =
        GestureActionMap.EMPTY.with(KeyGesture.SINGLE_PRESS, action)

    @Test
    fun mapFor_locked_returnsLockedMap() {
        val preset = Preset(
            id = "p1",
            name = "Work",
            locked = singlePress(KeyAction.ToggleFlashlight),
            unlocked = singlePress(KeyAction.LockScreen)
        )

        assertEquals(KeyAction.ToggleFlashlight, preset.mapFor(LockMode.LOCKED).actionFor(KeyGesture.SINGLE_PRESS))
        assertEquals(KeyAction.LockScreen, preset.mapFor(LockMode.UNLOCKED).actionFor(KeyGesture.SINGLE_PRESS))
    }

    @Test
    fun mapFor_unlocked_returnsUnlockedMap() {
        val preset = Preset(
            id = "p1",
            name = "Work",
            locked = singlePress(KeyAction.ToggleFlashlight),
            unlocked = singlePress(KeyAction.LockScreen)
        )

        assertEquals(KeyAction.ToggleFlashlight, preset.mapFor(LockMode.LOCKED).actionFor(KeyGesture.SINGLE_PRESS))
        assertEquals(KeyAction.LockScreen, preset.mapFor(LockMode.UNLOCKED).actionFor(KeyGesture.SINGLE_PRESS))
    }

    @Test
    fun withMap_updatesOnlyTheChosenMode() {
        val preset = Preset(id = "p1", name = "Work")
        val lockedMap = singlePress(KeyAction.LockScreen)
        val unlockedMap = singlePress(KeyAction.RingerCycle)

        val withLocked = preset.withMap(LockMode.LOCKED, lockedMap)
        assertEquals(lockedMap, withLocked.locked)
        assertEquals(preset.unlocked, withLocked.unlocked)

        val withUnlocked = withLocked.withMap(LockMode.UNLOCKED, unlockedMap)
        assertEquals(unlockedMap, withUnlocked.unlocked)
        assertEquals(lockedMap, withUnlocked.locked)
    }

    @Test
    fun activeGestures_isUnionOfBothModes() {
        val preset = Preset(
            id = "p1",
            name = "Work",
            locked = singlePress(KeyAction.ToggleFlashlight),
            unlocked = GestureActionMap.EMPTY.with(KeyGesture.LONG_PRESS, KeyAction.OpenCamera)
        )

        assertEquals(
            setOf(KeyGesture.SINGLE_PRESS, KeyGesture.LONG_PRESS),
            preset.activeGestures()
        )
    }

    @Test
    fun presetState_active_fallsBackToFirstPresetWhenIdUnknown() {
        val preset = Preset(id = "p1", name = "Work")
        val state = PresetState(listOf(preset), "unknown-id")

        assertEquals(preset, state.active)
    }

    @Test
    fun presetState_active_fallsBackToEmptyDefaultWhenListEmpty() {
        val state = PresetState(emptyList(), "default")

        assertEquals(DEFAULT_PRESET_ID, state.active.id)
        assertEquals(DEFAULT_PRESET_NAME, state.active.name)
    }
}
