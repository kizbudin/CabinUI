package com.avante.launcher.ui.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.avante.launcher.R
import com.avante.launcher.ui.theme.PaletteColors
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Lightweight 60 FPS Canvas arc speedometer (`0..160 km/h`, `240°` sweep from `150°`)
 * matching the Open Canvas M3 Pastel cockpit geometry (no Alt/Trip clutter).
 */
class SpeedometerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val strokeWidthPx = resources.getDimension(R.dimen.speedometer_stroke_width)
    private val maxWidthPx = resources.getDimension(R.dimen.speedometer_max_width)
    private val arcRect = RectF()
    private val interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = strokeWidthPx
        color = ContextCompat.getColor(context, R.color.md_surface_container_high)
    }

    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = strokeWidthPx
        color = ContextCompat.getColor(context, R.color.md_primary)
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.md_primary)
    }

    private val majorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dpToPx(2f)
        color = ContextCompat.getColor(context, R.color.md_on_surface_variant)
    }

    private val minorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dpToPx(1.4f)
        color = ContextCompat.getColor(context, R.color.md_outline_variant)
    }

    private var maxSpeedKmh = DEFAULT_MAX_SPEED
    private var animatedSpeed = 0f
    private var targetSpeed = 0f
    private var speedAnimator: ValueAnimator? = null
    private var arcCenterX = 0f
    private var arcCenterY = 0f
    private var arcRadius = 0f

    fun setMaxSpeed(maxKmh: Float) {
        maxSpeedKmh = maxKmh.coerceAtLeast(1f)
        invalidate()
    }

    fun applyPalette(colors: PaletteColors) {
        trackPaint.color = colors.containerHigh
        activePaint.color = colors.primary
        dotPaint.color = colors.primary
        majorTickPaint.color = colors.onSurfaceVariant
        minorTickPaint.color = colors.outlineVariant
        invalidate()
    }

    fun setSpeed(speedKmh: Float, animate: Boolean = true) {
        val clamped = speedKmh.coerceIn(0f, maxSpeedKmh)
        if (clamped == targetSpeed && speedAnimator == null) return
        targetSpeed = clamped

        if (!animate || !isLaidOut) {
            speedAnimator?.cancel()
            speedAnimator = null
            animatedSpeed = clamped
            invalidate()
            return
        }

        speedAnimator?.cancel()
        val start = animatedSpeed
        speedAnimator = ValueAnimator.ofFloat(start, clamped).apply {
            duration = ANIMATION_DURATION_MS
            interpolator = this@SpeedometerView.interpolator
            addUpdateListener { anim ->
                animatedSpeed = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        // Proportional to prototype viewBox 200x185: cx=100 (0.50), cy=102 (0.55), r=78
        val effectiveW = min(w.toFloat(), maxWidthPx)
        arcCenterX = w * 0.5f
        arcCenterY = h * 0.55f
        val maxRByWidth = (effectiveW - strokeWidthPx) * 0.42f
        val maxRByHeight = (h - strokeWidthPx) * 0.48f
        arcRadius = min(maxRByWidth, maxRByHeight).coerceAtLeast(1f)

        arcRect.set(
            arcCenterX - arcRadius,
            arcCenterY - arcRadius,
            arcCenterX + arcRadius,
            arcCenterY + arcRadius
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (arcRect.isEmpty || arcRadius <= 0f) return

        // 1. Background arc track
        canvas.drawArc(arcRect, START_ANGLE_DEG, SWEEP_ANGLE_DEG, false, trackPaint)

        // 2. Scale ticks every 20 km/h (0..160)
        val majorLen = dpToPx(10f)
        val minorLen = dpToPx(5.5f)
        val tickOuterOffset = dpToPx(5f)
        var v = 0
        while (v <= maxSpeedKmh.toInt()) {
            val isMajor = v % 40 == 0
            val angleRad = Math.toRadians((START_ANGLE_DEG + (v / maxSpeedKmh) * SWEEP_ANGLE_DEG).toDouble())
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            val outerR = arcRadius - tickOuterOffset
            val innerR = outerR - if (isMajor) majorLen else minorLen
            canvas.drawLine(
                arcCenterX + innerR * cosA,
                arcCenterY + innerR * sinA,
                arcCenterX + outerR * cosA,
                arcCenterY + outerR * sinA,
                if (isMajor) majorTickPaint else minorTickPaint
            )
            v += 20
        }

        // 3. Active speed arc + terminal dot
        val progress = (animatedSpeed / maxSpeedKmh).coerceIn(0f, 1f)
        val activeSweep = SWEEP_ANGLE_DEG * progress
        if (activeSweep > 0.4f) {
            canvas.drawArc(arcRect, START_ANGLE_DEG, activeSweep, false, activePaint)
        }

        val endAngleRad = Math.toRadians((START_ANGLE_DEG + activeSweep).toDouble())
        val dotX = arcCenterX + arcRadius * cos(endAngleRad).toFloat()
        val dotY = arcCenterY + arcRadius * sin(endAngleRad).toFloat()
        dotPaint.alpha = if (animatedSpeed > 0.5f) 255 else 102
        canvas.drawCircle(dotX, dotY, strokeWidthPx * 0.48f, dotPaint)
    }

    override fun onDetachedFromWindow() {
        speedAnimator?.cancel()
        speedAnimator = null
        super.onDetachedFromWindow()
    }

    private fun dpToPx(dp: Float): Float = dp * resources.displayMetrics.density

    companion object {
        private const val START_ANGLE_DEG = 150f
        private const val SWEEP_ANGLE_DEG = 240f
        private const val DEFAULT_MAX_SPEED = 160f
        private const val ANIMATION_DURATION_MS = 440L
    }
}
