package dev.njtechdev.essentialkeytools.glyph

import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphException
import com.nothing.ketchum.GlyphFrame
import com.nothing.ketchum.GlyphManager

/**
 * Controls the Glyph light on devices that have Nothing's Glyph service but no recognised Glyph
 * Matrix hardware. Turns every channel on at full brightness -- all LEDs (indexes) of each channel
 * -- as the closest equivalent to Nothing OS's "Glyph Torch" quick-settings tile.
 */
class FallbackGlyphLight(private val context: Context, private val deviceId: String) : GlyphLight {

    private var manager: GlyphManager? = null
    private var channelCount = 0

    override fun bind(context: Context, onReady: () -> Unit) {
        val applicationContext = context.applicationContext
        val instance = GlyphManager.getInstance(applicationContext)
        instance.init(object : GlyphManager.Callback {
            override fun onServiceConnected(name: ComponentName?) {
                if (!instance.register(deviceId)) {
                    Log.w(TAG, "GlyphManager.register($deviceId) was refused")
                    return
                }
                try {
                    instance.openSession()
                } catch (error: GlyphException) {
                    Log.w(TAG, "GlyphManager.openSession() failed", error)
                    return
                }
                // Build a template frame to discover this device's channel count.
                val template = GlyphFrame.Builder(deviceId).build()
                channelCount = template.getChannel().size
                manager = instance
                onReady()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                manager = null
                channelCount = 0
            }
        })
    }

    override fun setAllOn(on: Boolean) {
        val active = manager ?: return
        try {
            if (on) {
                if (channelCount > 0) {
                    val colors = IntArray(channelCount).also { it.fill(MAX_BRIGHTNESS) }
                    active.setFrameColors(colors)
                }
            } else {
                active.turnOff()
            }
        } catch (error: GlyphException) {
            Log.w(TAG, "Glyph frame update failed", error)
        }
    }

    override fun release() {
        try {
            manager?.closeSession()
        } catch (error: GlyphException) {
            Log.w(TAG, "GlyphManager.closeSession() failed", error)
        }
        manager?.unInit()
        manager = null
        channelCount = 0
    }

    private companion object {
        const val TAG = "FallbackGlyphLight"
        const val MAX_BRIGHTNESS = 4000
    }
}
