package dev.njtechdev.essentialkeytools.settings

import dev.njtechdev.essentialkeytools.core.KeyGesture

enum class LockMode(val storageKey: String) {
    LOCKED("locked"),
    UNLOCKED("unlocked");

    companion object {
        fun fromStorageKey(key: String?): LockMode = entries.firstOrNull { it.storageKey == key } ?: LOCKED
    }
}

const val DEFAULT_PRESET_ID = "default"
const val DEFAULT_PRESET_NAME = "Default"
const val MAX_PRESETS = 20
const val MAX_PRESET_NAME_LENGTH = 24

data class Preset(
    val id: String,
    val name: String,
    val locked: GestureActionMap = GestureActionMap.EMPTY,
    val unlocked: GestureActionMap = GestureActionMap.EMPTY,
) {
    fun mapFor(mode: LockMode): GestureActionMap =
        if (mode == LockMode.LOCKED) locked else unlocked

    fun withMap(mode: LockMode, map: GestureActionMap): Preset =
        if (mode == LockMode.LOCKED) copy(locked = map) else copy(unlocked = map)

    /** Gestures mapped in either mode (classifier needs the union). */
    fun activeGestures(): Set<KeyGesture> {
        val result = mutableSetOf<KeyGesture>()
        result.addAll(locked.activeGestures())
        result.addAll(unlocked.activeGestures())
        return result
    }
}

data class PresetState(
    val presets: List<Preset>,
    val activePresetId: String,
) {
    /** Never null: falls back to first preset, then to an empty Default. */
    val active: Preset
        get() {
            return presets.firstOrNull { it.id == activePresetId }
                ?: presets.firstOrNull()
                ?: Preset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME)
        }

    companion object {
        val DEFAULT = PresetState(listOf(Preset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME)), DEFAULT_PRESET_ID)
    }
}
