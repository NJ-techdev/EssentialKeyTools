package dev.njtechdev.essentialkeytools.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.njtechdev.essentialkeytools.actions.KeyAction
import dev.njtechdev.essentialkeytools.core.KeyGesture
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The default Linux scanCode of the Essential Key, firmware-verified on Phone (3a)/(3a) Lite.
 * Other models may differ, so the value is learnable at runtime and only seeded from here.
 */
const val DEFAULT_ESSENTIAL_KEY_SCAN_CODE = 250

/** The animation's size in pixels. */
const val DEFAULT_KEY_PRESS_ANIMATION_SIZE_PX = 56

/** The smallest size the key-press animation can be set to, in pixels. */
const val MIN_KEY_PRESS_ANIMATION_SIZE_PX = 16

/** The largest size the key-press animation can be set to, in pixels. */
const val MAX_KEY_PRESS_ANIMATION_SIZE_PX = 400

/** The animation's default distance from the chosen bezel edge, in pixels. Negative pushes it
 * past the bezel edge into the screen edge/bezel area. */
const val DEFAULT_KEY_PRESS_ANIMATION_INSET_PX = -8

/** The smallest allowed inset, in pixels. */
const val MIN_KEY_PRESS_ANIMATION_INSET_PX = -100

/** The largest allowed inset, in pixels. */
const val MAX_KEY_PRESS_ANIMATION_INSET_PX = 400

/** The animation's default vertical position as a percent from top to bottom. */
const val DEFAULT_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT = 50

/** The smallest vertical position, in percent from top to bottom. */
const val MIN_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT = 0

/** The largest vertical position, in percent from top to bottom. */
const val MAX_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT = 100

/** The animation's default color (white). */
const val DEFAULT_KEY_PRESS_ANIMATION_COLOR = -1

private const val DATASTORE_NAME = "essential_key_settings"

// One DataStore instance per process, owned by the application Context.
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = DATASTORE_NAME
)

/**
 * Persists the app's configuration: onboarding completion and progress, the learned Essential Key
 * scanCode, the gesture -> action mapping, the haptic feedback settings, whether actions run only
 * on an unlocked device, and the theme style. Exposes reactive [Flow]s for observers (service, UI)
 * and suspend writers.
 *
 * No DI framework: a manual process-wide singleton via [getInstance] keeps it simple while still
 * sharing one DataStore across the service and the activity.
 */
class SettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    private val scanCodeKey = intPreferencesKey("essential_key_scan_code")
    private val onboardingCompletedKey = booleanPreferencesKey("onboarding_completed")
    private val onboardingStepKey = intPreferencesKey("onboarding_step")
    private val hapticStrengthKey = intPreferencesKey("haptic_strength")
    private val hapticsOnActionOnlyKey = booleanPreferencesKey("haptics_on_action_only")
    private val actionsOnlyWhenUnlockedKey = booleanPreferencesKey("actions_only_when_unlocked")
    private val themeStyleKey = intPreferencesKey("theme_style")
    private val keyPressAnimationEnabledKey = booleanPreferencesKey("key_press_animation_enabled")
    private val keyPressAnimationSizePxKey = intPreferencesKey("key_press_animation_size_px")
    private val keyPressAnimationPositionKey = intPreferencesKey("key_press_animation_position")
    private val keyPressAnimationInsetPxKey = intPreferencesKey("key_press_animation_inset_px")
    private val keyPressAnimationVerticalPositionPctKey = intPreferencesKey("key_press_animation_vertical_position_pct")
    private val keyPressAnimationColorKey = intPreferencesKey("key_press_animation_color")
    private val customPulseCountKey = intPreferencesKey("custom_haptic_pulse_count")
    private val customPulseMillisKey = intPreferencesKey("custom_haptic_pulse_millis")
    private val customFrequencyHzKey = intPreferencesKey("custom_haptic_frequency_hz")
    private val customAmplitudePercentKey = intPreferencesKey("custom_haptic_amplitude_percent")
    private val glyphDeviceIdKey = stringPreferencesKey("glyph_device_id")

    val onboardingState: Flow<OnboardingState> = dataStore.data.map { preferences ->
        OnboardingState(
            completed = preferences[onboardingCompletedKey] ?: false,
            step = OnboardingStep.fromStorageValue(preferences[onboardingStepKey])
        )
    }.distinctUntilChanged()

    val essentialKeyScanCode: Flow<Int> = dataStore.data.map { preferences ->
        preferences[scanCodeKey] ?: DEFAULT_ESSENTIAL_KEY_SCAN_CODE
    }.distinctUntilChanged()

    val presetState: Flow<PresetState> = dataStore.data.map { preferences ->
        SettingsSerialization.decodePresetState(
            { keyName -> preferences[stringPreferencesKey(keyName)] },
            preferences[actionsOnlyWhenUnlockedKey] ?: false
        )
    }.distinctUntilChanged()

    /** The currently active preset; updates whenever the stored active preset changes. */
    val activePreset: Flow<Preset> = presetState.map { it.active }.distinctUntilChanged()

    val hapticStrength: Flow<HapticStrength> = dataStore.data.map { preferences ->
        HapticStrength.fromStorageValue(preferences[hapticStrengthKey])
    }.distinctUntilChanged()

    /** Whether to vibrate once when a gesture runs its action instead of on every press. */
    val hapticsOnActionOnly: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[hapticsOnActionOnlyKey] ?: false
    }.distinctUntilChanged()

    /** Whether gestures do nothing, vibration included, while the lock screen is showing. */
    val actionsOnlyWhenUnlocked: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[actionsOnlyWhenUnlockedKey] ?: false
    }.distinctUntilChanged()

    /** Whether the key-press depression overlay animation is enabled. Defaults to true. */
    val keyPressAnimationEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyPressAnimationEnabledKey] ?: true
    }.distinctUntilChanged()

    /** The animation's size in pixels, clamped to the supported range. */
    val keyPressAnimationSizePx: Flow<Int> = dataStore.data.map { preferences ->
        (preferences[keyPressAnimationSizePxKey] ?: DEFAULT_KEY_PRESS_ANIMATION_SIZE_PX)
            .coerceIn(MIN_KEY_PRESS_ANIMATION_SIZE_PX, MAX_KEY_PRESS_ANIMATION_SIZE_PX)
    }.distinctUntilChanged()

    /** Where the animation is drawn on screen: left or right bezel. */
    val keyPressAnimationPosition: Flow<KeyPressAnimationPosition> = dataStore.data.map { preferences ->
        KeyPressAnimationPosition.fromStorageValue(preferences[keyPressAnimationPositionKey])
    }.distinctUntilChanged()

    /** Distance from the chosen bezel edge, in pixels. */
    val keyPressAnimationInsetPx: Flow<Int> = dataStore.data.map { preferences ->
        (preferences[keyPressAnimationInsetPxKey] ?: DEFAULT_KEY_PRESS_ANIMATION_INSET_PX)
            .coerceIn(MIN_KEY_PRESS_ANIMATION_INSET_PX, MAX_KEY_PRESS_ANIMATION_INSET_PX)
    }.distinctUntilChanged()

    /** Vertical position as a percent from top (0) to bottom (100). */
    val keyPressAnimationVerticalPositionPct: Flow<Int> = dataStore.data.map { preferences ->
        (preferences[keyPressAnimationVerticalPositionPctKey] ?: DEFAULT_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT)
            .coerceIn(MIN_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT, MAX_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT)
    }.distinctUntilChanged()

    /** The semicircle's fill color, stored as an int color (default white = -1). */
    val keyPressAnimationColor: Flow<Int> = dataStore.data.map { preferences ->
        preferences[keyPressAnimationColorKey] ?: DEFAULT_KEY_PRESS_ANIMATION_COLOR
    }.distinctUntilChanged()

    /** The vibration played by [HapticStrength.CUSTOM]. */
    val customHapticPattern: Flow<HapticPattern> = dataStore.data.map { preferences ->
        HapticPattern(
            pulseCount = preferences[customPulseCountKey] ?: HapticPattern.DEFAULT.pulseCount,
            pulseMillis = preferences[customPulseMillisKey] ?: HapticPattern.DEFAULT.pulseMillis,
            frequencyHz = preferences[customFrequencyHzKey] ?: HapticPattern.DEFAULT.frequencyHz,
            amplitudePercent = preferences[customAmplitudePercentKey]
                ?: HapticPattern.DEFAULT.amplitudePercent
        ).coerced()
    }.distinctUntilChanged()

    val themeStyle: Flow<ThemeStyle> = dataStore.data.map { preferences ->
        ThemeStyle.fromStorageValue(preferences[themeStyleKey])
    }.distinctUntilChanged()

    /** The cached SDK device id of the detected Nothing phone, or null when undetected. */
    val glyphDeviceId: Flow<String?> = dataStore.data.map { preferences ->
        preferences[glyphDeviceIdKey]
    }.distinctUntilChanged()

    suspend fun setEssentialKeyScanCode(scanCode: Int) {
        dataStore.edit { preferences ->
            preferences[scanCodeKey] = scanCode
        }
    }

    suspend fun setOnboardingCompleted() {
        dataStore.edit { preferences ->
            preferences[onboardingCompletedKey] = true
            preferences.remove(onboardingStepKey)
        }
    }

    suspend fun setOnboardingStep(step: OnboardingStep) {
        dataStore.edit { preferences ->
            preferences[onboardingStepKey] = step.storageValue
        }
    }

    suspend fun setHapticStrength(strength: HapticStrength) {
        dataStore.edit { preferences ->
            preferences[hapticStrengthKey] = strength.storageValue
        }
    }

    suspend fun setCustomHapticPattern(pattern: HapticPattern) {
        val bounded = pattern.coerced()
        dataStore.edit { preferences ->
            preferences[customPulseCountKey] = bounded.pulseCount
            preferences[customPulseMillisKey] = bounded.pulseMillis
            preferences[customFrequencyHzKey] = bounded.frequencyHz
            preferences[customAmplitudePercentKey] = bounded.amplitudePercent
        }
    }

    suspend fun setThemeStyle(style: ThemeStyle) {
        dataStore.edit { preferences ->
            preferences[themeStyleKey] = style.storageValue
        }
    }

    suspend fun saveGlyphDeviceId(deviceId: String?) {
        dataStore.edit { preferences ->
            if (deviceId == null) {
                preferences.remove(glyphDeviceIdKey)
            } else {
                preferences[glyphDeviceIdKey] = deviceId
            }
        }
    }

    suspend fun setHapticsOnActionOnly(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[hapticsOnActionOnlyKey] = enabled
        }
    }

    suspend fun setActionsOnlyWhenUnlocked(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[actionsOnlyWhenUnlockedKey] = enabled
        }
    }

    suspend fun setKeyPressAnimationEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[keyPressAnimationEnabledKey] = enabled
        }
    }

    suspend fun setKeyPressAnimationSizePx(sizePx: Int) {
        val bounded = sizePx.coerceIn(MIN_KEY_PRESS_ANIMATION_SIZE_PX, MAX_KEY_PRESS_ANIMATION_SIZE_PX)
        dataStore.edit { preferences ->
            preferences[keyPressAnimationSizePxKey] = bounded
        }
    }

    suspend fun setKeyPressAnimationInsetPx(insetPx: Int) {
        val bounded = insetPx.coerceIn(MIN_KEY_PRESS_ANIMATION_INSET_PX, MAX_KEY_PRESS_ANIMATION_INSET_PX)
        dataStore.edit { preferences ->
            preferences[keyPressAnimationInsetPxKey] = bounded
        }
    }

    suspend fun setKeyPressAnimationVerticalPositionPct(positionPct: Int) {
        val bounded = positionPct.coerceIn(MIN_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT, MAX_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT)
        dataStore.edit { preferences ->
            preferences[keyPressAnimationVerticalPositionPctKey] = bounded
        }
    }

    suspend fun setKeyPressAnimationColor(color: Int) {
        dataStore.edit { preferences ->
            preferences[keyPressAnimationColorKey] = color
        }
    }

    suspend fun setKeyPressAnimationPosition(position: KeyPressAnimationPosition) {
        dataStore.edit { preferences ->
            preferences[keyPressAnimationPositionKey] = position.storageValue
        }
    }

    suspend fun setActionFor(mode: LockMode, gesture: KeyGesture, action: KeyAction) {
        val persisted = SettingsSerialization.encodeAction(action)
        dataStore.edit { preferences ->
            ensureMigrated(preferences)
            val state = SettingsSerialization.decodePresetState(
                { keyName -> preferences[stringPreferencesKey(keyName)] },
                preferences[actionsOnlyWhenUnlockedKey] ?: false
            )
            val preset = state.active

            val presetActionIdKey = SettingsSerialization.presetActionIdKey(preset.id, mode, gesture)
            val presetActionPayloadKey = SettingsSerialization.presetActionPayloadKey(preset.id, mode, gesture)
            val idKey = stringPreferencesKey(presetActionIdKey)
            val payloadKey = stringPreferencesKey(presetActionPayloadKey)
            preferences[idKey] = persisted.id
            val payload = persisted.payload
            if (payload == null) {
                preferences.remove(payloadKey)
            } else {
                preferences[payloadKey] = payload
            }
        }
    }

    suspend fun createPreset(name: String, activate: Boolean = true): String? {
        val trimmed = name.trim().take(MAX_PRESET_NAME_LENGTH)
        if (trimmed.isBlank()) return null
        var createdId: String? = null
        dataStore.edit { preferences ->
            ensureMigrated(preferences)
            val ids = prefsIds(preferences)
            if (ids.size < MAX_PRESETS) {
                val id = SettingsSerialization.newPresetId()
                createdId = id
                val newIds = ids + id
                preferences[stringPreferencesKey(SettingsSerialization.PRESET_IDS_KEY)] = newIds.joinToString(",")
                preferences[stringPreferencesKey(SettingsSerialization.presetNameKey(id))] = trimmed
                if (activate) {
                    preferences[stringPreferencesKey(SettingsSerialization.ACTIVE_PRESET_ID_KEY)] = id
                }
            }
        }
        return createdId
    }

    suspend fun setActivePreset(id: String) {
        dataStore.edit { preferences ->
            ensureMigrated(preferences)
            if (id in prefsIds(preferences)) {
                preferences[stringPreferencesKey(SettingsSerialization.ACTIVE_PRESET_ID_KEY)] = id
            }
        }
    }

    suspend fun renamePreset(id: String, newName: String) {
        val trimmed = newName.trim().take(MAX_PRESET_NAME_LENGTH)
        if (trimmed.isBlank()) return
        dataStore.edit { preferences ->
            ensureMigrated(preferences)
            if (id in prefsIds(preferences)) {
                preferences[stringPreferencesKey(SettingsSerialization.presetNameKey(id))] = trimmed
            }
        }
    }

    suspend fun deletePreset(id: String) {
        dataStore.edit { preferences ->
            ensureMigrated(preferences)
            val ids = prefsIds(preferences)
            if (id !in ids || ids.size <= 1) return@edit
            val newIds = ids.filter { it != id }
            preferences[stringPreferencesKey(SettingsSerialization.PRESET_IDS_KEY)] = newIds.joinToString(",")
            preferences.remove(stringPreferencesKey(SettingsSerialization.presetNameKey(id)))
            for (mode in LockMode.entries) {
                for (gesture in KeyGesture.entries) {
                    preferences.remove(stringPreferencesKey(SettingsSerialization.presetActionIdKey(id, mode, gesture)))
                    preferences.remove(stringPreferencesKey(SettingsSerialization.presetActionPayloadKey(id, mode, gesture)))
                }
            }
            if (preferences[stringPreferencesKey(SettingsSerialization.ACTIVE_PRESET_ID_KEY)] == id) {
                preferences[stringPreferencesKey(SettingsSerialization.ACTIVE_PRESET_ID_KEY)] = newIds.first()
            }
        }
    }

    private fun prefsIds(preferences: Preferences): List<String> {
        return SettingsSerialization.decodePresetState(
            { keyName -> preferences[stringPreferencesKey(keyName)] },
            preferences[actionsOnlyWhenUnlockedKey] ?: false
        ).presets.map { it.id }
    }

    private fun ensureMigrated(prefs: MutablePreferences) {
        if (prefs[stringPreferencesKey(SettingsSerialization.PRESET_IDS_KEY)] != null) return
        val state = SettingsSerialization.decodePresetState(
            { keyName -> prefs[stringPreferencesKey(keyName)] },
            prefs[actionsOnlyWhenUnlockedKey] ?: false
        )
        val preset = state.presets.first()
        for ((key, value) in SettingsSerialization.encodePresetKeys(preset)) {
            val keyObj = stringPreferencesKey(key)
            if (value == null) {
                prefs.remove(keyObj)
            } else {
                prefs[keyObj] = value
            }
        }
        prefs[stringPreferencesKey(SettingsSerialization.PRESET_IDS_KEY)] =
            DEFAULT_PRESET_ID
        prefs[stringPreferencesKey(SettingsSerialization.ACTIVE_PRESET_ID_KEY)] =
            DEFAULT_PRESET_ID
    }

    companion object {
        @Volatile
        private var instance: SettingsRepository? = null

        fun getInstance(context: Context): SettingsRepository =
            instance ?: synchronized(this) {
                instance ?: SettingsRepository(
                    context.applicationContext.settingsDataStore
                ).also { instance = it }
            }
    }
}
