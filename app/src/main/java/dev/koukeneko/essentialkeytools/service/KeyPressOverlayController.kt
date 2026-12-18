package dev.koukeneko.essentialkeytools.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * In-process bridge from the accessibility service to the key-press overlay.
 * The service calls [press] / [release] on key down/up; the overlay service
 * collects [isPressed] to drive the animation. Follows the [KeyEventStream] pattern.
 */
object KeyPressOverlayController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _isPressed = MutableStateFlow(false)
    val isPressed = _isPressed.asStateFlow()

    private var autoReleaseJob: kotlinx.coroutines.Job? = null

    fun press() {
        cancelAutoRelease()
        _isPressed.value = true
    }

    fun release() {
        cancelAutoRelease()
        _isPressed.value = false
    }

    /**
     * Schedules an automatic release after [delayMs] if a real [release] hasn't arrived.
     * Useful when the key-up event never reaches the service (e.g., screen-off wake).
     */
    fun scheduleAutoRelease(delayMs: Long = 250) {
        cancelAutoRelease()
        autoReleaseJob = scope.launch {
            try {
                kotlinx.coroutines.delay(delayMs)
                _isPressed.value = false
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Expected when cancelled by a real release
            }
        }
    }

    private fun cancelAutoRelease() {
        autoReleaseJob?.cancel()
        autoReleaseJob = null
    }
}