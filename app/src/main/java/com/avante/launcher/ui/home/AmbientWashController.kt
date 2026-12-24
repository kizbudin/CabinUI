package com.avante.launcher.ui.home

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.avante.launcher.R
import com.avante.launcher.data.model.MediaState
import com.avante.launcher.data.model.WeatherCondition
import com.avante.launcher.ui.theme.PaletteColors
import kotlin.math.max

/**
 * Renders lightweight solid [GradientDrawable.RADIAL_GRADIENT] ambient washes
 * (weather at cockpit left, music Palette pastel at media right) with zero RenderEffect blur.
 */
class AmbientWashController(
    context: Context,
    private val weatherWashView: View,
    private val musicWashView: View
) {

    private val appContext = context.applicationContext
    private val argbEvaluator = ArgbEvaluator()

    private val weatherDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        gradientType = GradientDrawable.RADIAL_GRADIENT
        setGradientCenter(0.18f, 0.42f)
    }

    private val musicDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        gradientType = GradientDrawable.RADIAL_GRADIENT
        setGradientCenter(0.76f, 0.28f)
    }

    private var paletteColors: PaletteColors? = null
    private var currentWeatherColor: Int =
        ContextCompat.getColor(appContext, R.color.amb_weather_sunny)
    private var currentMusicColor: Int =
        ContextCompat.getColor(appContext, R.color.amb_music_default)

    private var weatherAnimator: ValueAnimator? = null
    private var musicAnimator: ValueAnimator? = null

    init {
        weatherWashView.background = weatherDrawable
        musicWashView.background = musicDrawable

        weatherWashView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val radius = max(v.width, v.height) * 0.56f
            if (radius > 0f) {
                weatherDrawable.gradientRadius = radius
            }
        }
        musicWashView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val radius = max(v.width, v.height) * 0.52f
            if (radius > 0f) {
                musicDrawable.gradientRadius = radius
            }
        }

        applyDirectWash(weatherDrawable, currentWeatherColor)
        applyDrawableColor(musicDrawable, currentMusicColor, MUSIC_ALPHA)
    }

    fun applyPalette(
        colors: PaletteColors,
        condition: WeatherCondition,
        mediaState: MediaState,
        isNightMode: Boolean
    ) {
        paletteColors = colors
        updateWeather(condition, isNightMode)
        updateMusic(mediaState, isNightMode)
    }

    fun updateWeather(condition: WeatherCondition, isNightMode: Boolean) {
        val colors = paletteColors
        val targetColor = if (colors != null) {
            when (condition) {
                WeatherCondition.SUNNY -> colors.weatherSunnyWash
                WeatherCondition.CLOUDY -> colors.weatherCloudyWash
                WeatherCondition.RAIN -> colors.weatherRainWash
            }
        } else {
            val colorRes = when (condition) {
                WeatherCondition.SUNNY -> R.color.amb_weather_sunny
                WeatherCondition.CLOUDY -> R.color.amb_weather_cloudy
                WeatherCondition.RAIN -> R.color.amb_weather_rain
            }
            val raw = ContextCompat.getColor(appContext, colorRes)
            val alpha = if (isNightMode) DARK_WEATHER_ALPHA else LIGHT_WEATHER_ALPHA
            ColorUtils.setAlphaComponent(raw, (alpha * 255).toInt().coerceIn(0, 255))
        }

        if (targetColor == currentWeatherColor) {
            applyDirectWash(weatherDrawable, targetColor)
            return
        }

        weatherAnimator?.cancel()
        val startColor = currentWeatherColor
        weatherAnimator = ValueAnimator.ofObject(argbEvaluator, startColor, targetColor).apply {
            duration = TRANSITION_DURATION_MS
            addUpdateListener { anim ->
                val color = anim.animatedValue as Int
                currentWeatherColor = color
                applyDirectWash(weatherDrawable, color)
            }
            start()
        }
    }

    fun updateMusic(mediaState: MediaState, isNightMode: Boolean) {
        val defaultColor = paletteColors?.primaryContainer
            ?: ContextCompat.getColor(appContext, R.color.amb_music_default)
        val targetColor = (if (isNightMode) {
            mediaState.accentColorDark
        } else {
            mediaState.accentColorLight
        }) ?: defaultColor

        if (targetColor == currentMusicColor) {
            applyDrawableColor(musicDrawable, targetColor, MUSIC_ALPHA)
            return
        }

        musicAnimator?.cancel()
        val startColor = currentMusicColor
        musicAnimator = ValueAnimator.ofObject(argbEvaluator, startColor, targetColor).apply {
            duration = TRANSITION_DURATION_MS
            addUpdateListener { anim ->
                val color = anim.animatedValue as Int
                currentMusicColor = color
                applyDrawableColor(musicDrawable, color, MUSIC_ALPHA)
            }
            start()
        }
    }

    fun release() {
        weatherAnimator?.cancel()
        musicAnimator?.cancel()
        weatherAnimator = null
        musicAnimator = null
    }

    private fun applyDirectWash(drawable: GradientDrawable, @ColorInt startColor: Int) {
        val endColor = Color.argb(
            0,
            Color.red(startColor),
            Color.green(startColor),
            Color.blue(startColor)
        )
        drawable.colors = intArrayOf(startColor, endColor)
    }

    private fun applyDrawableColor(
        drawable: GradientDrawable,
        @ColorInt baseColor: Int,
        alphaFraction: Float
    ) {
        val startAlpha = (alphaFraction * 255).toInt().coerceIn(0, 255)
        val startColor = ColorUtils.setAlphaComponent(baseColor, startAlpha)
        val endColor = ColorUtils.setAlphaComponent(baseColor, 0)
        drawable.colors = intArrayOf(startColor, endColor)
    }

    companion object {
        private const val LIGHT_WEATHER_ALPHA = 0.88f
        private const val DARK_WEATHER_ALPHA = 0.64f
        private const val MUSIC_ALPHA = 0.72f
        private const val TRANSITION_DURATION_MS = 420L
    }
}
