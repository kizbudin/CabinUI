package com.avante.launcher.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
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
import com.avante.launcher.R
import com.avante.launcher.data.model.CaliperColor
import com.avante.launcher.data.model.LightsMode
import com.avante.launcher.data.model.WeatherCondition
import com.avante.launcher.data.model.WheelStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Nissan March (K13) Abu Metalik showcase powered by a high-resolution transparent
 * studio body bitmap (`R.drawable.img_nissan_march_k13`) paired with real-time Canvas physics:
 * - High-velocity speed-driven 4-layer road parallax & slipstream ribbons (`pxPerSec = speedKmh * 9.5f`)
 * - Strict zero-slip forward rolling hollow tires & selectable alloy spokes (`TE37`/`RPF1`/`WORK`)
 * - Stationary cross-drilled brake discs & 3D-shaded calipers (`RED`/`SILVER`/`MINT`) behind spokes
 * - Dynamic headlight beam cones, lens glow, and ruby taillight halo/spill anchored to exact asset points
 * - Micro-suspension bounce & high-speed rear-squat pitch (steady at 0 km/h)
 * - 30fps-capped lightweight weather FX behind the car with auto-pause support
 * - Zero BlurMaskFilter, RenderEffect, setShadowLayer, or pure #FFFFFF/#000000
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
    private var horizonOffset: Float = 0f
    private var curbOffset: Float = 0f
    private var roadOffset: Float = 0f
    private var asphaltOffset: Float = 0f
    private var airOffset: Float = 0f
    private var slipOffset: Float = 0f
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
            len = 10f + (i % 4) * 3.2f,
            speed = 250f + (i % 5) * 34f
        )
    }

    private val splashTicks = Array(SPLASH_COUNT) { i ->
        SplashTick(
            x = 28f + i * 56f,
            life = (i * 0.27f) % 1f
        )
    }

    // Decoded studio car bitmap (decoded once in constructor)
    private val carBitmap: Bitmap? = runCatching {
        BitmapFactory.decodeResource(resources, R.drawable.img_nissan_march_k13)
    }.getOrNull()

    private val carBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Calibrated stage placement for the 900x334 car bitmap inside the 600x186 scene
    private val carAspect: Float = carBitmap?.let {
        if (it.height > 0) it.width.toFloat() / it.height.toFloat() else DEFAULT_BITMAP_ASPECT
    } ?: DEFAULT_BITMAP_ASPECT
    private val carDrawH: Float = CAR_DRAW_W / carAspect
    private val wheelRadius: Float = CAR_DRAW_W * WHEEL_RADIUS_NW
    private val wheelScale: Float = wheelRadius / BASE_WHEEL_RADIUS
    private val wheelCy: Float = ROAD_Y - wheelRadius
    private val carTop: Float = wheelCy - carDrawH * REAR_WHEEL_NY
    private val carDestRect = RectF(CAR_LEFT, carTop, CAR_LEFT + CAR_DRAW_W, carTop + carDrawH)

    private val rearWheelCx: Float = CAR_LEFT + CAR_DRAW_W * REAR_WHEEL_NX
    private val frontWheelCx: Float = CAR_LEFT + CAR_DRAW_W * FRONT_WHEEL_NX
    private val headlightX: Float = CAR_LEFT + CAR_DRAW_W * HEADLIGHT_NX
    private val headlightY: Float = carTop + carDrawH * HEADLIGHT_NY
    private val taillightX: Float = CAR_LEFT + CAR_DRAW_W * TAILLIGHT_NX
    private val taillightY: Float = carTop + carDrawH * TAILLIGHT_NY

    // Viewport transform cache
    private var renderScale: Float = 1f
    private var renderOffsetX: Float = 0f
    private var renderOffsetY: Float = 0f
    private val stageRect = RectF(0f, 0f, SCENE_WIDTH, SCENE_HEIGHT)
    private val shadowRect = RectF()
    private val scratchRect = RectF()
    private val motionArcRect = RectF()

    // Theme-resolved palette colors (zero pure #FFFFFF or #000000)
    private var roadBaseColor: Int = 0x161E2622
    private var roadDashColor: Int = 0x5E1E2622
    private var roadHorizonColor: Int = 0x1E1E2622
    private var roadCurbColor: Int = 0x2E1E2622
    private var roadEdgeColor: Int = 0x221D2420
    private var wetRoadSheenColor: Int = 0x1A5F7382
    private var floorShadowColor: Int = 0x33161C19
    private var tireShadowColor: Int = 0x780E1210
    private var sunOuterColor: Int = 0xFFFCE5D8.toInt()
    private var sunInnerColor: Int = 0xFFD48257.toInt()
    private var cloudBaseColor: Int = 0xFF7A857F.toInt()
    private var rainBaseColor: Int = 0xFF6B74B8.toInt()
    private var airflowBaseColor: Int = 0xFF6D7B84.toInt()

    // Pre-allocated general Paints
    private val solidFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val solidStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.35f
    }
    private val splashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.25f
    }

    // Dark wheel-well backing arches behind the car body cutouts (never extend below road)
    private val rearArchBackingPath = Path().apply {
        val r = wheelRadius * 1.07f
        addArc(RectF(rearWheelCx - r, wheelCy - r, rearWheelCx + r, wheelCy + r), 168f, 204f)
        close()
    }
    private val frontArchBackingPath = Path().apply {
        val r = wheelRadius * 1.07f
        addArc(RectF(frontWheelCx - r, wheelCy - r, frontWheelCx + r, wheelCy + r), 168f, 204f)
        close()
    }

    // Wheel & Stationary Brake Paints (authored in local R=31 space, scaled by wheelScale)
    private val innerBarrelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            0f, 0f, 21.2f,
            intArrayOf(0xFF1E242A.toInt(), 0xFF151A1F.toInt(), 0xFF0E1216.toInt()),
            floatArrayOf(0f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val tireRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 9.4f
        color = 0xFF1D2227.toInt()
    }
    private val tireShoulderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
        color = 0xFF2B3138.toInt()
    }
    private val tireSidewallSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        shader = LinearGradient(
            -27f, -27f, 27f, 27f,
            intArrayOf(0x34EBF0F4, 0x0CEBF0F4, 0x20101418),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val rotorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            0f, 0f, 17.4f,
            intArrayOf(
                0xFF353C43.toInt(),
                0xFF475059.toInt(),
                0xFFA7B1BA.toInt(),
                0xFFBCC5CD.toInt(),
                0xFF7A848E.toInt()
            ),
            floatArrayOf(0f, 0.42f, 0.48f, 0.80f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val rotorSlotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 0.8f
        color = 0x6B1C2228
    }
    private val caliperFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = caliperColor.argbHex
    }
    private val caliperHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.1f
        color = 0x5CEFF4F8
    }
    private val caliperStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.85f
        color = 0x8F101418.toInt()
    }
    private val rimGradient = LinearGradient(
        -22f, -22f, 22f, 22f,
        intArrayOf(
            0xFFF0F4F7.toInt(),
            0xFFC8D0D7.toInt(),
            0xFF8B949D.toInt(),
            0xFF5D666F.toInt()
        ),
        floatArrayOf(0f, 0.38f, 0.72f, 1f),
        Shader.TileMode.CLAMP
    )
    private val rimLipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.1f
        shader = rimGradient
    }
    private val spokeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = rimGradient
    }
    private val spokeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.42f
        color = 0xFF4F5861.toInt()
    }
    private val hubFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = rimGradient
    }
    private val wheelMotionArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val wheelSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            -8.5f, -10.5f, 33.0f,
            intArrayOf(0x2EF4F7F9, 0x00F4F7F9, 0x260E1216),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    // Dynamic Lighting Paints anchored to exact measured headlight & taillight coordinates
    private val headlightWideBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            headlightX + 4f, headlightY + 2f, SCENE_WIDTH, headlightY + 18f,
            intArrayOf(0x88FFF4D6.toInt(), 0x34F0F6FC, 0x00F0F6FC),
            floatArrayOf(0f, 0.54f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val headlightCoreBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            headlightX + 4f, headlightY, SCENE_WIDTH - 10f, headlightY + 14f,
            intArrayOf(0xB8FFF7DF.toInt(), 0x40FFF5D6, 0x00FFF5D6),
            floatArrayOf(0f, 0.46f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val headlightLensGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            headlightX, headlightY, 17f,
            intArrayOf(0xCCFFF8E1.toInt(), 0x58FFF1C4, 0x00FFF1C4),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val headlightRoadSpillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            headlightX - 4f, ROAD_Y, SCENE_WIDTH, ROAD_Y,
            intArrayOf(0x00FFF3D4, 0x42FFF3D4, 0x16FFF3D4),
            floatArrayOf(0f, 0.40f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val taillightHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            taillightX, taillightY, 24f,
            intArrayOf(0xD6E35B5B.toInt(), 0x62EB8686, 0x00EB8686),
            floatArrayOf(0f, 0.46f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val taillightRoadSpillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            taillightX - 2f, ROAD_Y, 44f,
            intArrayOf(0x4CE05656, 0x1EE05656, 0x00E05656),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val headlightWideBeamPath = Path().apply {
        moveTo(headlightX + 4f, headlightY - 7f)
        lineTo(SCENE_WIDTH, headlightY - 34f)
        lineTo(SCENE_WIDTH, ROAD_Y - 2f)
        lineTo(headlightX + 1f, headlightY + 14f)
        close()
    }
    private val headlightCoreBeamPath = Path().apply {
        moveTo(headlightX + 5f, headlightY - 4f)
        lineTo(SCENE_WIDTH - 8f, headlightY - 16f)
        lineTo(SCENE_WIDTH - 8f, headlightY + 34f)
        lineTo(headlightX + 3f, headlightY + 7f)
        close()
    }

    // Dynamic contoured aerodynamic slipstream ribbons hugging the K13 hood & bubbly roof
    private val slipstreamCurve1 = Path().apply {
        moveTo(462f, 84f)
        cubicTo(408f, 60f, 344f, 30f, 274f, 24f)
        cubicTo(214f, 20f, 162f, 32f, 118f, 44f)
    }
    private val slipstreamCurve2 = Path().apply {
        moveTo(476f, 102f)
        cubicTo(436f, 72f, 372f, 44f, 300f, 30f)
        cubicTo(238f, 18f, 178f, 28f, 132f, 40f)
    }

    // Stationary Brake Caliper & Rotor Detail Paths (local to wheel center 0,0; R=31)
    private val frontCaliperPath = Path().apply {
        arcTo(RectF(-19.4f, -19.4f, 19.4f, 19.4f), 198f, 48f, true)
        lineTo(-4.96f, -11.15f)
        arcTo(RectF(-12.2f, -12.2f, 12.2f, 12.2f), 246f, -48f, false)
        close()
    }
    private val frontCaliperHighlightPath = Path().apply {
        arcTo(RectF(-17.8f, -17.8f, 17.8f, 17.8f), 204f, 36f, true)
    }
    private val rearCaliperPath = Path().apply {
        arcTo(RectF(-18.6f, -18.6f, 18.6f, 18.6f), 296f, 44f, true)
        lineTo(11.28f, -4.10f)
        arcTo(RectF(-12.0f, -12.0f, 12.0f, 12.0f), 340f, -44f, false)
        close()
    }
    private val rearCaliperHighlightPath = Path().apply {
        arcTo(RectF(-17.2f, -17.2f, 17.2f, 17.2f), 302f, 32f, true)
    }

    private val rotorVentsPath = buildRotorVentsPath()
    private val treadNotchesPath = buildTreadNotchesPath()
    private val sidewallMarksPath = buildSidewallMarksPath()
    private val workLipRivetsPath = buildWorkLipRivetsPath()

    private val te37SpokePath = buildRotatedPolyPath(
        floatArrayOf(0f, 60f, 120f, 180f, 240f, 300f),
        floatArrayOf(-2.6f, -5.0f, 2.6f, -5.0f, 3.7f, -19.7f, -3.7f, -19.7f)
    )
    private val te37SpokeAccentPath = buildRotatedPolyPath(
        floatArrayOf(0f, 60f, 120f, 180f, 240f, 300f),
        floatArrayOf(-1.1f, -6.6f, 1.1f, -6.6f, 1.6f, -18.4f, -1.6f, -18.4f)
    )
    private val rpf1SpokePath = buildRotatedPolyPath(
        floatArrayOf(0f, 60f, 120f, 180f, 240f, 300f),
        floatArrayOf(-3.1f, -4.8f, -1.25f, -4.8f, -1.8f, -19.5f, -3.6f, -19.5f),
        floatArrayOf(1.25f, -4.8f, 3.1f, -4.8f, 3.6f, -19.5f, 1.8f, -19.5f)
    )
    private val workSpokePath = buildRotatedPolyPath(
        floatArrayOf(0f, 36f, 72f, 108f, 144f, 180f, 216f, 252f, 288f, 324f),
        floatArrayOf(-1.32f, -5.0f, 1.32f, -5.0f, 1.68f, -19.5f, -1.68f, -19.5f)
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

        // 1. 30fps-capped atmospheric weather FX behind car
        if (weatherAnimEnabled) {
            drawWeatherFx(canvas)
        }

        // 2. 4-layer fast 9.5x road parallax & wet road sheen
        drawRoadAndParallax(canvas)

        // 3. Ground contact & tire shadows on ROAD_Y
        drawGroundShadows(canvas)

        // Compute speed-driven micro-suspension bounce & rear-squat pitch
        val isMoving = currentSpeedKmh > 0.1f
        val speedRatio = (currentSpeedKmh / MAX_SPEED_KMH).coerceIn(0f, 1f)
        val bounceY = if (isMoving) {
            val amp = (0.40f + speedRatio * 0.78f).coerceAtMost(1.18f)
            (sin(bouncePhase.toDouble()).toFloat() * 0.72f +
                sin((bouncePhase * 2.35f).toDouble()).toFloat() * 0.28f) * amp
        } else {
            0f
        }
        val pitchDeg = if (isMoving) -speedRatio * 0.75f else 0f

        // 4. Dark wheel-well backing arches at exact rear & front wheel centers
        solidFillPaint.color = 0xFF101418.toInt()
        canvas.drawPath(rearArchBackingPath, solidFillPaint)
        canvas.drawPath(frontArchBackingPath, solidFillPaint)

        // 5. Nissan March K13 transparent studio body bitmap with micro-suspension bounce & pitch
        val lightsOn = lightsMode.isLightsOn(isDarkTheme)
        canvas.save()
        canvas.translate(0f, bounceY)
        if (pitchDeg != 0f) {
            canvas.rotate(pitchDeg, CAR_LEFT + CAR_DRAW_W * 0.5f, wheelCy)
        }
        carBitmap?.let { bmp ->
            canvas.drawBitmap(bmp, null, carDestRect, carBitmapPaint)
        }

        // 6. Dynamic headlight beam & lens glow + ruby taillight glow anchored to car body
        if (lightsOn) {
            drawHeadlightAndTaillightGlow(canvas)
        }
        canvas.restore()

        // Road-level light spills stay grounded cleanly on ROAD_Y
        if (lightsOn) {
            drawRoadLightSpills(canvas)
        }

        // 7. Zero-slip rotating hollow tires + stationary brakes & calipers + rotating spokes
        drawWheelAssembly(canvas, rearWheelCx, wheelCy, isFront = false)
        drawWheelAssembly(canvas, frontWheelCx, wheelCy, isFront = true)

        // 8. Dynamic aerodynamic slipstream ribbons (>= 25 km/h)
        if (currentSpeedKmh >= 25f) {
            drawAerodynamicSlipstream(canvas)
        }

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
        val easing = (dt * 7.2f).coerceAtMost(1f)
        currentSpeedKmh += (targetSpeedKmh - currentSpeedKmh) * easing
        if (abs(currentSpeedKmh) < 0.08f && targetSpeedKmh == 0f) {
            currentSpeedKmh = 0f
        }

        val pxPerSec = currentSpeedKmh * SPEED_TO_PX_PER_SEC
        if (pxPerSec > 0f) {
            horizonOffset = (horizonOffset + pxPerSec * 0.20f * dt) % HORIZON_PERIOD
            curbOffset = (curbOffset + pxPerSec * 0.42f * dt) % CURB_PERIOD
            roadOffset = (roadOffset + pxPerSec * dt) % ROAD_PERIOD
            asphaltOffset = (asphaltOffset + pxPerSec * 1.35f * dt) % ASPHALT_PERIOD
            airOffset = (airOffset + pxPerSec * 1.85f * dt) % AIR_WRAP_WIDTH
            slipOffset = (slipOffset + pxPerSec * 1.15f * dt) % SLIP_PERIOD
            wheelDeg = (wheelDeg + (pxPerSec * dt / wheelRadius) * RAD_TO_DEG) % 360f
            bouncePhase = (bouncePhase + dt * (8.5f + currentSpeedKmh * 0.24f)) % (TWO_PI * 100f)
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
                val windShift = (52f + currentSpeedKmh * 2.4f) * wDt
                for (drop in rainDrops) {
                    drop.y += drop.speed * wDt
                    drop.x -= windShift
                    if (drop.y > ROAD_Y) {
                        drop.y = -14f
                        drop.x = (drop.x + 625f) % SCENE_WIDTH
                    }
                    if (drop.x < -14f) {
                        drop.x += 620f
                    }
                }
                for (splash in splashTicks) {
                    splash.life = (splash.life + wDt * (2.1f + currentSpeedKmh * 0.015f)) % 1f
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
                canvas.drawCircle(518f, 32f, 29f, solidFillPaint)

                solidFillPaint.color = ColorUtils.setAlphaComponent(
                    sunInnerColor,
                    (pulse * 0.34f * 255f).roundToInt().coerceIn(0, 255)
                )
                canvas.drawCircle(518f, 32f, 14f, solidFillPaint)
            }
            WeatherCondition.CLOUDY -> {
                drawDriftingClouds(canvas)
            }
            WeatherCondition.RAIN -> {
                drawDriftingClouds(canvas)

                rainPaint.color = ColorUtils.setAlphaComponent(rainBaseColor, 122)
                val slantDx = -4.5f - currentSpeedKmh * 0.14f
                for (drop in rainDrops) {
                    canvas.drawLine(drop.x, drop.y, drop.x + slantDx, drop.y + drop.len, rainPaint)
                }

                for (splash in splashTicks) {
                    val halfW = 2f + splash.life * 5.5f
                    val alpha = ((1f - splash.life) * 0.40f * 255f).roundToInt().coerceIn(0, 255)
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

    private fun drawRoadAndParallax(canvas: Canvas) {
        val speedRatio = (currentSpeedKmh / MAX_SPEED_KMH).coerceIn(0f, 1f)

        // 1. Far background horizon ticks (0.20x parallax)
        solidFillPaint.color = roadHorizonColor
        var x = -HORIZON_PERIOD - horizonOffset
        while (x <= SCENE_WIDTH + HORIZON_PERIOD) {
            scratchRect.set(x, 146f, x + 1.8f, 153f)
            canvas.drawRoundRect(scratchRect, 0.8f, 0.8f, solidFillPaint)
            scratchRect.set(x + 28f, 150.5f, x + 42f + speedRatio * 10f, 152f)
            canvas.drawRoundRect(scratchRect, 0.7f, 0.7f, solidFillPaint)
            x += HORIZON_PERIOD
        }

        // 2. Midground guard-rail / curb posts (0.42x parallax)
        solidStrokePaint.color = roadHorizonColor
        solidStrokePaint.strokeWidth = 1.0f
        canvas.drawLine(0f, 157.5f, SCENE_WIDTH, 157.5f, solidStrokePaint)

        solidFillPaint.color = roadCurbColor
        x = -CURB_PERIOD - curbOffset
        while (x <= SCENE_WIDTH + CURB_PERIOD) {
            scratchRect.set(x, 155f, x + 2.6f, 164.5f)
            canvas.drawRoundRect(scratchRect, 0.9f, 0.9f, solidFillPaint)
            scratchRect.set(x + 12f, 160.5f, x + 36f + speedRatio * 12f, 162.6f)
            canvas.drawRoundRect(scratchRect, 1.0f, 1.0f, solidFillPaint)
            x += CURB_PERIOD
        }

        // Static asphalt plane
        solidFillPaint.color = roadBaseColor
        canvas.drawRect(0f, ROAD_Y, SCENE_WIDTH, SCENE_HEIGHT, solidFillPaint)

        // Wet-road sheen band during RAIN
        if (weather == WeatherCondition.RAIN) {
            solidFillPaint.color = wetRoadSheenColor
            canvas.drawRect(0f, ROAD_Y + 1f, SCENE_WIDTH, ROAD_Y + 5.5f, solidFillPaint)
        }

        // Road upper edge line
        solidStrokePaint.color = roadEdgeColor
        solidStrokePaint.strokeWidth = 1.1f
        canvas.drawLine(0f, ROAD_Y, SCENE_WIDTH, ROAD_Y, solidStrokePaint)

        // 3. Primary road lane dashes (1.0x zero-slip speed, dynamically elongating)
        solidFillPaint.color = roadDashColor
        val dashLen = 46f + speedRatio * 34f
        x = -ROAD_PERIOD - roadOffset
        while (x <= SCENE_WIDTH + ROAD_PERIOD) {
            scratchRect.set(x, 170.5f, x + dashLen, 173.9f)
            canvas.drawRoundRect(scratchRect, 1.7f, 1.7f, solidFillPaint)
            x += ROAD_PERIOD
        }

        // 4. Foreground asphalt texture streaks (1.35x speed)
        val fgAlpha = ((roadDashColor ushr 24) * (0.42f + speedRatio * 0.25f)).roundToInt().coerceIn(0, 255)
        solidFillPaint.color = ColorUtils.setAlphaComponent(roadDashColor, fgAlpha)
        val streakLen1 = 22f + speedRatio * 38f
        val streakLen2 = 16f + speedRatio * 28f
        x = -ASPHALT_PERIOD - asphaltOffset
        while (x <= SCENE_WIDTH + ASPHALT_PERIOD) {
            scratchRect.set(x, 177.8f, x + streakLen1, 179.4f)
            canvas.drawRoundRect(scratchRect, 0.8f, 0.8f, solidFillPaint)
            scratchRect.set(x + 76f, 181.4f, x + 76f + streakLen2, 182.8f)
            canvas.drawRoundRect(scratchRect, 0.7f, 0.7f, solidFillPaint)
            x += ASPHALT_PERIOD
        }
    }

    private fun drawGroundShadows(canvas: Canvas) {
        // Underbody ambient floor shadow
        solidFillPaint.color = floorShadowColor
        shadowRect.set(CAR_LEFT + 6f, ROAD_Y - 5.8f, CAR_LEFT + CAR_DRAW_W - 4f, ROAD_Y + 6.8f)
        canvas.drawOval(shadowRect, solidFillPaint)

        // Deep tire contact patch shadows
        solidFillPaint.color = tireShadowColor
        shadowRect.set(rearWheelCx - 31f, ROAD_Y - 3.5f, rearWheelCx + 31f, ROAD_Y + 3.9f)
        canvas.drawOval(shadowRect, solidFillPaint)

        shadowRect.set(frontWheelCx - 31f, ROAD_Y - 3.5f, frontWheelCx + 31f, ROAD_Y + 3.9f)
        canvas.drawOval(shadowRect, solidFillPaint)
    }

    private fun drawHeadlightAndTaillightGlow(canvas: Canvas) {
        // Multi-layer forward headlight cones + luminous lens glow
        canvas.drawPath(headlightWideBeamPath, headlightWideBeamPaint)
        canvas.drawPath(headlightCoreBeamPath, headlightCoreBeamPaint)
        canvas.drawCircle(headlightX, headlightY, 17f, headlightLensGlowPaint)

        // Warm core pinpoint on teardrop headlamp
        solidFillPaint.color = 0xE6FFF9E6.toInt()
        canvas.drawCircle(headlightX + 1.5f, headlightY + 0.5f, 4.2f, solidFillPaint)

        // Ruby taillight LED halo + bright core accent
        canvas.drawCircle(taillightX, taillightY, 24f, taillightHaloPaint)
        solidFillPaint.color = 0xCCFF8A8A.toInt()
        scratchRect.set(taillightX - 3.5f, taillightY - 8.5f, taillightX + 3.5f, taillightY + 7.5f)
        canvas.drawOval(scratchRect, solidFillPaint)
    }

    private fun drawRoadLightSpills(canvas: Canvas) {
        scratchRect.set(headlightX - 6f, ROAD_Y - 2f, SCENE_WIDTH, ROAD_Y + 9f)
        canvas.drawOval(scratchRect, headlightRoadSpillPaint)

        scratchRect.set(taillightX - 42f, ROAD_Y - 6f, taillightX + 38f, ROAD_Y + 9f)
        canvas.drawOval(scratchRect, taillightRoadSpillPaint)
    }

    private fun drawWheelAssembly(canvas: Canvas, cx: Float, cy: Float, isFront: Boolean) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(wheelScale, wheelScale)

        // 1. Deep tire backing & dark inner alloy barrel (sits BEHIND brake rotor)
        solidFillPaint.color = 0xFF0E1215.toInt()
        canvas.drawCircle(0f, 0f, 30.8f, solidFillPaint)
        canvas.drawCircle(0f, 0f, 21.2f, innerBarrelPaint)

        // 2. ROTATING outer hollow tire rubber ring (+wheelDeg clockwise)
        canvas.save()
        canvas.rotate(wheelDeg)
        canvas.drawCircle(0f, 0f, 26.2f, tireRingPaint)
        canvas.drawCircle(0f, 0f, 30.4f, tireShoulderPaint)
        solidFillPaint.color = 0xFF333940.toInt()
        canvas.drawPath(treadNotchesPath, solidFillPaint)
        solidFillPaint.color = 0xFF282E35.toInt()
        canvas.drawPath(sidewallMarksPath, solidFillPaint)
        canvas.restore()

        // Non-rotating radial rubber sidewall sheen ring
        canvas.drawCircle(0f, 0f, 26.2f, tireSidewallSheenPaint)

        // 3. STATIONARY Brake Assembly (drawn BEFORE rotating spokes — NEVER rotates!)
        canvas.drawCircle(0f, 0f, 17.4f, rotorPaint)
        solidStrokePaint.color = 0x36F0F4F8
        solidStrokePaint.strokeWidth = 0.65f
        canvas.drawCircle(0f, 0f, 13.4f, solidStrokePaint)
        canvas.drawPath(rotorVentsPath, rotorSlotPaint)

        // Dark machined rotor center hat
        solidFillPaint.color = 0xFF2A3138.toInt()
        canvas.drawCircle(0f, 0f, 7.6f, solidFillPaint)
        solidStrokePaint.color = 0x45DCE4EA
        solidStrokePaint.strokeWidth = 0.6f
        canvas.drawCircle(0f, 0f, 7.6f, solidStrokePaint)

        // Sculpted 3D-shaded Brake Caliper (RED, SILVER, or MINT) with mounting bolts
        val caliperPath = if (isFront) frontCaliperPath else rearCaliperPath
        val caliperHiPath = if (isFront) frontCaliperHighlightPath else rearCaliperHighlightPath
        canvas.drawPath(caliperPath, caliperFillPaint)
        canvas.drawPath(caliperHiPath, caliperHighlightPaint)
        canvas.drawPath(caliperPath, caliperStrokePaint)

        solidFillPaint.color = 0xFFD9E1E7.toInt()
        if (isFront) {
            canvas.drawCircle(-13.68f, -7.90f, 0.9f, solidFillPaint)
            canvas.drawCircle(-9.29f, -12.78f, 0.9f, solidFillPaint)
        } else {
            canvas.drawCircle(9.36f, -11.98f, 0.85f, solidFillPaint)
            canvas.drawCircle(12.89f, -8.05f, 0.85f, solidFillPaint)
        }

        // 4. ROTATING Alloy Rim Lip, Selectable Spokes, Center Cap & 4 Lug Nuts
        canvas.save()
        canvas.rotate(wheelDeg)

        solidStrokePaint.color = 0xB80E1216.toInt()
        solidStrokePaint.strokeWidth = 1.0f
        canvas.drawCircle(0f, 0f, 22.5f, solidStrokePaint)

        canvas.drawCircle(0f, 0f, 21.0f, rimLipPaint)
        solidStrokePaint.color = 0x8AF2F6F9.toInt()
        solidStrokePaint.strokeWidth = 0.8f
        canvas.drawCircle(0f, 0f, 19.4f, solidStrokePaint)

        when (wheelStyle) {
            WheelStyle.TE37 -> {
                spokeStrokePaint.strokeWidth = 0.42f
                canvas.drawPath(te37SpokePath, spokeFillPaint)
                canvas.drawPath(te37SpokePath, spokeStrokePaint)
                solidFillPaint.color = 0x3AF4F7F9
                canvas.drawPath(te37SpokeAccentPath, solidFillPaint)
            }
            WheelStyle.RPF1 -> {
                spokeStrokePaint.strokeWidth = 0.32f
                canvas.drawPath(rpf1SpokePath, spokeFillPaint)
                canvas.drawPath(rpf1SpokePath, spokeStrokePaint)
                solidStrokePaint.color = 0x7A4F5861
                solidStrokePaint.strokeWidth = 0.65f
                canvas.drawCircle(0f, 0f, 7.8f, solidStrokePaint)
            }
            WheelStyle.WORK -> {
                spokeStrokePaint.strokeWidth = 0.30f
                canvas.drawPath(workSpokePath, spokeFillPaint)
                canvas.drawPath(workSpokePath, spokeStrokePaint)
                solidFillPaint.color = 0xCCEDF2F6.toInt()
                canvas.drawPath(workLipRivetsPath, solidFillPaint)
            }
        }

        // Center hub cap & 4x100 PCD recessed lug nuts
        canvas.drawCircle(0f, 0f, 6.5f, hubFillPaint)
        solidStrokePaint.color = 0xFF49525B.toInt()
        solidStrokePaint.strokeWidth = 0.7f
        canvas.drawCircle(0f, 0f, 6.5f, solidStrokePaint)

        solidFillPaint.color = 0xFF262C32.toInt()
        canvas.drawCircle(0f, 0f, 2.9f, solidFillPaint)
        solidStrokePaint.color = 0x6ADCE4EA
        solidStrokePaint.strokeWidth = 0.55f
        canvas.drawCircle(0f, 0f, 2.0f, solidStrokePaint)

        drawLugNut(canvas, 0f, -4.6f)
        drawLugNut(canvas, 4.6f, 0f)
        drawLugNut(canvas, 0f, 4.6f)
        drawLugNut(canvas, -4.6f, 0f)

        canvas.restore()

        // 5. High-Speed Rim Motion Streaks (>= 50 km/h)
        if (currentSpeedKmh >= 50f) {
            drawWheelMotionStreaks(canvas)
        }

        // 6. Static studio lighting sheen
        canvas.drawCircle(0f, 0f, 22.4f, wheelSheenPaint)

        canvas.restore()
    }

    private fun drawLugNut(canvas: Canvas, x: Float, y: Float) {
        solidFillPaint.color = 0xFF1A2026.toInt()
        canvas.drawCircle(x, y, 1.32f, solidFillPaint)
        solidFillPaint.color = 0xFFEBF0F4.toInt()
        canvas.drawCircle(x, y, 0.85f, solidFillPaint)
    }

    private fun drawWheelMotionStreaks(canvas: Canvas) {
        val factor = ((currentSpeedKmh - 50f) / 110f).coerceIn(0f, 1f)
        val sweep = 34f + factor * 58f
        val baseAngle = (wheelDeg * 1.35f) % 360f

        val alphaOuter = ((0.12f + factor * 0.24f) * 255f).roundToInt().coerceIn(0, 255)
        wheelMotionArcPaint.color = ColorUtils.setAlphaComponent(0xFFF0F4F8.toInt(), alphaOuter)
        wheelMotionArcPaint.strokeWidth = 1.5f + factor * 1.1f
        motionArcRect.set(-16.8f, -16.8f, 16.8f, 16.8f)
        canvas.drawArc(motionArcRect, baseAngle, sweep, false, wheelMotionArcPaint)
        canvas.drawArc(motionArcRect, (baseAngle + 180f) % 360f, sweep, false, wheelMotionArcPaint)

        val alphaInner = ((0.09f + factor * 0.18f) * 255f).roundToInt().coerceIn(0, 255)
        wheelMotionArcPaint.color = ColorUtils.setAlphaComponent(0xFFD8E0E7.toInt(), alphaInner)
        wheelMotionArcPaint.strokeWidth = 1.1f + factor * 0.75f
        motionArcRect.set(-12.0f, -12.0f, 12.0f, 12.0f)
        canvas.drawArc(motionArcRect, (baseAngle + 75f) % 360f, sweep * 0.85f, false, wheelMotionArcPaint)
        canvas.drawArc(motionArcRect, (baseAngle + 255f) % 360f, sweep * 0.85f, false, wheelMotionArcPaint)
    }

    private fun drawAerodynamicSlipstream(canvas: Canvas) {
        val intensity = ((currentSpeedKmh - 25f) / 85f).coerceIn(0f, 1f)
        val speedBoost = ((currentSpeedKmh - 60f) / 100f).coerceIn(0f, 1f)

        val lenScale = 1f + intensity * 0.65f + speedBoost * 0.45f
        drawAirStreak(canvas, 210f, 11f, 62f * lenScale, 1.25f, 0.28f + intensity * 0.34f)
        drawAirStreak(canvas, 420f, 24f, 76f * lenScale, 1.15f, 0.22f + intensity * 0.30f)
        drawAirStreak(canvas, 95f, 38f, 52f * lenScale, 1.05f, 0.20f + intensity * 0.26f)
        if (currentSpeedKmh >= 60f) {
            drawAirStreak(canvas, 320f, 52f, 68f * lenScale, 1.0f, 0.16f + speedBoost * 0.24f)
            drawAirStreak(canvas, 510f, 150f, 58f * lenScale, 1.1f, 0.14f + speedBoost * 0.22f)
        }

        val t1 = ((slipOffset % SLIP_PERIOD) / SLIP_PERIOD).coerceIn(0f, 1f)
        val fade1 = sin(t1 * PI).toFloat()
        val shift1 = -t1 * 34f
        val curveAlpha1 = ((0.16f + intensity * 0.30f + speedBoost * 0.16f) * fade1 * 255f)
            .roundToInt()
            .coerceIn(0, 255)
        if (curveAlpha1 > 0) {
            canvas.save()
            canvas.translate(shift1, 0f)
            solidStrokePaint.color = ColorUtils.setAlphaComponent(airflowBaseColor, curveAlpha1)
            solidStrokePaint.strokeWidth = 1.25f + speedBoost * 0.55f
            canvas.drawPath(slipstreamCurve1, solidStrokePaint)
            canvas.restore()
        }

        if (currentSpeedKmh >= 50f) {
            val t2 = (t1 + 0.5f) % 1f
            val fade2 = sin(t2 * PI).toFloat()
            val shift2 = -t2 * 38f
            val curveAlpha2 = ((0.12f + speedBoost * 0.28f) * fade2 * 255f)
                .roundToInt()
                .coerceIn(0, 255)
            if (curveAlpha2 > 0) {
                canvas.save()
                canvas.translate(shift2, 0f)
                solidStrokePaint.color = ColorUtils.setAlphaComponent(airflowBaseColor, curveAlpha2)
                solidStrokePaint.strokeWidth = 1.05f + speedBoost * 0.45f
                canvas.drawPath(slipstreamCurve2, solidStrokePaint)
                canvas.restore()
            }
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
        val x = ((baseX - airOffset + 120f) % AIR_WRAP_WIDTH + AIR_WRAP_WIDTH) % AIR_WRAP_WIDTH - 120f
        solidStrokePaint.color = ColorUtils.setAlphaComponent(airflowBaseColor, alpha)
        solidStrokePaint.strokeWidth = strokeW
        canvas.drawLine(x, y, x + len, y, solidStrokePaint)
    }

    private fun applyThemePalette(dark: Boolean) {
        if (dark) {
            roadBaseColor = 0x12ECEFE9
            roadDashColor = 0x62ECEFE9
            roadHorizonColor = 0x1EECEFE9
            roadCurbColor = 0x2EECEFE9
            roadEdgeColor = 0x22ECEFE9
            wetRoadSheenColor = 0x1E8CA4B8
            floorShadowColor = 0x940B0E0D.toInt()
            tireShadowColor = 0xD2090C0B.toInt()
            sunOuterColor = 0xFF4A2E20.toInt()
            sunInnerColor = 0xFFF4BFA2.toInt()
            cloudBaseColor = 0xFF6E7A74.toInt()
            rainBaseColor = 0xFFB8C1EC.toInt()
            airflowBaseColor = 0xFF8EA0AD.toInt()
        } else {
            roadBaseColor = 0x161E2622
            roadDashColor = 0x5E1E2622
            roadHorizonColor = 0x1E1E2622
            roadCurbColor = 0x2E1E2622
            roadEdgeColor = 0x221D2420
            wetRoadSheenColor = 0x1A5F7382
            floorShadowColor = 0x33161C19
            tireShadowColor = 0x780E1210
            sunOuterColor = 0xFFFCE5D8.toInt()
            sunInnerColor = 0xFFD48257.toInt()
            cloudBaseColor = 0xFF7A857F.toInt()
            rainBaseColor = 0xFF6B74B8.toInt()
            airflowBaseColor = 0xFF6D7B84.toInt()
        }
    }

    private fun buildRotorVentsPath(): Path {
        val path = Path()
        val count = 12
        for (i in 0 until count) {
            val deg = i * (360f / count)
            val rad1 = Math.toRadians(deg.toDouble())
            val rad2 = Math.toRadians((deg + 10.0))
            val x1 = (cos(rad1) * 9.6).toFloat()
            val y1 = (sin(rad1) * 9.6).toFloat()
            val x2 = (cos(rad2) * 15.8).toFloat()
            val y2 = (sin(rad2) * 15.8).toFloat()
            path.moveTo(x1, y1)
            path.lineTo(x2, y2)
        }
        return path
    }

    private fun buildTreadNotchesPath(): Path {
        val path = Path()
        val tmp = Path()
        val matrix = Matrix()
        val notchRect = RectF(-1.25f, -30.7f, 1.25f, -27.6f)
        for (i in 0 until 16) {
            matrix.setRotate(i * 22.5f)
            tmp.reset()
            tmp.addRoundRect(notchRect, 0.8f, 0.8f, Path.Direction.CW)
            tmp.transform(matrix)
            path.addPath(tmp)
        }
        return path
    }

    private fun buildSidewallMarksPath(): Path {
        val path = Path()
        val tmp = Path()
        val matrix = Matrix()
        val markRect = RectF(-2.3f, -26.5f, 2.3f, -25.3f)
        for (i in 0 until 8) {
            matrix.setRotate(i * 45f + 11f)
            tmp.reset()
            tmp.addRoundRect(markRect, 0.55f, 0.55f, Path.Direction.CW)
            tmp.transform(matrix)
            path.addPath(tmp)
        }
        return path
    }

    private fun buildWorkLipRivetsPath(): Path {
        val path = Path()
        val count = 20
        for (i in 0 until count) {
            val rad = Math.toRadians(i * (360.0 / count))
            val rx = (cos(rad) * 19.9).toFloat()
            val ry = (sin(rad) * 19.9).toFloat()
            path.addCircle(rx, ry, 0.52f, Path.Direction.CW)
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
        private const val ROAD_Y = 166f

        // Calibrated from extracted 900x334 img_nissan_march_k13.png
        private const val DEFAULT_BITMAP_ASPECT = 900f / 334f
        private const val CAR_LEFT = 118f
        private const val CAR_DRAW_W = 356f
        private const val BASE_WHEEL_RADIUS = 31f

        private const val REAR_WHEEL_NX = 0.14836f
        private const val REAR_WHEEL_NY = 0.90884f
        private const val FRONT_WHEEL_NX = 0.81366f
        private const val FRONT_WHEEL_NY = 0.90884f
        private const val WHEEL_RADIUS_NW = 0.08419f
        private const val HEADLIGHT_NX = 0.92094f
        private const val HEADLIGHT_NY = 0.59116f
        private const val TAILLIGHT_NX = 0.04517f
        private const val TAILLIGHT_NY = 0.55249f

        private const val HORIZON_PERIOD = 110f
        private const val CURB_PERIOD = 148f
        private const val ROAD_PERIOD = 128f
        private const val ASPHALT_PERIOD = 172f
        private const val AIR_WRAP_WIDTH = 740f
        private const val SLIP_PERIOD = 96f
        private const val CLOUD_WRAP_WIDTH = 720f

        private const val SPEED_TO_PX_PER_SEC = 9.5f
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
