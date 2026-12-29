package dev.njtechdev.essentialkeytools.actions

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import com.nothing.ketchum.Glyph
import dev.njtechdev.essentialkeytools.R
import dev.njtechdev.essentialkeytools.glyph.FallbackGlyphLight
import dev.njtechdev.essentialkeytools.glyph.GlyphDevice
import dev.njtechdev.essentialkeytools.glyph.GlyphLight
import dev.njtechdev.essentialkeytools.glyph.MatrixGlyphLight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withContext

/**
 * Runs a [KeyAction]. Actions that need system-level reach (screenshot, lock screen) require the
 * owning [AccessibilityService]; the rest only need a [Context]. Every handler fails soft: it logs
 * and surfaces a toast rather than throwing, because an action fires from a hardware key press with
 * no UI in the foreground.
 */
class ActionExecutor(
    private val context: Context,
    private val accessibilityService: AccessibilityService?
) {
    private companion object {
        const val TAG = "ActionExecutor"

        // Tracks the torch state ourselves: CameraManager has no synchronous "is torch on" query
        // that is reliable across devices, so we mirror the last toggle we issued.
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private var torchEnabled = false
    private var silentUnavailableHintShown = false
    private var cachedBackCameraId: String? = null
    private var cachedBackCameraIdResolved = false

    // Bound lazily on first use rather than at construction, since binding the service is
    // pointless if the action is never triggered. Devices with a recognised Glyph Matrix use the
    // matrix SDK; every other Nothing phone falls back to toggling all Glyph channels on.
    private val glyphLight: GlyphLight by lazy {
        GlyphDevice.current(context)?.let { device ->
            if (device == GlyphDevice.PHONE_3 || device == GlyphDevice.PHONE_4A_PRO) {
                MatrixGlyphLight(device.sdkDeviceId)
            } else {
                FallbackGlyphLight(context, device.sdkDeviceId)
            }
        } ?: FallbackGlyphLight(context, Glyph.DEVICE_25131)
    }
    private var glyphLightBound = false
    private var glyphLightOn = false

    fun execute(action: KeyAction) {
        if (action is KeyAction.None) return
        scope.launch {
            when (action) {
                is KeyAction.None -> Unit
                is KeyAction.LaunchApp -> {
                    val intent = withContext(Dispatchers.IO) {
                        context.packageManager.getLaunchIntentForPackage(action.packageName)
                    }
                    if (intent == null) {
                        Log.w(TAG, "No launch intent for package ${action.packageName}")
                        toast(R.string.error_app_not_found)
                    } else {
                        startActivity(intent, R.string.error_app_not_found)
                    }
                }
                is KeyAction.ToggleFlashlight -> {
                    withContext(Dispatchers.IO) {
                        toggleFlashlight()
                    }
                }
                is KeyAction.TakeScreenshot -> performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT,
                    R.string.error_screenshot_failed
                )
                is KeyAction.LockScreen -> performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
                    R.string.error_lock_screen_failed
                )
                is KeyAction.OpenQuickSettings -> performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS,
                    R.string.error_quick_settings_failed
                )
                is KeyAction.MediaPlayPause ->
                    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                is KeyAction.MediaNext -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                is KeyAction.MediaPrevious -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                is KeyAction.RingerCycle -> cycleRingerMode()
                is KeyAction.ToggleMute -> toggleMute()
                is KeyAction.OpenCamera -> {
                    val intent = withContext(Dispatchers.IO) {
                        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        val camAction = if (keyguardManager?.isKeyguardLocked == true) {
                            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
                        } else {
                            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
                        }
                        Intent(camAction)
                    }
                    startActivity(intent, R.string.error_camera_unavailable)
                }
                is KeyAction.OpenVoiceAssistant -> startActivity(
                    Intent(Intent.ACTION_VOICE_COMMAND),
                    R.string.error_voice_assistant_unavailable
                )
                is KeyAction.ToggleGlyphLight -> toggleGlyphLight()
            }
        }
    }

    private fun launchApp(packageName: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            Log.w(TAG, "No launch intent for package $packageName")
            toast(R.string.error_app_not_found)
            return
        }
        startActivity(launchIntent, R.string.error_app_not_found)
    }

    private fun openCamera() {
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val action = if (keyguardManager?.isKeyguardLocked == true) {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
        } else {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        }
        startActivity(Intent(action), R.string.error_camera_unavailable)
    }

    private fun startActivity(intent: Intent, failureMessageRes: Int) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (error: android.content.ActivityNotFoundException) {
            Log.w(TAG, "No activity for $intent", error)
            toast(failureMessageRes)
        }
    }

    private fun toggleFlashlight() {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (cameraManager == null) {
            toast(R.string.error_flashlight_unavailable)
            return
        }
        val cameraId = backCameraWithFlashOrNull(cameraManager)
        if (cameraId == null) {
            toast(R.string.error_flashlight_unavailable)
            return
        }
        try {
            val nextState = !torchEnabled
            cameraManager.setTorchMode(cameraId, nextState)
            torchEnabled = nextState
        } catch (error: CameraAccessException) {
            Log.w(TAG, "Torch toggle failed", error)
            toast(R.string.error_flashlight_unavailable)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "Torch toggle rejected camera id", error)
            toast(R.string.error_flashlight_unavailable)
        }
    }

    /**
     * Binds to the Glyph service on first use, then flips [glyphLightOn]. A press that arrives
     * before binding completes is dropped rather than queued: the service binds in well under a
     * multi-tap window in practice, so a same-gesture repeat is the realistic case to handle, not a
     * slow bind.
     */
    private fun toggleGlyphLight() {
        val light = glyphLight
        if (!glyphLightBound) {
            glyphLightBound = true
            light.bind(context) { setGlyphLight(light, on = true) }
            return
        }
        setGlyphLight(light, on = !glyphLightOn)
    }

    private fun setGlyphLight(light: GlyphLight, on: Boolean) {
        light.setAllOn(on)
        glyphLightOn = on
    }

    private fun backCameraWithFlashOrNull(cameraManager: CameraManager): String? {
        if (cachedBackCameraIdResolved) return cachedBackCameraId
        cachedBackCameraId = try {
            cameraManager.cameraIdList.firstOrNull { cameraId ->
                val characteristics = cameraManager.getCameraCharacteristics(cameraId)
                val hasFlash =
                    characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (error: CameraAccessException) {
            Log.w(TAG, "Could not enumerate cameras", error)
            null
        }
        cachedBackCameraIdResolved = true
        return cachedBackCameraId
    }

    private fun performGlobalAction(globalAction: Int, failureMessageRes: Int) {
        val service = accessibilityService
        if (service == null) {
            Log.w(TAG, "Global action $globalAction needs the accessibility service")
            toast(failureMessageRes)
            return
        }
        val dispatched = service.performGlobalAction(globalAction)
        if (!dispatched) {
            Log.w(TAG, "Global action $globalAction was not dispatched")
            toast(failureMessageRes)
        }
    }

    /**
     * Sends one media key to whichever session currently owns media buttons. The down/up pair is
     * load-bearing rather than ceremony: the framework treats play/pause as a voice key and holds
     * its down event until the up arrives, so a lone down would never be delivered. Nothing is
     * reported back — the platform offers no permission-free acknowledgement, so a press with no
     * player listening is a silent no-op, exactly like a headset button.
     */
    private fun dispatchMediaKey(keyCode: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            toast(R.string.error_media_unavailable)
            return
        }
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun cycleRingerMode() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            toast(R.string.error_ringer_unavailable)
            return
        }
        val policyAccessGranted = notificationPolicyAccessGranted()
        val nextMode = nextRingerMode(audioManager.ringerMode, policyAccessGranted)
        if (nextMode == null) {
            toast(R.string.hint_ringer_silent_exit_needs_policy)
            return
        }
        if (!applyRingerMode(audioManager, nextMode)) {
            toast(R.string.error_ringer_change_denied)
            return
        }
        if (!policyAccessGranted) {
            showSilentUnavailableHintOnce()
        }
    }

    private fun toggleMute() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            toast(R.string.error_ringer_unavailable)
            return
        }
        val targetMode = muteToggleRingerMode(
            currentMode = audioManager.ringerMode,
            mediaMuted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC),
            policyAccessGranted = notificationPolicyAccessGranted()
        )
        if (targetMode == null) {
            toast(R.string.hint_ringer_silent_exit_needs_policy)
            return
        }
        if (!applyRingerMode(audioManager, targetMode)) {
            toast(R.string.error_ringer_change_denied)
            return
        }
        val mediaDirection = if (targetMode == AudioManager.RINGER_MODE_NORMAL) {
            AudioManager.ADJUST_UNMUTE
        } else {
            AudioManager.ADJUST_MUTE
        }
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, mediaDirection, 0)
    }

    /**
     * Writes [mode] and reports whether the system accepted it. OEM builds draw the
     * Do-Not-Disturb line in slightly different places, so the write stays guarded even for
     * transitions [nextRingerMode] believes are legal — a denied write must never escape, because
     * the action runs on the accessibility service's main thread.
     */
    private fun applyRingerMode(audioManager: AudioManager, mode: Int): Boolean = try {
        audioManager.ringerMode = mode
        true
    } catch (error: SecurityException) {
        Log.w(TAG, "Ringer mode change to $mode denied", error)
        false
    }

    private fun notificationPolicyAccessGranted(): Boolean {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return notificationManager?.isNotificationPolicyAccessGranted == true
    }

    /** Explains the shortened cycle once per process rather than on every key press. */
    private fun showSilentUnavailableHintOnce() {
        if (silentUnavailableHintShown) {
            return
        }
        silentUnavailableHintShown = true
        toast(R.string.hint_ringer_silent_needs_policy)
    }

    private fun toast(messageRes: Int) {
        Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
    }
}
