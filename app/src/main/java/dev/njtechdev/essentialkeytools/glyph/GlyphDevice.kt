package dev.njtechdev.essentialkeytools.glyph

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import dev.njtechdev.essentialkeytools.settings.SettingsRepository
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph

/**
 * A Nothing device with Glyph Matrix or Glyph hardware. Detection is delegated entirely to the
 * Glyph SDK's own `Common.isXXXX()` checks rather than matching `Build.DEVICE` ourselves: only
 * Nothing's SDK can say for certain which codename maps to which supported model.
 *
 * The detected device id is cached in DataStore on first run so subsequent launches read from the
 * cache instead of re-probing the SDK.
 */
enum class GlyphDevice(internal val sdkDeviceId: String) {
    /** Nothing Phone (1): 15 Glyph channels. */
    PHONE_1(Glyph.DEVICE_20111),

    /** Nothing Phone (2): 33 Glyph channels. */
    PHONE_2(Glyph.DEVICE_22111),

    /** Nothing Phone (2a) / (2a) Plus: 26 Glyph channels. */
    PHONE_2A(Glyph.DEVICE_23111),

    /** Nothing Phone (2) Plus: 36 Glyph channels. */
    PHONE_2_PLUS(Glyph.DEVICE_24111),

    /** Nothing Phone (3): 25x25 Glyph Matrix. */
    PHONE_3(Glyph.DEVICE_23112),

    /** Nothing Phone (3a): 6 Glyph channels. */
    PHONE_3A(Glyph.DEVICE_25111),

    /** Nothing Phone (4a) Pro: 13x13 Glyph Matrix. */
    PHONE_4A_PRO(Glyph.DEVICE_25111p),

    /** Nothing Phone (4b): 4 Glyph channels. */
    PHONE_4B(Glyph.DEVICE_25131);

    companion object {
        @Volatile
        private var cached: GlyphDevice? = null

        /** The current device's [GlyphDevice], or null when it has no Glyph hardware. */
        fun current(context: Context?): GlyphDevice? {
            return cached ?: run {
                val detected = detect(context)
                cached = detected
                detected
            }
        }

        /** Resets the in-memory cache, forcing re-detection on the next [current] call. */
        internal fun resetCache() {
            cached = null
        }

        private fun detect(context: Context?): GlyphDevice? {
            val cachedId = context?.let { readCachedDeviceId(it) }
            if (cachedId != null) {
                return fromId(cachedId)
            }

            val detected = when {
                Common.is20111() -> PHONE_1
                Common.is22111() -> PHONE_2
                Common.is23111() -> PHONE_2A
                Common.is24111() -> PHONE_2_PLUS
                Common.is23112() -> PHONE_3
                Common.is25111() -> PHONE_3A
                Common.is25111p() -> PHONE_4A_PRO
                Common.is25131() -> PHONE_4B
                else -> null
            }

            context?.let { ctx ->
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    SettingsRepository.getInstance(ctx).saveGlyphDeviceId(detected?.sdkDeviceId)
                }
            }

            return detected
        }

        private fun readCachedDeviceId(context: Context): String? {
            return try {
                runBlocking {
                    SettingsRepository.getInstance(context).glyphDeviceId.first()
                }
            } catch (error: IllegalStateException) {
                // Already inside a coroutine: cannot block. Fall through to SDK detection.
                null
            }
        }

        /** Builds a [GlyphDevice] from a persisted SDK device id string, or null if unknown. */
        internal fun fromId(sdkDeviceId: String): GlyphDevice? = values().firstOrNull { it.sdkDeviceId == sdkDeviceId }
    }
}
