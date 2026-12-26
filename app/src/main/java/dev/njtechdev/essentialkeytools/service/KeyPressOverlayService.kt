package dev.njtechdev.essentialkeytools.service

import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import android.view.animation.OvershootInterpolator
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_COLOR
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_INSET_PX
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_SIZE_PX
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT
import dev.njtechdev.essentialkeytools.settings.KeyPressAnimationPosition
import dev.njtechdev.essentialkeytools.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Snapshot of the size/inset/vertical-position/side/color settings applied to the overlay view. */
private data class OverlayAppearance(
    val sizePx: Int,
    val insetPx: Int,
    val verticalPositionPct: Int,
    val position: KeyPressAnimationPosition,
    val color: Int
)

/**
 * Draws the iPhone-style key-press depression over whatever is on screen, so the animation is
 * visible even when the app is backgrounded.
 *
 * The window is drawn with a plain [View] rather than Compose: a ComposeView attached to a
 * WindowManager overlay has no ViewTreeLifecycleOwner and crashes the process on attach, and the
 * overlay service shares the app's process with the activity.
 */
class KeyPressOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: KeyPressOverlayView? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var currentSizePx = DEFAULT_KEY_PRESS_ANIMATION_SIZE_PX
    private var currentInsetPx = DEFAULT_KEY_PRESS_ANIMATION_INSET_PX
    private var currentVerticalPct = DEFAULT_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT
    private var currentPosition = KeyPressAnimationPosition.LEFT
    private var currentColor = DEFAULT_KEY_PRESS_ANIMATION_COLOR

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val repository = SettingsRepository.getInstance(this)
        serviceScope.launch {
            combine(
                repository.keyPressAnimationSizePx,
                repository.keyPressAnimationInsetPx,
                repository.keyPressAnimationVerticalPositionPct,
                repository.keyPressAnimationPosition,
                repository.keyPressAnimationColor
            ) { sizePx, insetPx, verticalPct, position, color ->
                OverlayAppearance(sizePx, insetPx, verticalPct, position, color)
            }
                .collect { appearance ->
                    currentSizePx = appearance.sizePx
                    currentInsetPx = appearance.insetPx
                    currentVerticalPct = appearance.verticalPositionPct
                    currentPosition = appearance.position
                    currentColor = appearance.color
                    overlayView?.apply {
                        updateAppearance(
                            appearance.sizePx,
                            appearance.insetPx,
                            appearance.verticalPositionPct,
                            appearance.position,
                            appearance.color
                        )
                    }
                }
        }
        serviceScope.launch {
            KeyPressOverlayController.isPressed.collectLatest { pressed ->
                if (pressed) {
                    showOverlayAndPress()
                } else {
                    releaseOverlay()
                }
            }
        }
    }

    private fun showOverlayAndPress() {
        if (!Settings.canDrawOverlays(this)) return
        val view = overlayView ?: try {
            KeyPressOverlayView(this).also { v ->
                v.updateAppearance(currentSizePx, currentInsetPx, currentVerticalPct, currentPosition, currentColor)
                val params = LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.TYPE_APPLICATION_OVERLAY,
                    LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE,
                    android.graphics.PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                }
                windowManager.addView(v, params)
                overlayView = v
            }
        } catch (error: Exception) {
            return
        }
        view.animatePress()
    }

    private fun releaseOverlay() {
        val view = overlayView ?: return
        view.animateRelease {
            removeOverlay()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        removeOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun removeOverlay() {
        val view = overlayView ?: return
        overlayView = null
        try {
            windowManager.removeViewImmediate(view)
        } catch (error: Exception) {
            // The window may already be gone if the system revoked the permission.
        }
    }

    companion object {
        /**
         * Starts the overlay service if it is not already running.
         *
         * Android refuses some background service starts, and the overlay shares the app's process
         * with the activity, so a thrown exception here would take the whole app down. A refused
         * start only means the animation is skipped, which is the better trade.
         */
        fun start(context: Context) {
            try {
                context.startService(Intent(context, KeyPressOverlayService::class.java))
            } catch (error: Exception) {
                // The animation is skipped; the rest of the app keeps working.
            }
        }
    }
}

/**
 * The press graphic: a semicircle drawn against the chosen bezel edge with its flat side facing
 * the bezel, over a faint dim of the screen behind it. The fraction runs 0 (released) to 1
 * (fully pressed) and may briefly dip below zero on release, which is what gives the pop back
 * its spring. On press the semicircle shrinks and its outer edge retreats toward the bezel.
 */
private class KeyPressOverlayView(context: Context) : View(context) {

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    private var pressFraction = 0f
    private var animator: ValueAnimator? = null

    // Set from the service when the size/inset/vertical-position/side/color settings change.
    private var sizePx = DEFAULT_KEY_PRESS_ANIMATION_SIZE_PX
    private var insetPx = DEFAULT_KEY_PRESS_ANIMATION_INSET_PX
    private var verticalPositionPct = DEFAULT_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT
    private var position = KeyPressAnimationPosition.LEFT
    private var color = DEFAULT_KEY_PRESS_ANIMATION_COLOR

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = false
        isFocusable = false
    }

    /** Applies the current size/inset/vertical-position/side/color settings to the drawn graphic. */
    fun updateAppearance(
        sizePx: Int,
        insetPx: Int,
        verticalPositionPct: Int,
        position: KeyPressAnimationPosition,
        color: Int
    ) {
        this.sizePx = sizePx
        this.insetPx = insetPx
        this.verticalPositionPct = verticalPositionPct
        this.position = position
        this.color = color
        invalidate()
    }

    fun animatePress() {
        // Reset fraction if interrupted during a release animation
        val start = if (pressFraction > 1f) 1f else pressFraction
        runAnimator(
            from = start.coerceIn(0f, 1f),
            to = 1f,
            durationMs = PRESS_DURATION_MS,
            interpolator = DecelerateInterpolator(PRESS_DECELERATION)
        )
    }

    fun animateRelease(onEnd: () -> Unit = {}) {
        runAnimator(
            from = pressFraction.coerceIn(0f, 1f),
            to = 0f,
            durationMs = RELEASE_DURATION_MS,
            interpolator = OvershootInterpolator(RELEASE_OVERSHOOT),
            onEnd = {
                pressFraction = 0f
                onEnd()
            }
        )
    }

    private fun runAnimator(
        from: Float,
        to: Float,
        durationMs: Long,
        interpolator: Interpolator,
        onEnd: () -> Unit = {}
    ) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(from, to).apply {
            duration = durationMs
            this.interpolator = interpolator
            addUpdateListener { valueAnimator ->
                pressFraction = valueAnimator.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onEnd()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // A fraction of exactly zero means the key is released and nothing is on screen.
        if (pressFraction == 0f) {
            return
        }
        // The flat side (diameter) sits exactly insetPx from the chosen bezel edge at all times,
        // so the semicircle always touches the bezel. Negative inset pushes the flat side past
        // the edge toward the bezel. On press the semicircle shrinks inward toward the bezel
        // (its tip retreats), and on release it briefly grows past full before settling back.
        val size = sizePx * (1f - PRESS_SHRINK * pressFraction)
        val radius = size / 2f
        val cx = when (position) {
            KeyPressAnimationPosition.LEFT -> insetPx.toFloat() + radius
            KeyPressAnimationPosition.RIGHT -> width.toFloat() - insetPx.toFloat() - radius
        }
        val verticalFraction = verticalPositionPct / 100f
        var cy = height.toFloat() * verticalFraction
        val minY = radius
        val maxY = (height.toFloat() - radius).coerceAtLeast(minY)
        cy = cy.coerceIn(minY, maxY)

        keyPaint.color = color
        val path = Path().apply {
            val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            // Flat side faces the bezel: left bulges right (flat edge on the left), right bulges left.
            addArc(oval, if (position == KeyPressAnimationPosition.LEFT) -90f else 90f, 180f)
            close()
        }
        canvas.drawPath(path, keyPaint)
    }

    private companion object {
        const val PRESS_SHRINK = 0.06f
        const val PRESS_DURATION_MS = 90L
        const val RELEASE_DURATION_MS = 260L
        const val PRESS_DECELERATION = 2f
        const val RELEASE_OVERSHOOT = 2f
    }
}
