package com.avante.launcher.ui.home

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.avante.launcher.R
import com.avante.launcher.ui.theme.PaletteColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tactile Material 3 Pastel Automotive Horizontal Volume Fader (`0..100`) mapped to
 * `Settings.System "hcnhw/audio_amp_percentage"`.
 *
 * Features a `42dp` touch zone centering a `22dp`-tall recessed outer capsule shell (`radius = 11dp`)
 * with a crisp `1dp` hairline stroke, a `3dp`-inset inner horizontal capsule (`radius = 8dp`)
 * clipping a smooth left-to-right 2-tone pastel gradient fill, delicate vertical `25% / 50% / 75%`
 * glanceability ticks, an animated vertical tactile grip pill near the fill's leading edge, and
 * subtle haptic ticks every 5% during drag. Uses zero blur or shadow layers for 60 FPS on AC8257.
 */
class VolumeRailView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var surfaceColor = ContextCompat.getColor(context, R.color.md_surface)
    private var elevatedColor = ContextCompat.getColor(context, R.color.md_surface_elevated)
    private var containerHighColor = ContextCompat.getColor(context, R.color.md_surface_container_high)
    private var outlineVariantColor = ContextCompat.getColor(context, R.color.md_outline_variant)
    private var primaryColor = ContextCompat.getColor(context, R.color.md_primary)
    private var onPrimaryContainerColor = ContextCompat.getColor(context, R.color.md_on_primary_container)
    private var errorColor = ContextCompat.getColor(context, R.color.md_error)
    private var onErrorContainerColor = ContextCompat.getColor(context, R.color.md_on_error_container)
    private var onSurfaceVariantColor = ContextCompat.getColor(context, R.color.md_on_surface_variant)

    private val visibleTrackHeightPx = dpToPx(22f)
    private val strokeWidthPx = dpToPx(1f)
    private val halfStrokePx = strokeWidthPx * 0.5f
    private val innerInsetPx = dpToPx(3f)

    private val tickWidthPx = dpToPx(1.5f)
    private val tickHeightPx = dpToPx(8f)
    private val tickRadiusPx = tickWidthPx * 0.5f

    private val gripWidthRestPx = dpToPx(3.5f)
    private val gripWidthDragPx = dpToPx(4f)
    private val gripHeightRestPx = dpToPx(12f)
    private val gripHeightDragPx = dpToPx(15f)
    private val gripRightOffsetPx = dpToPx(6.5f)
    private val gripLeftMarginPx = dpToPx(6f)
    private val gripClearancePx = dpToPx(6f)
    private val minGripFillWidthPx = dpToPx(20f)

    private val rightHighlightWidthPx = dpToPx(1.5f)
    private val minHighlightFillWidthPx = dpToPx(4f)

    private val outerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val rightHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val tickUnfilledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val tickInsidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outerRect = RectF()
    private val outerStrokeRect = RectF()
    private val innerRect = RectF()
    private val innerPillPath = Path()
    private val fillRect = RectF()
    private val fillPillPath = Path()
    private val tickRect = RectF()
    private val gripRect = RectF()

    private var activeFillShader: LinearGradient? = null
    private var mutedFillShader: LinearGradient? = null

    private var currentPercentage = 90
    private var animatedPercentage = 90f
    private var isMuted = false
    private var isDragging = false
    private var gripDragProgress = 0f

    private var levelAnimator: ValueAnimator? = null
    private var gripAnimator: ValueAnimator? = null

    var onVolumeChangeListener: ((percentage: Int, fromUser: Boolean) -> Unit)? = null
    var onDragEndListener: ((finalPercentage: Int) -> Unit)? = null
    var onDragStateListener: ((isDragging: Boolean) -> Unit)? = null

    init {
        isHapticFeedbackEnabled = true
        updatePaintColors()
    }

    fun applyPalette(colors: PaletteColors) {
        surfaceColor = colors.surface
        elevatedColor = colors.elevated
        containerHighColor = colors.containerHigh
        outlineVariantColor = colors.outlineVariant
        primaryColor = colors.primary
        onPrimaryContainerColor = colors.onPrimaryContainer
        errorColor = colors.error
        onErrorContainerColor = colors.onErrorContainer
        onSurfaceVariantColor = colors.onSurfaceVariant

        updatePaintColors()
        rebuildShaders()
        invalidate()
    }

    fun setVolume(percentage: Int, muted: Boolean, animate: Boolean = true) {
        val clamped = percentage.coerceIn(0, 100)
        isMuted = muted
        applyActiveFillPaint()

        if (isDragging) {
            invalidate()
            return
        }

        if (clamped == currentPercentage && levelAnimator == null) {
            invalidate()
            return
        }
        currentPercentage = clamped

        if (!animate || !isLaidOut) {
            levelAnimator?.cancel()
            levelAnimator = null
            animatedPercentage = clamped.toFloat()
            invalidate()
            return
        }

        levelAnimator?.cancel()
        val start = animatedPercentage
        levelAnimator = ValueAnimator.ofFloat(start, clamped.toFloat()).apply {
            duration = LEVEL_ANIM_DURATION_MS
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

        val trackHeight = visibleTrackHeightPx.coerceAtMost(h.toFloat())
        val outerTop = (h - trackHeight) * 0.5f
        val outerBottom = outerTop + trackHeight

        outerRect.set(0f, outerTop, w.toFloat(), outerBottom)
        outerStrokeRect.set(
            halfStrokePx,
            outerTop + halfStrokePx,
            w - halfStrokePx,
            outerBottom - halfStrokePx
        )

        val inset = innerInsetPx.coerceAtMost(minOf(w.toFloat(), trackHeight) * 0.25f)
        innerRect.set(
            inset,
            outerTop + inset,
            w - inset,
            outerBottom - inset
        )

        val innerRadius = innerRect.height() * 0.5f
        innerPillPath.reset()
        innerPillPath.addRoundRect(innerRect, innerRadius, innerRadius, Path.Direction.CW)

        rebuildShaders()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (outerRect.isEmpty || innerRect.isEmpty) return

        // 1. Centered 22dp recessed outer capsule track + crisp 1dp hairline outline
        val outerRadius = outerRect.height() * 0.5f
        canvas.drawRoundRect(outerRect, outerRadius, outerRadius, outerFillPaint)

        val strokeRadius = outerStrokeRect.height() * 0.5f
        canvas.drawRoundRect(outerStrokeRect, strokeRadius, strokeRadius, outerStrokePaint)

        // 2. Clipped 3dp-inset inner horizontal capsule (fill + right-edge highlight + ticks + grip)
        val innerWidth = innerRect.width()
        val innerRadius = innerRect.height() * 0.5f
        val ratio = (animatedPercentage / 100f).coerceIn(0f, 1f)
        val fillWidth = innerWidth * ratio
        val fillRight = (innerRect.left + fillWidth).coerceIn(innerRect.left, innerRect.right)

        val showGrip = fillWidth >= minGripFillWidthPx
        val gripWidth = lerp(gripWidthRestPx, gripWidthDragPx, gripDragProgress)
        val gripHeight = lerp(gripHeightRestPx, gripHeightDragPx, gripDragProgress)
        val gripRight = (fillRight - gripRightOffsetPx)
            .coerceAtLeast(innerRect.left + gripLeftMarginPx + gripWidth)
            .coerceAtMost(innerRect.right - gripRightOffsetPx)
        val gripLeft = gripRight - gripWidth
        val gripCenterX = gripLeft + gripWidth * 0.5f

        canvas.save()
        canvas.clipPath(innerPillPath)

        // Left-to-right 2-tone pastel gradient fill cleanly clipped to the inner capsule
        if (fillWidth > 0.5f) {
            applyActiveFillPaint()
            fillRect.set(innerRect.left, innerRect.top, fillRight, innerRect.bottom)
            fillPillPath.reset()
            fillPillPath.addRoundRect(fillRect, innerRadius, innerRadius, Path.Direction.CW)
            canvas.drawPath(fillPillPath, fillPaint)

            // Subtle 1.5dp right-edge highlight along the leading edge of the fill
            if (fillWidth >= minHighlightFillWidthPx) {
                canvas.save()
                canvas.clipPath(fillPillPath)
                canvas.drawRect(
                    (fillRight - rightHighlightWidthPx).coerceAtLeast(innerRect.left),
                    innerRect.top,
                    fillRight,
                    innerRect.bottom,
                    rightHighlightPaint
                )
                canvas.restore()
            }
        }

        // Delicate vertical scale ticks at 25%, 50%, 75% (1.5dp × 8dp)
        val tickTop = innerRect.centerY() - tickHeightPx * 0.5f
        val tickBottom = tickTop + tickHeightPx
        for (fraction in SCALE_TICK_FRACTIONS) {
            val tickCenterX = innerRect.left + innerWidth * fraction
            if (showGrip && abs(tickCenterX - gripCenterX) < gripClearancePx) {
                continue
            }
            val tickLeft = tickCenterX - tickWidthPx * 0.5f
            tickRect.set(tickLeft, tickTop, tickLeft + tickWidthPx, tickBottom)
            val tickPaint = if (fillWidth > 0.5f && tickCenterX <= fillRight) {
                tickInsidePaint
            } else {
                tickUnfilledPaint
            }
            canvas.drawRoundRect(tickRect, tickRadiusPx, tickRadiusPx, tickPaint)
        }

        // Crisp vertical tactile grip pill near the right edge of the active fill
        if (showGrip) {
            val gripTop = innerRect.centerY() - gripHeight * 0.5f
            gripRect.set(gripLeft, gripTop, gripRight, gripTop + gripHeight)
            val gripRadius = gripWidth * 0.5f
            canvas.drawRoundRect(gripRect, gripRadius, gripRadius, gripPaint)
        }

        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || width <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                levelAnimator?.cancel()
                levelAnimator = null
                setDraggingState(true)
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromTouchX(event.x)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) {
                    levelAnimator?.cancel()
                    levelAnimator = null
                    setDraggingState(true)
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                updateFromTouchX(event.x)
                return true
            }
            MotionEvent.ACTION_UP -> {
                updateFromTouchX(event.x)
                setDraggingState(false)
                parent?.requestDisallowInterceptTouchEvent(false)
                onDragEndListener?.invoke(currentPercentage)
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                setDraggingState(false)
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
        levelAnimator?.cancel()
        levelAnimator = null
        gripAnimator?.cancel()
        gripAnimator = null
        super.onDetachedFromWindow()
    }

    private fun setDraggingState(dragging: Boolean) {
        if (isDragging == dragging) return
        isDragging = dragging
        animateGripExpansion(dragging)
        onDragStateListener?.invoke(dragging)
    }

    private fun animateGripExpansion(expanded: Boolean) {
        gripAnimator?.cancel()
        val target = if (expanded) 1f else 0f
        if (!isLaidOut) {
            gripDragProgress = target
            invalidate()
            return
        }
        gripAnimator = ValueAnimator.ofFloat(gripDragProgress, target).apply {
            duration = GRIP_ANIM_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                gripDragProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun updateFromTouchX(x: Float) {
        val left = if (!innerRect.isEmpty) innerRect.left else 0f
        val span = if (!innerRect.isEmpty && innerRect.width() > 0f) {
            innerRect.width()
        } else {
            width.toFloat()
        }
        val ratio = ((x - left) / span).coerceIn(0f, 1f)
        val pct = (ratio * 100f).roundToInt().coerceIn(0, 100)
        animatedPercentage = pct.toFloat()
        invalidate()
        if (pct != currentPercentage) {
            val previousPct = currentPercentage
            currentPercentage = pct
            if (crossedMultipleOfFive(previousPct, pct)) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            onVolumeChangeListener?.invoke(pct, true)
        }
    }

    private fun crossedMultipleOfFive(previousPct: Int, newPct: Int): Boolean {
        return if (newPct > previousPct) {
            (newPct / HAPTIC_STEP) > (previousPct / HAPTIC_STEP)
        } else {
            ((newPct + HAPTIC_STEP - 1) / HAPTIC_STEP) < ((previousPct + HAPTIC_STEP - 1) / HAPTIC_STEP)
        }
    }

    private fun updatePaintColors() {
        outerFillPaint.color = ColorUtils.blendARGB(containerHighColor, surfaceColor, 0.25f)
        outerStrokePaint.color = outlineVariantColor
        rightHighlightPaint.color = ColorUtils.setAlphaComponent(elevatedColor, 118)
        tickUnfilledPaint.color = ColorUtils.setAlphaComponent(onSurfaceVariantColor, 72)
        tickInsidePaint.color = ColorUtils.setAlphaComponent(elevatedColor, 108)
        gripPaint.color = ColorUtils.setAlphaComponent(elevatedColor, 235)
        applyActiveFillPaint()
    }

    private fun rebuildShaders() {
        if (innerRect.isEmpty) {
            activeFillShader = null
            mutedFillShader = null
            applyActiveFillPaint()
            return
        }

        val primaryStart = ColorUtils.blendARGB(primaryColor, onPrimaryContainerColor, 0.14f)
        activeFillShader = LinearGradient(
            innerRect.left,
            innerRect.centerY(),
            innerRect.right,
            innerRect.centerY(),
            primaryStart,
            primaryColor,
            Shader.TileMode.CLAMP
        )

        val errorStart = ColorUtils.blendARGB(errorColor, onErrorContainerColor, 0.14f)
        mutedFillShader = LinearGradient(
            innerRect.left,
            innerRect.centerY(),
            innerRect.right,
            innerRect.centerY(),
            errorStart,
            errorColor,
            Shader.TileMode.CLAMP
        )

        applyActiveFillPaint()
    }

    private fun applyActiveFillPaint() {
        fillPaint.color = if (isMuted) errorColor else primaryColor
        fillPaint.shader = if (isMuted) mutedFillShader else activeFillShader
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float {
        return start + (end - start) * fraction
    }

    private fun dpToPx(dp: Float): Float = dp * resources.displayMetrics.density

    companion object {
        private const val LEVEL_ANIM_DURATION_MS = 80L
        private const val GRIP_ANIM_DURATION_MS = 120L
        private const val HAPTIC_STEP = 5
        private val SCALE_TICK_FRACTIONS = floatArrayOf(0.25f, 0.50f, 0.75f)
    }
}
