package com.avante.launcher.ui.home

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.avante.launcher.R
import com.avante.launcher.ui.theme.PaletteColors
import kotlin.math.roundToInt

/**
 * RHD / LHD side-edge vertical chunky pill volume slider (`0..100`) mapped to
 * `Settings.System "hcnhw/audio_amp_percentage"`. Supports touch tap & vertical drag.
 */
class VolumeRailView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.md_surface_container_high)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.md_primary)
    }

    private val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.volume_grip)
    }

    private var primaryColor = ContextCompat.getColor(context, R.color.md_primary)
    private var errorColor = ContextCompat.getColor(context, R.color.md_error)

    private val pillPath = Path()
    private val trackRect = RectF()
    private val fillRect = RectF()
    private val gripRect = RectF()

    private val gripWidthPx = dpToPx(20f)
    private val gripHeightPx = dpToPx(4f)
    private val gripTopOffsetPx = dpToPx(10f)
    private val minGripFillHeightPx = dpToPx(22f)

    private var currentPercentage = 90
    private var animatedPercentage = 90f
    private var isMuted = false
    private var isDragging = false
    private var animator: ValueAnimator? = null

    var onVolumeChangeListener: ((percentage: Int, fromUser: Boolean) -> Unit)? = null
    var onDragEndListener: ((finalPercentage: Int) -> Unit)? = null

    fun applyPalette(colors: PaletteColors) {
        trackPaint.color = colors.containerHigh
        primaryColor = colors.primary
        errorColor = colors.error
        fillPaint.color = if (isMuted) errorColor else primaryColor
        gripPaint.color = ColorUtils.setAlphaComponent(colors.elevated, 216)
        invalidate()
    }

    fun setVolume(percentage: Int, muted: Boolean, animate: Boolean = true) {
        val clamped = percentage.coerceIn(0, 100)
        isMuted = muted
        fillPaint.color = if (muted) errorColor else primaryColor

        if (isDragging) {
            invalidate()
            return
        }

        if (clamped == currentPercentage && animator == null) {
            invalidate()
            return
        }
        currentPercentage = clamped

        if (!animate || !isLaidOut) {
            animator?.cancel()
            animator = null
            animatedPercentage = clamped.toFloat()
            invalidate()
            return
        }

        animator?.cancel()
        val start = animatedPercentage
        animator = ValueAnimator.ofFloat(start, clamped.toFloat()).apply {
            duration = ANIM_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                animatedPercentage = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        trackRect.set(0f, 0f, w.toFloat(), h.toFloat())
        val radius = w * 0.5f
        pillPath.reset()
        pillPath.addRoundRect(trackRect, radius, radius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (trackRect.isEmpty) return

        val radius = width * 0.5f
        canvas.save()
        canvas.clipPath(pillPath)

        // Track background
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint)

        // Bottom-up fill
        val ratio = (animatedPercentage / 100f).coerceIn(0f, 1f)
        val fillHeight = height * ratio
        if (fillHeight > 0.5f) {
            val fillTop = (height - fillHeight).coerceIn(0f, height.toFloat())
            fillRect.set(0f, fillTop, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(fillRect, radius, radius, fillPaint)

            if (fillHeight >= minGripFillHeightPx) {
                val gripLeft = (width - gripWidthPx) * 0.5f
                val gripTop = fillTop + gripTopOffsetPx
                gripRect.set(gripLeft, gripTop, gripLeft + gripWidthPx, gripTop + gripHeightPx)
                val gripRadius = gripHeightPx * 0.5f
                canvas.drawRoundRect(gripRect, gripRadius, gripRadius, gripPaint)
            }
        }

        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || height <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDragging = true
                animator?.cancel()
                animator = null
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromTouchY(event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) {
                    isDragging = true
                    animator?.cancel()
                    animator = null
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                updateFromTouchY(event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                updateFromTouchY(event.y)
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                onDragEndListener?.invoke(currentPercentage)
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                onDragEndListener?.invoke(currentPercentage)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    private fun updateFromTouchY(y: Float) {
        val ratio = (1f - (y / height.toFloat())).coerceIn(0f, 1f)
        val pct = (ratio * 100f).roundToInt().coerceIn(0, 100)
        animatedPercentage = pct.toFloat()
        invalidate()
        if (pct != currentPercentage) {
            currentPercentage = pct
            onVolumeChangeListener?.invoke(pct, true)
        }
    }

    private fun dpToPx(dp: Float): Float = dp * resources.displayMetrics.density

    companion object {
        private const val ANIM_DURATION_MS = 80L
    }
}
