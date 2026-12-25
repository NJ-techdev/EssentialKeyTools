package dev.njtechdev.essentialkeytools.settings

import dev.njtechdev.essentialkeytools.actions.KeyAction
import dev.njtechdev.essentialkeytools.core.KeyGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsSerializationTest {

    // Simulates the DataStore key/value store the real repository reads from.
    private fun storeOf(vararg entries: Pair<String, String>): (String) -> String? {
        val map = entries.toMap()
        return { keyName -> map[keyName] }
    }

    @Test
    fun decodeMap_absentKeys_resolveToNone() {
        val map = SettingsSerialization.decodeMap { null }

        for (gesture in KeyGesture.entries) {
            assertEquals(KeyAction.None, map.actionFor(gesture))
        }
    }

    @Test
    fun decodeMap_readsBuiltInAction() {
        val idKey = SettingsSerialization.actionIdKeyName(KeyGesture.DOUBLE_PRESS)
        val map = SettingsSerialization.decodeMap(
            storeOf(idKey to KeyAction.ToggleFlashlight.ID)
        )

        assertEquals(KeyAction.ToggleFlashlight, map.actionFor(KeyGesture.DOUBLE_PRESS))
    }

    @Test
    fun decodeMap_readsMediaSkipActions() {
        val nextKey = SettingsSerialization.actionIdKeyName(KeyGesture.DOUBLE_PRESS)
        val previousKey = SettingsSerialization.actionIdKeyName(KeyGesture.TRIPLE_PRESS)
        val map = SettingsSerialization.decodeMap(
            storeOf(
                nextKey to KeyAction.MediaNext.ID,
                previousKey to KeyAction.MediaPrevious.ID
            )
        )

        assertEquals(KeyAction.MediaNext, map.actionFor(KeyGesture.DOUBLE_PRESS))
        assertEquals(KeyAction.MediaPrevious, map.actionFor(KeyGesture.TRIPLE_PRESS))
    }

    @Test
    fun encodeAction_mediaSkipCarriesNoPayload() {
        val encoded = SettingsSerialization.encodeAction(KeyAction.MediaNext)

        assertEquals(KeyAction.MediaNext.ID, encoded.id)
        assertNull(encoded.payload)
    }

    @Test
    fun decodeMap_readsLaunchAppWithPayload() {
        val idKey = SettingsSerialization.actionIdKeyName(KeyGesture.SINGLE_PRESS)
        val payloadKey = SettingsSerialization.actionPayloadKeyName(KeyGesture.SINGLE_PRESS)
        val map = SettingsSerialization.decodeMap(
            storeOf(
                idKey to KeyAction.LaunchApp.ID,
                payloadKey to "com.example.app"
            )
        )

        assertEquals(KeyAction.LaunchApp("com.example.app"), map.actionFor(KeyGesture.SINGLE_PRESS))
    }

    @Test
    fun decodeMap_launchAppWithoutPayload_fallsBackToNone() {
        val idKey = SettingsSerialization.actionIdKeyName(KeyGesture.LONG_PRESS)
        val map = SettingsSerialization.decodeMap(
            storeOf(idKey to KeyAction.LaunchApp.ID)
        )

        assertEquals(KeyAction.None, map.actionFor(KeyGesture.LONG_PRESS))
    }

    @Test
    fun decodeMap_unknownActionId_fallsBackToNone() {
        val idKey = SettingsSerialization.actionIdKeyName(KeyGesture.TRIPLE_PRESS)
        val map = SettingsSerialization.decodeMap(
            storeOf(idKey to "removed_action_from_old_version")
        )

        assertEquals(KeyAction.None, map.actionFor(KeyGesture.TRIPLE_PRESS))
    }

    @Test
    fun encodeAction_launchApp_carriesPackageNamePayload() {
        val encoded = SettingsSerialization.encodeAction(KeyAction.LaunchApp("com.foo.bar"))

        assertEquals(KeyAction.LaunchApp.ID, encoded.id)
        assertEquals("com.foo.bar", encoded.payload)
    }

    @Test
    fun encodeAction_builtIn_hasNoPayload() {
        val encoded = SettingsSerialization.encodeAction(KeyAction.LockScreen)

        assertEquals(KeyAction.LockScreen.ID, encoded.id)
        assertNull(encoded.payload)
    }

    @Test
    fun encodeThenDecode_roundTripsLaunchApp() {
        val gesture = KeyGesture.SINGLE_PRESS
        val original = KeyAction.LaunchApp("com.round.trip")
        val encoded = SettingsSerialization.encodeAction(original)

        val decoded = SettingsSerialization.decodeMap(
            storeOf(
                SettingsSerialization.actionIdKeyName(gesture) to encoded.id,
                SettingsSerialization.actionPayloadKeyName(gesture) to encoded.payload.orEmpty()
            )
        )

        assertEquals(original, decoded.actionFor(gesture))
    }

    // --- Gesture presets ---

    @Test
    fun decodePresetState_missingIds_migratesLegacyMapToDefaultPreset() {
        val idKey = SettingsSerialization.actionIdKeyName(KeyGesture.SINGLE_PRESS)
        val store = storeOf(idKey to KeyAction.ToggleFlashlight.ID)

        val state = SettingsSerialization.decodePresetState(store, false)

        assertEquals(listOf("default"), state.presets.map { it.id })
        assertEquals(DEFAULT_PRESET_ID, state.activePresetId)
        assertEquals(KeyAction.ToggleFlashlight, state.active.mapFor(LockMode.LOCKED).actionFor(KeyGesture.SINGLE_PRESS))
        assertEquals(KeyAction.ToggleFlashlight, state.active.mapFor(LockMode.UNLOCKED).actionFor(KeyGesture.SINGLE_PRESS))
    }

    @Test
    fun decodePresetState_legacyWithActionsOnlyWhenUnlocked_true_yieldsEmptyLockedMap() {
        val idKey = SettingsSerialization.actionIdKeyName(KeyGesture.SINGLE_PRESS)
        val store = storeOf(idKey to KeyAction.ToggleFlashlight.ID)

        val state = SettingsSerialization.decodePresetState(store, true)

        assertEquals(KeyAction.None, state.active.mapFor(LockMode.LOCKED).actionFor(KeyGesture.SINGLE_PRESS))
        assertEquals(KeyAction.ToggleFlashlight, state.active.mapFor(LockMode.UNLOCKED).actionFor(KeyGesture.SINGLE_PRESS))
    }

    @Test
    fun decodePresetState_roundTripsPresetWithDifferentActionsPerMode() {
        val preset = Preset(
            id = "p1",
            name = "Work",
            locked = GestureActionMap.EMPTY.with(KeyGesture.SINGLE_PRESS, KeyAction.ToggleFlashlight),
            unlocked = GestureActionMap.EMPTY.with(
                KeyGesture.SINGLE_PRESS,
                KeyAction.LaunchApp("com.example.app")
            )
        )
        val entries = mutableMapOf<String, String>()
        entries[SettingsSerialization.PRESET_IDS_KEY] = "p1"
        entries[SettingsSerialization.ACTIVE_PRESET_ID_KEY] = "p1"
        for ((key, value) in SettingsSerialization.encodePresetKeys(preset)) {
            if (value != null) entries[key] = value
        }
        val store = storeOf(*entries.entries.map { Pair(it.key, it.value) }.toTypedArray())

        val state = SettingsSerialization.decodePresetState(store, false)

        assertEquals("p1", state.activePresetId)
        assertEquals(KeyAction.ToggleFlashlight, state.active.mapFor(LockMode.LOCKED).actionFor(KeyGesture.SINGLE_PRESS))
        assertEquals(KeyAction.LaunchApp("com.example.app"), state.active.mapFor(LockMode.UNLOCKED).actionFor(KeyGesture.SINGLE_PRESS))
    }

    @Test
    fun decodePresetState_unknownActionId_decodesToNone() {
        val presetId = "p1"
        val store = storeOf(
            SettingsSerialization.PRESET_IDS_KEY to presetId,
            SettingsSerialization.presetNameKey(presetId) to "Work",
            SettingsSerialization.presetActionIdKey(presetId, LockMode.LOCKED, KeyGesture.SINGLE_PRESS) to "bogus_action_id"
        )

        val state = SettingsSerialization.decodePresetState(store, false)

        assertEquals(KeyAction.None, state.active.mapFor(LockMode.LOCKED).actionFor(KeyGesture.SINGLE_PRESS))
    }

    @Test
    fun decodePresetState_missingOrUnknownActiveId_fallsBackToFirstPreset() {
        val store = storeOf(
            SettingsSerialization.PRESET_IDS_KEY to "a,b"
        )

        val state = SettingsSerialization.decodePresetState(store, false)

        assertEquals("a", state.active.id)

        val unknownActiveStore = storeOf(
            SettingsSerialization.PRESET_IDS_KEY to "a,b",
            SettingsSerialization.ACTIVE_PRESET_ID_KEY to "missing"
        )
        val unknownActiveState = SettingsSerialization.decodePresetState(unknownActiveStore, false)

        assertEquals("a", unknownActiveState.active.id)
    }
}
