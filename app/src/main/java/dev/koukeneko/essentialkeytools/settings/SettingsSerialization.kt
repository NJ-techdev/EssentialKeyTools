package dev.koukeneko.essentialkeytools.settings

import dev.koukeneko.essentialkeytools.actions.KeyAction
import dev.koukeneko.essentialkeytools.core.KeyGesture
import java.util.UUID

/**
 * Pure translation between a [GestureActionMap] and the flat string keys DataStore stores. Kept
 * free of Android/DataStore types so the round-trip mapping is unit-testable on the JVM.
 *
 * Each gesture persists two entries: an action id and an optional payload, under deterministic
 * preference keys derived from the gesture name.
 */
object SettingsSerialization {

    private const val ACTION_ID_SUFFIX = "_action_id"
    private const val ACTION_PAYLOAD_SUFFIX = "_action_payload"

    fun actionIdKeyName(gesture: KeyGesture): String =
        gesture.name.lowercase() + ACTION_ID_SUFFIX

    fun actionPayloadKeyName(gesture: KeyGesture): String =
        gesture.name.lowercase() + ACTION_PAYLOAD_SUFFIX

    /**
     * Rebuilds the map from a lookup of persisted string values (e.g. DataStore preferences).
     * [readValue] returns null for absent keys, which resolves to [KeyAction.None].
     */
    fun decodeMap(readValue: (String) -> String?): GestureActionMap {
        var map = GestureActionMap.EMPTY
        for (gesture in KeyGesture.entries) {
            val id = readValue(actionIdKeyName(gesture)) ?: KeyAction.None.id
            val payload = readValue(actionPayloadKeyName(gesture))
            map = map.with(gesture, KeyAction.fromPersisted(id, payload))
        }
        return map
    }

    /**
     * The persisted (id, payload) pair for a single gesture's action. Payload is null when the
     * action carries none; callers should clear the payload key in that case.
     */
    fun encodeAction(action: KeyAction): PersistedAction =
        PersistedAction(id = action.id, payload = KeyAction.payloadOf(action))

    data class PersistedAction(val id: String, val payload: String?)

    // --- Gesture presets (flat string prefs) ---

    const val PRESET_IDS_KEY = "preset_ids"
    const val ACTIVE_PRESET_ID_KEY = "active_preset_id"
    const val DEFAULT_PRESET_ID = "default"
    const val DEFAULT_PRESET_NAME = "Default"

    fun presetNameKey(id: String): String = "preset_${id}_name"

    fun presetActionIdKey(id: String, mode: LockMode, gesture: KeyGesture): String =
        "preset_${id}_${mode.storageKey}_${gesture.name.lowercase()}_action_id"

    fun presetActionPayloadKey(id: String, mode: LockMode, gesture: KeyGesture): String =
        "preset_${id}_${mode.storageKey}_${gesture.name.lowercase()}_action_payload"

    /** Unique preset ids: they must not contain a comma or whitespace (comma separates ids). */
    fun newPresetId(): String = "p" + UUID.randomUUID().toString().replace("-", "")

    /**
     * Rebuilds the [PresetState] from the persisted string keys. When no preset ids exist yet
     * (fresh install or legacy data), the legacy gesture maps are migrated into the Default
     * preset; the legacy keys themselves are left in place.
     */
    fun decodePresetState(
        readValue: (String) -> String?,
        actionsOnlyWhenUnlockedLegacy: Boolean,
    ): PresetState {
        val ids = readValue(PRESET_IDS_KEY)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        if (ids.isEmpty()) {
            val legacy = decodeMap(readValue)
            val preset = Preset(
                id = DEFAULT_PRESET_ID,
                name = DEFAULT_PRESET_NAME,
                locked = if (actionsOnlyWhenUnlockedLegacy) GestureActionMap.EMPTY else legacy,
                unlocked = legacy,
            )
            return PresetState(listOf(preset), DEFAULT_PRESET_ID)
        }
        val presets = ids.map { id ->
            val name = readValue(presetNameKey(id))?.takeIf { it.isNotBlank() } ?: "Preset"
            val locked = decodePresetMap(readValue, id, LockMode.LOCKED)
            val unlocked = decodePresetMap(readValue, id, LockMode.UNLOCKED)
            Preset(id = id, name = name, locked = locked, unlocked = unlocked)
        }
        val storedActive = readValue(ACTIVE_PRESET_ID_KEY)
        val activeId = if (storedActive != null && storedActive in ids) storedActive else ids.first()
        return PresetState(presets, activeId)
    }

    private fun decodePresetMap(
        readValue: (String) -> String?,
        id: String,
        mode: LockMode,
    ): GestureActionMap {
        var map = GestureActionMap.EMPTY
        for (gesture in KeyGesture.entries) {
            val actionId = readValue(presetActionIdKey(id, mode, gesture)) ?: KeyAction.None.id
            val payload = readValue(presetActionPayloadKey(id, mode, gesture))
            map = map.with(gesture, KeyAction.fromPersisted(actionId, payload))
        }
        return map
    }

    /**
     * Every preference key belonging to [preset]: its name plus each gesture's action id and
     * payload for both modes. A null value means "remove the key".
     */
    fun encodePresetKeys(preset: Preset): Map<String, String?> {
        val result = mutableMapOf<String, String?>()
        result[presetNameKey(preset.id)] = preset.name
        for (mode in LockMode.entries) {
            for (gesture in KeyGesture.entries) {
                val encoded = encodeAction(preset.mapFor(mode).actionFor(gesture))
                result[presetActionIdKey(preset.id, mode, gesture)] = encoded.id
                result[presetActionPayloadKey(preset.id, mode, gesture)] = encoded.payload
            }
        }
        return result
    }
}
