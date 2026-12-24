package com.avante.launcher.ui.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import androidx.core.graphics.ColorUtils
import com.avante.launcher.data.model.CaliperColor
import com.avante.launcher.data.model.LightsMode
import com.avante.launcher.data.model.WeatherCondition
import com.avante.launcher.data.model.WheelStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure-Canvas Nissan March (K13) Abu Metalik studio showcase with:
 * - Proportional scaling from the 600x186 prototype stage (facing right)
 * - Zero-slip forward rolling wheel & road translation physics (no stroke-dashoffset)
 * - Stationary brake discs & calipers (drawn before rotating wheel spokes)
 * - 30fps-capped lightweight weather FX behind the car with auto-pause support
 * - Zero BlurMaskFilter, RenderEffect, or shadowLayer blur
 */
class MarchShowcaseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // State fields
    private var targetSpeedKmh: Float = 0f
    private var currentSpeedKmh: Float = 0f
    private var weather: WeatherCondition = WeatherCondition.SUNNY
    private var wheelStyle: WheelStyle = WheelStyle.TE37
    private var caliperColor: CaliperColor = CaliperColor.RED
    private var lightsMode: LightsMode = LightsMode.AUTO
    private var isDarkTheme: Boolean = false
    private var weatherAnimEnabled: Boolean = true
    private var isPaused: Boolean = false

    // Physics state
    private var roadOffset: Float = 0f
    private var bgOffset: Float = 0f
    private var fgOffset: Float = 0f
    private var airOffset: Float = 0f
    private var wheelDeg: Float = 0f
    private var bouncePhase: Float = 0f

    // 30fps-capped weather state
    private var cloudOffset: Float = 0f
    private var sunPulsePhase: Float = 0f
    private var lastFrameNanos: Long = 0L
    private var lastWeatherNanos: Long = 0L
    private var isChoreographerRunning: Boolean = false

    private data class RainDrop(
        var x: Float,
        var y: Float,
        val len: Float,
        val speed: Float
    )

    private data class SplashTick(
        val x: Float,
        var life: Float
    )

    private val rainDrops = Array(RAIN_COUNT) { i ->
        RainDrop(
            x = (i * 23.7f + (i % 5) * 11f) % SCENE_WIDTH,
            y = (i * 19.3f) % ROAD_Y,
            len = 10f + (i % 4) * 3f,
            speed = 240f + (i % 5) * 32f
        )
    }

    private val splashTicks = Array(SPLASH_COUNT) { i ->
        SplashTick(
            x = 30f + i * 56f,
            life = (i * 0.27f) % 1f
        )
    }

    // Viewport transform cache
    private var renderScale: Float = 1f
    private var renderOffsetX: Float = 0f
    private var renderOffsetY: Float = 0f
    private val stageRect = RectF(0f, 0f, SCENE_WIDTH, SCENE_HEIGHT)
    private val shadowRect = RectF()
    private val scratchRect = RectF()

    // Theme-resolved palette colors (zero pure #FFFFFF or #000000)
    private var roadBaseColor: Int = 0x141E2622
    private var roadDashColor: Int = 0x571E2622
    private var roadCurbColor: Int = 0x291E2622
    private var roadEdgeColor: Int = 0x1C1D2420
    private var floorShadowColor: Int = 0x2B161C19
    private var tireShadowColor: Int = 0x6B0E1210
    private var sunOuterColor: Int = 0xFFFCE5D8.toInt()
    private var sunInnerColor: Int = 0xFFD48257.toInt()
    private var cloudBaseColor: Int = 0xFF7A857F.toInt()
    private var rainBaseColor: Int = 0xFF6B74B8.toInt()
    private var airflowBaseColor: Int = 0xFF7A857F.toInt()

    // Pre-allocated Paints
    private val solidFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val solidStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.35f
    }
    private val splashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.2f
    }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            0f, 16f, 0f, 147f,
            intArrayOf(
                0xFFA8B2BC.toInt(),
                0xFF8E9699.toInt(),
                0xFF6E777B.toInt(),
                0xFF4E565A.toInt(),
                0xFF252B31.toInt()
            ),
            floatArrayOf(0f, 0.25f, 0.50f, 0.76f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val bodyOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = 0x38F2F5F7
    }
    private val clearcoatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.2f
        shader = LinearGradient(
            118f, 84f, 462f, 84f,
            intArrayOf(0x0FF4F7F9, 0x70F4F7F9, 0x33F4F7F9, 0x0AF4F7F9),
            floatArrayOf(0f, 0.32f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val roofHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.6f
        color = 0x6BF4F7F9
    }
    private val glassFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glassStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        color = 0xFF131619.toInt()
    }
    private val shutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
        color = 0x730E1216
    }

    // Wheel & brake Paints
    private val rotorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            0f, 0f, 18f,
            intArrayOf(0xFF3E454C.toInt(), 0xFF8B949C.toInt(), 0xFF565F67.toInt()),
            floatArrayOf(0f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val rotorSlotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.9f
        color = 0x29F2F5F7
        pathEffect = DashPathEffect(floatArrayOf(1.5f, 3.2f), 0f)
    }
    private val caliperFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = caliperColor.argbHex
    }
    private val caliperStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
        color = 0x730D1114
    }
    private val rimGradient = LinearGradient(
        -24f, -24f, 24f, 24f,
        intArrayOf(0xFFF2F5F7.toInt(), 0xFFC3CBD2.toInt(), 0xFF6B747D.toInt()),
        floatArrayOf(0f, 0.52f, 1f),
        Shader.TileMode.CLAMP
    )
    private val rimLipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
        shader = rimGradient
    }
    private val spokeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = rimGradient
    }
    private val spokeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.4f
        color = 0xFF5D666F.toInt()
    }
    private val hubFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = rimGradient
    }
    private val wheelSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            -7.2f, -9.6f, 31.2f,
            intArrayOf(0x29F4F7F9, 0x00F4F7F9, 0x1F0D1114),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    // Lighting Paints
    private val headlightBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            512f, 110f, 600f, 110f,
            intArrayOf(0xA6FFF5D6.toInt(), 0x2EEBF5FF, 0x00EBF5FF),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val taillightHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            96f, 100f, 24f,
            intArrayOf(0xCCD86A6A.toInt(), 0x55F2A2A2, 0x00F2A2A2),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    // Pre-built Car & Wheel Paths
    private val spoilerPath = Path().apply {
        moveTo(122f, 47f)
        cubicTo(114f, 43f, 106f, 41f, 98f, 44f)
        cubicTo(104f, 49f, 114f, 52f, 126f, 53f)
        close()
    }

    private val bodyPath = Path().apply {
        moveTo(98f, 142f)
        cubicTo(88f, 139f, 84f, 128f, 88f, 112f)
        cubicTo(91f, 98f, 94f, 84f, 102f, 71f)
        cubicTo(116f, 49f, 139f, 32f, 170f, 25f)
        cubicTo(209f, 16f, 260f, 15f, 302f, 20f)
        cubicTo(344f, 25f, 376f, 40f, 404f, 62f)
        cubicTo(434f, 65f, 470f, 70f, 500f, 83f)
        cubicTo(516f, 90f, 527f, 104f, 530f, 122f)
        cubicTo(531f, 135f, 524f, 146f, 510f, 147f)
        lineTo(467f, 147f)
        arcTo(RectF(393f, 110f, 467f, 184f), 0f, -180f, false)
        lineTo(199f, 147f)
        arcTo(RectF(125f, 110f, 199f, 184f), 0f, -180f, false)
        close()
    }

    private val sideSkirtPath = Path().apply {
        moveTo(199f, 138f)
        lineTo(393f, 138f)
        lineTo(391f, 147f)
        lineTo(201f, 147f)
        close()
    }

    private val bumperIntakePath = Path().apply {
        moveTo(504f, 135f)
        lineTo(526f, 132f)
        cubicTo(525f, 140f, 519f, 146f, 506f, 146f)
        close()
    }

    private val shoulderHighlightPath = Path().apply {
        moveTo(118f, 92f)
        cubicTo(206f, 76f, 332f, 74f, 462f, 84f)
    }

    private val roofHighlightPath = Path().apply {
        moveTo(182f, 26f)
        cubicTo(228f, 18f, 278f, 18f, 322f, 25f)
    }

    private val glassPath = Path().apply {
        moveTo(134f, 62f)
        cubicTo(158f, 34f, 206f, 23f, 270f, 24f)
        cubicTo(316f, 25f, 354f, 38f, 381f, 62f)
        cubicTo(384f, 65f, 381f, 69f, 375f, 69f)
        lineTo(140f, 69f)
        cubicTo(134f, 69f, 130f, 66f, 134f, 62f)
        close()
    }

    private val glassSheen1Path = Path().apply {
        moveTo(176f, 70f)
        lineTo(208f, 26f)
        lineTo(230f, 24f)
        lineTo(196f, 70f)
        close()
    }

    private val glassSheen2Path = Path().apply {
        moveTo(298f, 70f)
        lineTo(328f, 30f)
        lineTo(346f, 35f)
        lineTo(316f, 70f)
        close()
    }

    private val bPillarPath = Path().apply {
        moveTo(256f, 23f)
        lineTo(270f, 23f)
        lineTo(265f, 70f)
        lineTo(250f, 70f)
        close()
    }

    private val fenderShutlinePath = Path().apply {
        moveTo(375f, 69f)
        cubicTo(378f, 90f, 375f, 114f, 366f, 138f)
    }

    private val sideMirrorPath = Path().apply {
        moveTo(360f, 62f)
        cubicTo(368f, 55f, 382f, 57f, 386f, 66f)
        cubicTo(382f, 72f, 368f, 74f, 360f, 70f)
        close()
    }

    private val headlightPath = Path().apply {
        moveTo(464f, 81f)
        cubicTo(484f, 78f, 507f, 85f, 515f, 98f)
        cubicTo(505f, 105f, 482f, 103f, 465f, 95f)
        cubicTo(459f, 92f, 459f, 84f, 464f, 81f)
        close()
    }

    private val taillightPath = Path().apply {
        moveTo(93f, 81f)
        cubicTo(103f, 78f, 112f, 81f, 116f, 93f)
        cubicTo(116f, 105f, 107f, 111f, 92f, 111f)
        cubicTo(90f, 100f, 90f, 90f, 93f, 81f)
        close()
    }

    private val headlightBeamPath = Path().apply {
        moveTo(512f, 98f)
        lineTo(600f, 72f)
        lineTo(600f, 148f)
        lineTo(512f, 118f)
        close()
    }

    private val frontCaliperPath = Path().apply {
        arcTo(RectF(-22f, -22f, 22f, 22f), 206.57f, 41.63f, true)
        lineTo(-5f, -13f)
        arcTo(RectF(-14f, -14f, 14f, 14f), 248.96f, -44.18f, false)
        close()
    }

    private val rearCaliperPath = Path().apply {
        arcTo(RectF(-22f, -22f, 22f, 22f), 291.80f, 41.63f, true)
        lineTo(13f, -6f)
        arcTo(RectF(-14f, -14f, 14f, 14f), 335.22f, -44.18f, false)
        close()
    }

    private val treadNotchesPath = buildTreadNotchesPath()
    private val te37SpokePath = buildRotatedPolyPath(
        floatArrayOf(0f, 60f, 120f, 180f, 240f, 300f),
        floatArrayOf(-2.7f, -3f, 2.7f, -3f, 3.9f, -21.5f, -3.9f, -21.5f)
    )
    private val rpf1SpokePath = buildRotatedPolyPath(
        floatArrayOf(0f, 60f, 120f, 180f, 240f, 300f),
        floatArrayOf(-3.3f, -4.2f, -1.3f, -4.2f, -1.9f, -21.2f, -4.1f, -21.2f),
        floatArrayOf(1.3f, -4.2f, 3.3f, -4.2f, 4.1f, -21.2f, 1.9f, -21.2f)
    )
    private val workSpokePath = buildRotatedPolyPath(
        floatArrayOf(0f, 36f, 72f, 108f, 144f, 180f, 216f, 252f, 288f, 324f),
        floatArrayOf(-1.5f, -4f, 1.5f, -4f, 1.8f, -21.5f, -1.8f, -21.5f)
    )

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!shouldRunLoop()) {
                isChoreographerRunning = false
                return
            }

            val dt = if (lastFrameNanos == 0L) {
                0f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, MAX_DT_SEC)
            }
            lastFrameNanos = frameTimeNanos

            val physicsUpdated = updatePhysics(dt)
            var weatherUpdated = false

            if (weatherAnimEnabled && (lastWeatherNanos == 0L || frameTimeNanos - lastWeatherNanos >= WEATHER_FRAME_INTERVAL_NS)) {
                val wDt = if (lastWeatherNanos == 0L) {
                    0.033f
                } else {
                    ((frameTimeNanos - lastWeatherNanos) / 1_000_000_000f).coerceIn(0f, MAX_WEATHER_DT_SEC)
                }
                lastWeatherNanos = frameTimeNanos
                updateWeatherFx(wDt)
                weatherUpdated = true
            }

            if (physicsUpdated || weatherUpdated) {
                invalidate()
            }

            if (shouldRunLoop()) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                isChoreographerRunning = false
            }
        }
    }

    init {
        applyThemePalette(isDarkTheme)
    }

    /**
     * Updates the showcase vehicle, lighting, wheel/caliper customization, and weather animation state.
     */
    fun updateState(
        speedKmh: Float,
        weather: WeatherCondition,
        wheelStyle: WheelStyle,
        caliperColor: CaliperColor,
        lightsMode: LightsMode,
        isDarkTheme: Boolean,
        weatherAnimEnabled: Boolean
    ) {
        val clampedSpeed = speedKmh.coerceIn(0f, MAX_SPEED_KMH)
        val themeChanged = this.isDarkTheme != isDarkTheme
        val visualChanged = themeChanged ||
            this.weather != weather ||
            this.wheelStyle != wheelStyle ||
            this.caliperColor != caliperColor ||
            this.lightsMode != lightsMode ||
            this.weatherAnimEnabled != weatherAnimEnabled

        this.targetSpeedKmh = clampedSpeed
        this.weather = weather
        this.wheelStyle = wheelStyle
        this.caliperColor = caliperColor
        this.lightsMode = lightsMode
        this.isDarkTheme = isDarkTheme
        this.weatherAnimEnabled = weatherAnimEnabled

        caliperFillPaint.color = caliperColor.argbHex
        if (themeChanged) {
            applyThemePalette(isDarkTheme)
        }

        if (!isLaidOut) {
            currentSpeedKmh = clampedSpeed
        }

        syncAnimationLoop()
        if (visualChanged) {
            invalidate()
        }
    }

    /**
     * Pauses or resumes the Choreographer physics & 30fps weather animation loop
     * (call from `onPause()` and whenever any full-area overlay is shown).
     */
    fun setPaused(paused: Boolean) {
        if (this.isPaused == paused) return
        this.isPaused = paused
        syncAnimationLoop()
    }

    /**
     * Returns true while the showcase animation loop is actively running.
     */
    fun isAnimRunning(): Boolean = isChoreographerRunning

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimationLoop()
    }

    override fun onDetachedFromWindow() {
        stopAnimationLoop()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncAnimationLoop()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        syncAnimationLoop()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wMode = MeasureSpec.getMode(widthMeasureSpec)
        val wSize = MeasureSpec.getSize(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val hSize = MeasureSpec.getSize(heightMeasureSpec)

        val measuredW = when (wMode) {
            MeasureSpec.EXACTLY -> wSize
            MeasureSpec.AT_MOST -> wSize
            else -> SCENE_WIDTH.roundToInt()
        }
        val aspectH = (measuredW * (SCENE_HEIGHT / SCENE_WIDTH)).roundToInt().coerceAtLeast(1)
        val measuredH = when (hMode) {
            MeasureSpec.EXACTLY -> hSize
            MeasureSpec.AT_MOST -> min(hSize, aspectH)
            else -> aspectH
        }
        setMeasuredDimension(measuredW, measuredH)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        renderScale = min(w / SCENE_WIDTH, h / SCENE_HEIGHT)
        renderOffsetX = (w - SCENE_WIDTH * renderScale) * 0.5f
        renderOffsetY = h - SCENE_HEIGHT * renderScale
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0 || renderScale <= 0f) return

        canvas.save()
        canvas.translate(renderOffsetX, renderOffsetY)
        canvas.scale(renderScale, renderScale)
        canvas.clipRect(stageRect)

        // 1. 30fps-capped atmospheric weather FX behind car only
        if (weatherAnimEnabled) {
            drawWeatherFx(canvas)
        }

        // 2. Road surface & parallax ground motion (right -> left)
        drawRoadAndAirflow(canvas)

        // 3. Static ground contact shadows
        drawGroundShadows(canvas)

        // 4. Headlight beam & taillight halo when lights are active
        val lightsOn = lightsMode.isLightsOn(isDarkTheme)
        if (lightsOn) {
            canvas.drawPath(headlightBeamPath, headlightBeamPaint)
            canvas.drawCircle(96f, 100f, 24f, taillightHaloPaint)
        }

        // 5. Nissan March (K13) Abu Metalik body with subtle motion bounce
        val bounceY = if (currentSpeedKmh * SPEED_TO_PX_PER_SEC > 1f) {
            sin(bouncePhase.toDouble()).toFloat() * 0.45f
        } else {
            0f
        }
        canvas.save()
        canvas.translate(0f, bounceY)
        drawCarBody(canvas, lightsOn)
        canvas.restore()

        // 6. Zero-slip wheels (stationary brakes & calipers drawn before rotating spokes)
        drawWheelAssembly(canvas, REAR_WHEEL_CX, WHEEL_CY, isFront = false)
        drawWheelAssembly(canvas, FRONT_WHEEL_CX, WHEEL_CY, isFront = true)

        canvas.restore()
    }

    private fun shouldRunLoop(): Boolean {
        val activeMoving = currentSpeedKmh > SPEED_EPSILON || targetSpeedKmh > SPEED_EPSILON
        return !isPaused &&
            isAttachedToWindow &&
            windowVisibility == VISIBLE &&
            visibility == VISIBLE &&
            (weatherAnimEnabled || activeMoving)
    }

    private fun syncAnimationLoop() {
        if (shouldRunLoop()) {
            if (!isChoreographerRunning) {
                isChoreographerRunning = true
                lastFrameNanos = 0L
                lastWeatherNanos = 0L
                Choreographer.getInstance().postFrameCallback(frameCallback)
            }
        } else {
            stopAnimationLoop()
        }
    }

    private fun stopAnimationLoop() {
        if (isChoreographerRunning) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            isChoreographerRunning = false
        }
        lastFrameNanos = 0L
        lastWeatherNanos = 0L
    }

    private fun updatePhysics(dt: Float): Boolean {
        if (dt <= 0f) return false

        val previousSpeed = currentSpeedKmh
        val easing = (dt * 6f).coerceAtMost(1f)
        currentSpeedKmh += (targetSpeedKmh - currentSpeedKmh) * easing
        if (abs(currentSpeedKmh) < 0.08f && targetSpeedKmh == 0f) {
            currentSpeedKmh = 0f
        }

        val pxPerSec = currentSpeedKmh * SPEED_TO_PX_PER_SEC
        if (pxPerSec > 0f) {
            roadOffset = (roadOffset + pxPerSec * dt) % ROAD_PERIOD
            bgOffset = (bgOffset + pxPerSec * 0.38f * dt) % BG_PERIOD
            fgOffset = (fgOffset + pxPerSec * 1.22f * dt) % FG_PERIOD
            airOffset = (airOffset + pxPerSec * 1.65f * dt) % AIR_WRAP_WIDTH
            wheelDeg = (wheelDeg + (pxPerSec * dt / WHEEL_RADIUS) * RAD_TO_DEG) % 360f
            bouncePhase += dt * (4f + currentSpeedKmh * 0.12f)
            return true
        }
        return previousSpeed != currentSpeedKmh
    }

    private fun updateWeatherFx(wDt: Float) {
        when (weather) {
            WeatherCondition.SUNNY -> {
                sunPulsePhase = (sunPulsePhase + wDt * 1.8f) % TWO_PI
            }
            WeatherCondition.CLOUDY -> {
                cloudOffset = (cloudOffset + wDt * 9f * 0.25f) % CLOUD_WRAP_WIDTH
            }
            WeatherCondition.RAIN -> {
                cloudOffset = (cloudOffset + wDt * 9f * 0.25f) % CLOUD_WRAP_WIDTH
                val windShift = (48f + currentSpeedKmh * 1.2f) * wDt
                for (drop in rainDrops) {
                    drop.y += drop.speed * wDt
                    drop.x -= windShift
                    if (drop.y > ROAD_Y) {
                        drop.y = -12f
                        drop.x = (drop.x + 620f) % SCENE_WIDTH
                    }
                    if (drop.x < -10f) {
                        drop.x += 610f
                    }
                }
                for (splash in splashTicks) {
                    splash.life = (splash.life + wDt * 2.1f) % 1f
                }
            }
        }
    }

    private fun drawWeatherFx(canvas: Canvas) {
        when (weather) {
            WeatherCondition.SUNNY -> {
                val pulse = 0.72f + sin(sunPulsePhase.toDouble()).toFloat() * 0.20f
                solidFillPaint.color = ColorUtils.setAlphaComponent(
                    sunOuterColor,
                    (pulse * 0.55f * 255f).roundToInt().coerceIn(0, 255)
                )
                canvas.drawCircle(515f, 34f, 28f, solidFillPaint)

                solidFillPaint.color = ColorUtils.setAlphaComponent(
                    sunInnerColor,
                    (pulse * 0.32f * 255f).roundToInt().coerceIn(0, 255)
                )
                canvas.drawCircle(515f, 34f, 14f, solidFillPaint)
            }
            WeatherCondition.CLOUDY -> {
                drawDriftingClouds(canvas)
            }
            WeatherCondition.RAIN -> {
                drawDriftingClouds(canvas)

                rainPaint.color = ColorUtils.setAlphaComponent(rainBaseColor, 115)
                val slantDx = -4f - currentSpeedKmh * 0.06f
                for (drop in rainDrops) {
                    canvas.drawLine(drop.x, drop.y, drop.x + slantDx, drop.y + drop.len, rainPaint)
                }

                for (splash in splashTicks) {
                    val halfW = 2f + splash.life * 5f
                    val alpha = ((1f - splash.life) * 0.38f * 255f).roundToInt().coerceIn(0, 255)
                    splashPaint.color = ColorUtils.setAlphaComponent(rainBaseColor, alpha)
                    canvas.drawLine(splash.x - halfW, ROAD_Y, splash.x + halfW, ROAD_Y, splashPaint)
                }
            }
        }
    }

    private fun drawDriftingClouds(canvas: Canvas) {
        drawFlatCloud(canvas, 40f, 18f, 68f, 16f, 22f, 10f, 41)
        drawFlatCloud(canvas, 260f, 10f, 84f, 18f, 30f, 11f, 36)
        drawFlatCloud(canvas, 470f, 24f, 60f, 14f, 22f, 8f, 31)
    }

    private fun drawFlatCloud(
        canvas: Canvas,
        baseX: Float,
        y: Float,
        w: Float,
        h: Float,
        bumpOffsetX: Float,
        bumpRadius: Float,
        alpha: Int
    ) {
        val x = ((baseX - cloudOffset + 100f) % CLOUD_WRAP_WIDTH + CLOUD_WRAP_WIDTH) % CLOUD_WRAP_WIDTH - 100f
        solidFillPaint.color = ColorUtils.setAlphaComponent(cloudBaseColor, alpha)
        val rx = h * 0.5f
        scratchRect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(scratchRect, rx, rx, solidFillPaint)
        canvas.drawCircle(x + bumpOffsetX, y, bumpRadius, solidFillPaint)
    }

    private fun drawRoadAndAirflow(canvas: Canvas) {
        // Static asphalt plane
        solidFillPaint.color = roadBaseColor
        canvas.drawRect(0f, ROAD_Y, SCENE_WIDTH, SCENE_HEIGHT, solidFillPaint)

        solidStrokePaint.color = roadEdgeColor
        solidStrokePaint.strokeWidth = 1f
        canvas.drawLine(0f, ROAD_Y, SCENE_WIDTH, ROAD_Y, solidStrokePaint)

        // Background curb ticks (0.38x parallax, right -> left)
        solidFillPaint.color = roadCurbColor
        var x = -BG_PERIOD - bgOffset
        while (x <= 800f) {
            scratchRect.set(x, 159f, x + 22f, 161f)
            canvas.drawRoundRect(scratchRect, 1f, 1f, solidFillPaint)
            x += BG_PERIOD
        }

        // Primary road dashes (1.0x zero-slip speed, right -> left)
        solidFillPaint.color = roadDashColor
        x = -ROAD_PERIOD - roadOffset
        while (x <= 840f) {
            scratchRect.set(x, 172f, x + 48f, 175.2f)
            canvas.drawRoundRect(scratchRect, 1.6f, 1.6f, solidFillPaint)
            x += ROAD_PERIOD
        }

        // Foreground asphalt streaks (1.22x speed, right -> left)
        val fgAlpha = ((roadDashColor ushr 24) * 0.45f).roundToInt().coerceIn(0, 255)
        solidFillPaint.color = ColorUtils.setAlphaComponent(roadDashColor, fgAlpha)
        x = -FG_PERIOD - fgOffset
        while (x <= 900f) {
            scratchRect.set(x, 180f, x + 32f, 181.6f)
            canvas.drawRoundRect(scratchRect, 0.8f, 0.8f, solidFillPaint)
            x += FG_PERIOD
        }

        // Airflow breeze streaks (fade in when speedKmh >= 40, right -> left)
        if (currentSpeedKmh >= 40f) {
            val airOp = ((currentSpeedKmh - 40f) / 50f).coerceIn(0f, 0.85f)
            drawAirStreak(canvas, 220f, 12f, 70f, 1.3f, 0.50f * airOp)
            drawAirStreak(canvas, 410f, 22f, 85f, 1.1f, 0.40f * airOp)
            drawAirStreak(canvas, 110f, 32f, 55f, 1.1f, 0.35f * airOp)
        }
    }

    private fun drawAirStreak(
        canvas: Canvas,
        baseX: Float,
        y: Float,
        len: Float,
        strokeW: Float,
        alphaFraction: Float
    ) {
        val alpha = (alphaFraction * 255f).roundToInt().coerceIn(0, 255)
        if (alpha <= 0) return
        val x = ((baseX - airOffset + 100f) % AIR_WRAP_WIDTH + AIR_WRAP_WIDTH) % AIR_WRAP_WIDTH - 100f
        solidStrokePaint.color = ColorUtils.setAlphaComponent(airflowBaseColor, alpha)
        solidStrokePaint.strokeWidth = strokeW
        canvas.drawLine(x, y, x + len, y, solidStrokePaint)
    }

    private fun drawGroundShadows(canvas: Canvas) {
        solidFillPaint.color = floorShadowColor
        shadowRect.set(296f - 224f, ROAD_Y - 7f, 296f + 224f, ROAD_Y + 7f)
        canvas.drawOval(shadowRect, solidFillPaint)

        solidFillPaint.color = tireShadowColor
        shadowRect.set(REAR_WHEEL_CX - 37f, ROAD_Y - 4f, REAR_WHEEL_CX + 37f, ROAD_Y + 4f)
        canvas.drawOval(shadowRect, solidFillPaint)

        shadowRect.set(FRONT_WHEEL_CX - 37f, ROAD_Y - 4f, FRONT_WHEEL_CX + 37f, ROAD_Y + 4f)
        canvas.drawOval(shadowRect, solidFillPaint)
    }

    private fun drawCarBody(canvas: Canvas, lightsOn: Boolean) {
        // Roof antenna
        solidStrokePaint.color = 0xFF252B31.toInt()
        solidStrokePaint.strokeWidth = 1.8f
        canvas.drawLine(150f, 28f, 134f, 8f, solidStrokePaint)
        solidFillPaint.color = 0xFFA8B2BC.toInt()
        canvas.drawCircle(134f, 8f, 1.4f, solidFillPaint)

        // Roof spoiler
        solidFillPaint.color = 0xFF4B545E.toInt()
        canvas.drawPath(spoilerPath, solidFillPaint)

        // Main Abu Metalik hatchback silhouette
        canvas.drawPath(bodyPath, bodyPaint)
        canvas.drawPath(bodyPath, bodyOutlinePaint)

        // Side skirt & lower front bumper grille/intake
        solidFillPaint.color = 0xA6252B31.toInt()
        canvas.drawPath(sideSkirtPath, solidFillPaint)
        solidFillPaint.color = 0xE0171B1E.toInt()
        canvas.drawPath(bumperIntakePath, solidFillPaint)
        solidStrokePaint.color = 0x59565F67
        solidStrokePaint.strokeWidth = 0.7f
        canvas.drawLine(507f, 138.5f, 523f, 137f, solidStrokePaint)
        canvas.drawLine(507f, 142f, 520f, 141f, solidStrokePaint)

        // Clearcoat shoulder & roof highlights
        canvas.drawPath(shoulderHighlightPath, clearcoatPaint)
        canvas.drawPath(roofHighlightPath, roofHighlightPaint)

        // Greenhouse windows + interior headrests, sheen & blacked-out B-pillar
        canvas.drawPath(glassPath, glassFillPaint)
        canvas.save()
        canvas.clipPath(glassPath)
        solidFillPaint.color = 0xA614191D.toInt()
        scratchRect.set(208f, 46f, 226f, 72f)
        canvas.drawRoundRect(scratchRect, 6f, 6f, solidFillPaint)
        scratchRect.set(294f, 44f, 312f, 72f)
        canvas.drawRoundRect(scratchRect, 6f, 6f, solidFillPaint)
        solidFillPaint.color = 0x17F2F5F7
        canvas.drawPath(glassSheen1Path, solidFillPaint)
        solidFillPaint.color = 0x14F2F5F7
        canvas.drawPath(glassSheen2Path, solidFillPaint)
        solidFillPaint.color = 0xFF121518.toInt()
        canvas.drawPath(bPillarPath, solidFillPaint)
        canvas.restore()
        canvas.drawPath(glassPath, glassStrokePaint)

        // Door shutlines, fuel cap, amber fender indicator & chrome door handles
        canvas.drawLine(264f, 69f, 256f, 138f, shutlinePaint)
        canvas.drawPath(fenderShutlinePath, shutlinePaint)

        solidStrokePaint.color = 0x520E1216
        solidStrokePaint.strokeWidth = 0.9f
        scratchRect.set(142f, 88f, 155f, 99f)
        canvas.drawRoundRect(scratchRect, 3f, 3f, solidStrokePaint)

        solidFillPaint.color = 0xFFE89A3C.toInt()
        scratchRect.set(408f - 3.4f, 100f - 1.8f, 408f + 3.4f, 100f + 1.8f)
        canvas.drawOval(scratchRect, solidFillPaint)

        solidFillPaint.color = 0xFFA8B2BC.toInt()
        solidStrokePaint.color = 0x470E1216
        solidStrokePaint.strokeWidth = 0.6f
        scratchRect.set(282f, 82f, 304f, 86.8f)
        canvas.drawRoundRect(scratchRect, 2.4f, 2.4f, solidFillPaint)
        canvas.drawRoundRect(scratchRect, 2.4f, 2.4f, solidStrokePaint)
        scratchRect.set(196f, 83f, 216f, 87.5f)
        canvas.drawRoundRect(scratchRect, 2.2f, 2.2f, solidFillPaint)
        canvas.drawRoundRect(scratchRect, 2.2f, 2.2f, solidStrokePaint)

        // Side mirror
        solidFillPaint.color = 0xFF75808A.toInt()
        canvas.drawPath(sideMirrorPath, solidFillPaint)
        solidStrokePaint.color = 0x42F2F5F7
        solidStrokePaint.strokeWidth = 0.8f
        canvas.drawPath(sideMirrorPath, solidStrokePaint)

        // Teardrop Headlight
        solidFillPaint.color = if (lightsOn) 0xFFFBF3DC.toInt() else 0xFFEFF3F7.toInt()
        canvas.drawPath(headlightPath, solidFillPaint)
        solidStrokePaint.color = 0xFF6B757E.toInt()
        solidStrokePaint.strokeWidth = 0.8f
        canvas.drawPath(headlightPath, solidStrokePaint)

        solidFillPaint.color = if (lightsOn) 0xFFF5DFA4.toInt() else 0xFFC9D8E4.toInt()
        scratchRect.set(495f - 8.5f, 91f - 5f, 495f + 8.5f, 91f + 5f)
        canvas.drawOval(scratchRect, solidFillPaint)

        solidFillPaint.color = if (lightsOn) 0xFFFFF4D1.toInt() else 0xFFF9FAF8.toInt()
        canvas.drawCircle(497f, 91f, if (lightsOn) 3.4f else 2.8f, solidFillPaint)

        // Contoured Taillight
        solidFillPaint.color = if (lightsOn) 0xFFD86A6A.toInt() else 0xFFCD4C4C.toInt()
        canvas.drawPath(taillightPath, solidFillPaint)
        solidStrokePaint.color = 0xFF5A2020.toInt()
        solidStrokePaint.strokeWidth = 0.8f
        canvas.drawPath(taillightPath, solidStrokePaint)

        solidStrokePaint.color = if (lightsOn) 0xF5F2A2A2.toInt() else 0xD6FFE3E3.toInt()
        solidStrokePaint.strokeWidth = 2f
        canvas.drawLine(92f, 97f, 112f, 97f, solidStrokePaint)
    }

    private fun drawWheelAssembly(canvas: Canvas, cx: Float, cy: Float, isFront: Boolean) {
        canvas.save()
        canvas.translate(cx, cy)

        // 1. Wheel well backing
        solidFillPaint.color = 0xFF0E1113.toInt()
        canvas.drawCircle(0f, 0f, 37f, solidFillPaint)

        // 2. STATIONARY inner brake disc & colored caliper (drawn BEFORE rotating spokes!)
        canvas.drawCircle(0f, 0f, 18f, rotorPaint)
        canvas.drawCircle(0f, 0f, 13.5f, rotorSlotPaint)
        solidFillPaint.color = 0xFF2A3036.toInt()
        canvas.drawCircle(0f, 0f, 8f, solidFillPaint)

        val caliperPath = if (isFront) frontCaliperPath else rearCaliperPath
        canvas.drawPath(caliperPath, caliperFillPaint)
        canvas.drawPath(caliperPath, caliperStrokePaint)

        // 3. ROTATING tire + alloy lip + spokes + hub (+wheelDeg clockwise)
        canvas.save()
        canvas.rotate(wheelDeg)

        // Outer tire R = 34
        solidFillPaint.color = 0xFF1E2226.toInt()
        canvas.drawCircle(0f, 0f, WHEEL_RADIUS, solidFillPaint)
        solidFillPaint.color = 0xFF353B41.toInt()
        canvas.drawPath(treadNotchesPath, solidFillPaint)

        // Inner bead
        solidFillPaint.color = 0xFF0D1013.toInt()
        canvas.drawCircle(0f, 0f, 26f, solidFillPaint)

        // Alloy lip
        canvas.drawCircle(0f, 0f, 23.5f, rimLipPaint)
        solidStrokePaint.color = 0x73F2F5F7
        solidStrokePaint.strokeWidth = 0.8f
        canvas.drawCircle(0f, 0f, 21.8f, solidStrokePaint)

        // Swappable silver wheel spokes
        val spokesPath = when (wheelStyle) {
            WheelStyle.TE37 -> te37SpokePath
            WheelStyle.RPF1 -> rpf1SpokePath
            WheelStyle.WORK -> workSpokePath
        }
        spokeStrokePaint.strokeWidth = when (wheelStyle) {
            WheelStyle.TE37 -> 0.4f
            WheelStyle.RPF1 -> 0.35f
            WheelStyle.WORK -> 0.3f
        }
        canvas.drawPath(spokesPath, spokeFillPaint)
        canvas.drawPath(spokesPath, spokeStrokePaint)

        // Center hub & 4 lug nuts
        canvas.drawCircle(0f, 0f, 7f, hubFillPaint)
        solidStrokePaint.color = 0xFF4D565E.toInt()
        solidStrokePaint.strokeWidth = 0.7f
        canvas.drawCircle(0f, 0f, 7f, solidStrokePaint)
        solidFillPaint.color = 0xFF272C31.toInt()
        canvas.drawCircle(0f, 0f, 3.4f, solidFillPaint)

        solidFillPaint.color = 0xFFF2F5F7.toInt()
        canvas.drawCircle(0f, -5.1f, 1.05f, solidFillPaint)
        canvas.drawCircle(5.1f, 0f, 1.05f, solidFillPaint)
        canvas.drawCircle(0f, 5.1f, 1.05f, solidFillPaint)
        canvas.drawCircle(-5.1f, 0f, 1.05f, solidFillPaint)

        canvas.restore()

        // 4. Static specular wheel sheen (does not rotate with wheel)
        canvas.drawCircle(0f, 0f, 24f, wheelSheenPaint)

        canvas.restore()
    }

    private fun applyThemePalette(dark: Boolean) {
        val glassTop = if (dark) 0xFF28363F.toInt() else 0xFF3F4E57.toInt()
        val glassBottom = if (dark) 0xFF0D1317.toInt() else 0xFF1A2329.toInt()
        glassFillPaint.shader = LinearGradient(
            0f, 23f, 0f, 69f,
            glassTop,
            glassBottom,
            Shader.TileMode.CLAMP
        )

        if (dark) {
            roadBaseColor = 0x0FECEFE9
            roadDashColor = 0x57ECEFE9
            roadCurbColor = 0x26ECEFE9
            roadEdgeColor = 0x1AECEFE9
            floorShadowColor = 0x8F0B0E0D.toInt()
            tireShadowColor = 0xCC090C0B.toInt()
            sunOuterColor = 0xFF4A2E20.toInt()
            sunInnerColor = 0xFFF4BFA2.toInt()
            cloudBaseColor = 0xFF6E7A74.toInt()
            rainBaseColor = 0xFFB8C1EC.toInt()
            airflowBaseColor = 0xFF6E7A74.toInt()
        } else {
            roadBaseColor = 0x141E2622
            roadDashColor = 0x571E2622
            roadCurbColor = 0x291E2622
            roadEdgeColor = 0x1C1D2420
            floorShadowColor = 0x2B161C19
            tireShadowColor = 0x6B0E1210
            sunOuterColor = 0xFFFCE5D8.toInt()
            sunInnerColor = 0xFFD48257.toInt()
            cloudBaseColor = 0xFF7A857F.toInt()
            rainBaseColor = 0xFF6B74B8.toInt()
            airflowBaseColor = 0xFF7A857F.toInt()
        }
    }

    private fun buildTreadNotchesPath(): Path {
        val path = Path()
        val tmp = Path()
        val matrix = Matrix()
        val notchRect = RectF(-1.4f, -33.6f, 1.4f, -29.4f)
        for (i in 0 until 12) {
            matrix.setRotate(i * 30f)
            tmp.reset()
            tmp.addRoundRect(notchRect, 1f, 1f, Path.Direction.CW)
            tmp.transform(matrix)
            path.addPath(tmp)
        }
        return path
    }

    private fun buildRotatedPolyPath(
        anglesDeg: FloatArray,
        vararg polygons: FloatArray
    ): Path {
        val path = Path()
        val tmp = Path()
        val matrix = Matrix()
        for (angle in anglesDeg) {
            matrix.setRotate(angle)
            for (pts in polygons) {
                tmp.reset()
                tmp.moveTo(pts[0], pts[1])
                var i = 2
                while (i < pts.size) {
                    tmp.lineTo(pts[i], pts[i + 1])
                    i += 2
                }
                tmp.close()
                tmp.transform(matrix)
                path.addPath(tmp)
            }
        }
        return path
    }

    companion object {
        private const val SCENE_WIDTH = 600f
        private const val SCENE_HEIGHT = 186f
        private const val ROAD_Y = 168f

        private const val REAR_WHEEL_CX = 162f
        private const val FRONT_WHEEL_CX = 430f
        private const val WHEEL_CY = 134f
        private const val WHEEL_RADIUS = 34f

        private const val ROAD_PERIOD = 120f
        private const val BG_PERIOD = 160f
        private const val FG_PERIOD = 180f
        private const val AIR_WRAP_WIDTH = 720f
        private const val CLOUD_WRAP_WIDTH = 720f

        private const val SPEED_TO_PX_PER_SEC = 3.8f
        private const val MAX_SPEED_KMH = 160f
        private const val SPEED_EPSILON = 0.05f
        private const val RAD_TO_DEG = (180.0 / PI).toFloat()
        private const val TWO_PI = (2.0 * PI).toFloat()

        private const val MAX_DT_SEC = 0.05f
        private const val MAX_WEATHER_DT_SEC = 0.10f
        private const val WEATHER_FRAME_INTERVAL_NS = 33_000_000L

        private const val RAIN_COUNT = 28
        private const val SPLASH_COUNT = 10
    }
}
