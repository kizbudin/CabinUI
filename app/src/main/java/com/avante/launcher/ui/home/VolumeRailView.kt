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
 * Tactile Material 3 Pastel Automotive Vertical Volume Fader (`0..100`) mapped to
 * `Settings.System "hcnhw/audio_amp_percentage"`.
 *
 * Features a recessed outer track shell with a crisp `1dp` hairline stroke, a `4dp`-inset inner
 * capsule clipped cleanly so low percentages (`1%–20%`) nest naturally inside the bottom bowl,
 * delicate `25% / 50% / 75%` glanceability ticks, an animated tactile grip pill, and subtle
 * haptic ticks every 5% during drag. Uses zero blur or shadow layers for 60 FPS on AC8257.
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

    private val strokeWidthPx = dpToPx(1f)
    private val halfStrokePx = strokeWidthPx * 0.5f
    private val innerInsetPx = dpToPx(4f)

    private val tickWidthPx = dpToPx(10f)
    private val tickHeightPx = dpToPx(1.5f)
    private val tickRadiusPx = tickHeightPx * 0.5f

    private val gripWidthRestPx = dpToPx(18f)
    private val gripWidthDragPx = dpToPx(24f)
    private val gripHeightRestPx = dpToPx(3.5f)
    private val gripHeightDragPx = dpToPx(4f)
    private val gripTopOffsetPx = dpToPx(8.5f)
    private val gripBottomMarginPx = dpToPx(7f)
    private val gripClearancePx = dpToPx(5f)
    private val minGripFillHeightPx = dpToPx(20f)
    private val topHighlightHeightPx = dpToPx(1.5f)
    private val minHighlightFillHeightPx = dpToPx(3f)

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

    private val topHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val tickAbovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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

        outerRect.set(0f, 0f, w.toFloat(), h.toFloat())
        outerStrokeRect.set(
            halfStrokePx,
            halfStrokePx,
            w - halfStrokePx,
            h - halfStrokePx
        )

        val inset = innerInsetPx.coerceAtMost(minOf(w, h) * 0.25f)
        innerRect.set(inset, inset, w - inset, h - inset)

        val innerRadius = innerRect.width() * 0.5f
        innerPillPath.reset()
        innerPillPath.addRoundRect(innerRect, innerRadius, innerRadius, Path.Direction.CW)

        rebuildShaders()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (outerRect.isEmpty || innerRect.isEmpty) return

        // 1. Recessed outer track shell + crisp 1dp hairline outline
        val outerRadius = outerRect.width() * 0.5f
        canvas.drawRoundRect(outerRect, outerRadius, outerRadius, outerFillPaint)

        val strokeRadius = outerStrokeRect.width() * 0.5f
        canvas.drawRoundRect(outerStrokeRect, strokeRadius, strokeRadius, outerStrokePaint)

        // 2. Clipped inner inset capsule (fill + micro-glow highlight + scale ticks + grip pill)
        val innerHeight = innerRect.height()
        val ratio = (animatedPercentage / 100f).coerceIn(0f, 1f)
        val fillHeight = innerHeight * ratio
        val fillTop = (innerRect.bottom - fillHeight).coerceIn(innerRect.top, innerRect.bottom)

        val showGrip = fillHeight >= minGripFillHeightPx
        val gripWidth = lerp(gripWidthRestPx, gripWidthDragPx, gripDragProgress)
        val gripHeight = lerp(gripHeightRestPx, gripHeightDragPx, gripDragProgress)
        val gripTop = (fillTop + gripTopOffsetPx).coerceAtMost(innerRect.bottom - gripHeight - gripBottomMarginPx)
        val gripCenterY = gripTop + gripHeight * 0.5f

        canvas.save()
        canvas.clipPath(innerPillPath)

        // Bottom-up active gradient fill cleanly clipped to the inner capsule bowl
        if (fillHeight > 0.5f) {
            applyActiveFillPaint()
            canvas.drawRect(
                innerRect.left,
                fillTop,
                innerRect.right,
                innerRect.bottom,
                fillPaint
            )

            // Subtle micro-glow inner top highlight along the top edge of the fill
            if (fillHeight >= minHighlightFillHeightPx) {
                canvas.drawRect(
                    innerRect.left,
                    fillTop,
                    innerRect.right,
                    (fillTop + topHighlightHeightPx).coerceAtMost(innerRect.bottom),
                    topHighlightPaint
                )
            }
        }

        // Delicate horizontal scale ticks at 25%, 50%, 75%
        val tickLeft = innerRect.centerX() - tickWidthPx * 0.5f
        val tickRight = tickLeft + tickWidthPx
        for (fraction in SCALE_TICK_FRACTIONS) {
            val tickCenterY = innerRect.bottom - innerHeight * fraction
            if (showGrip && abs(tickCenterY - gripCenterY) < gripClearancePx) {
                continue
            }
            val tickTop = tickCenterY - tickHeightPx * 0.5f
            tickRect.set(tickLeft, tickTop, tickRight, tickTop + tickHeightPx)
            val tickPaint = if (fillHeight > 0.5f && tickCenterY >= fillTop) {
                tickInsidePaint
            } else {
                tickAbovePaint
            }
            canvas.drawRoundRect(tickRect, tickRadiusPx, tickRadiusPx, tickPaint)
        }

        // Crisp tactile grip pill near the top of the active fill
        if (showGrip) {
            val gripLeft = innerRect.centerX() - gripWidth * 0.5f
            gripRect.set(gripLeft, gripTop, gripLeft + gripWidth, gripTop + gripHeight)
            val gripRadius = gripHeight * 0.5f
            canvas.drawRoundRect(gripRect, gripRadius, gripRadius, gripPaint)
        }

        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || height <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                levelAnimator?.cancel()
                levelAnimator = null
                setDraggingState(true)
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromTouchY(event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) {
                    levelAnimator?.cancel()
                    levelAnimator = null
                    setDraggingState(true)
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                updateFromTouchY(event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                updateFromTouchY(event.y)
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

    private fun updateFromTouchY(y: Float) {
        val top = if (!innerRect.isEmpty) innerRect.top else 0f
        val span = if (!innerRect.isEmpty && innerRect.height() > 0f) {
            innerRect.height()
        } else {
            height.toFloat()
        }
        val ratio = (1f - ((y - top) / span)).coerceIn(0f, 1f)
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
        topHighlightPaint.color = ColorUtils.setAlphaComponent(elevatedColor, 118)
        tickAbovePaint.color = ColorUtils.setAlphaComponent(onSurfaceVariantColor, 68)
        tickInsidePaint.color = ColorUtils.setAlphaComponent(elevatedColor, 76)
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

        val primaryBottom = ColorUtils.blendARGB(primaryColor, onPrimaryContainerColor, 0.14f)
        activeFillShader = LinearGradient(
            innerRect.centerX(),
            innerRect.top,
            innerRect.centerX(),
            innerRect.bottom,
            primaryColor,
            primaryBottom,
            Shader.TileMode.CLAMP
        )

        val errorBottom = ColorUtils.blendARGB(errorColor, onErrorContainerColor, 0.14f)
        mutedFillShader = LinearGradient(
            innerRect.centerX(),
            innerRect.top,
            innerRect.centerX(),
            innerRect.bottom,
            errorColor,
            errorBottom,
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
