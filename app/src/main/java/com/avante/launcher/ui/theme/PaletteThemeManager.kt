package com.avante.launcher.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.avante.launcher.R
import com.avante.launcher.data.model.PastelPalette

/**
 * Resolved Material Design 3 pastel color tokens for a given [PastelPalette] and light/dark mode.
 * Zero pure `#FFFFFF` or `#000000` is used anywhere in the palette definitions.
 */
data class PaletteColors(
    val surface: Int,
    val elevated: Int,
    val containerHigh: Int,
    val outlineVariant: Int,
    val primary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val tertiaryContainer: Int,
    val onTertiaryContainer: Int,
    val error: Int,
    val errorContainer: Int,
    val onErrorContainer: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val onSurfaceDim: Int,
    val weatherSunnyWash: Int,
    val weatherCloudyWash: Int,
    val weatherRainWash: Int
)

/**
 * Resolves all 4 M3 pastel palettes (Light & Dark) using a Configuration night-mode override
 * context so light/dark tokens always match [isDark] regardless of system night mode.
 */
object PaletteThemeManager {

    fun resolve(context: Context, palette: PastelPalette, isDark: Boolean): PaletteColors {
        val config = Configuration(context.resources.configuration)
        val nightModeBits = if (isDark) {
            Configuration.UI_MODE_NIGHT_YES
        } else {
            Configuration.UI_MODE_NIGHT_NO
        }
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightModeBits
        val themedContext = context.createConfigurationContext(config)

        val tokenSet = tokensFor(palette)
        fun color(@ColorRes id: Int): Int = ContextCompat.getColor(themedContext, id)

        return PaletteColors(
            surface = color(tokenSet.surface),
            elevated = color(tokenSet.elevated),
            containerHigh = color(tokenSet.containerHigh),
            outlineVariant = color(tokenSet.outlineVariant),
            primary = color(tokenSet.primary),
            primaryContainer = color(tokenSet.primaryContainer),
            onPrimaryContainer = color(tokenSet.onPrimaryContainer),
            secondary = color(tokenSet.secondary),
            secondaryContainer = color(tokenSet.secondaryContainer),
            onSecondaryContainer = color(tokenSet.onSecondaryContainer),
            tertiary = color(tokenSet.tertiary),
            tertiaryContainer = color(tokenSet.tertiaryContainer),
            onTertiaryContainer = color(tokenSet.onTertiaryContainer),
            error = color(tokenSet.error),
            errorContainer = color(tokenSet.errorContainer),
            onErrorContainer = color(tokenSet.onErrorContainer),
            onSurface = color(tokenSet.onSurface),
            onSurfaceVariant = color(tokenSet.onSurfaceVariant),
            onSurfaceDim = color(tokenSet.onSurfaceDim),
            weatherSunnyWash = color(tokenSet.weatherSunnyWash),
            weatherCloudyWash = color(tokenSet.weatherCloudyWash),
            weatherRainWash = color(tokenSet.weatherRainWash)
        )
    }

    fun pillDrawable(
        fillColor: Int,
        strokeColor: Int? = null,
        strokeWidthPx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 9999f
        setColor(fillColor)
        if (strokeColor != null && strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    fun roundedDrawable(
        fillColor: Int,
        cornerRadiusPx: Float,
        strokeColor: Int? = null,
        strokeWidthPx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = cornerRadiusPx
        setColor(fillColor)
        if (strokeColor != null && strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    fun circleDrawable(
        fillColor: Int,
        strokeColor: Int? = null,
        strokeWidthPx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fillColor)
        if (strokeColor != null && strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    private data class PaletteTokenSet(
        @ColorRes val surface: Int,
        @ColorRes val elevated: Int,
        @ColorRes val containerHigh: Int,
        @ColorRes val outlineVariant: Int,
        @ColorRes val primary: Int,
        @ColorRes val primaryContainer: Int,
        @ColorRes val onPrimaryContainer: Int,
        @ColorRes val secondary: Int,
        @ColorRes val secondaryContainer: Int,
        @ColorRes val onSecondaryContainer: Int,
        @ColorRes val tertiary: Int,
        @ColorRes val tertiaryContainer: Int,
        @ColorRes val onTertiaryContainer: Int,
        @ColorRes val error: Int,
        @ColorRes val errorContainer: Int,
        @ColorRes val onErrorContainer: Int,
        @ColorRes val onSurface: Int,
        @ColorRes val onSurfaceVariant: Int,
        @ColorRes val onSurfaceDim: Int,
        @ColorRes val weatherSunnyWash: Int,
        @ColorRes val weatherCloudyWash: Int,
        @ColorRes val weatherRainWash: Int
    )

    private fun tokensFor(palette: PastelPalette): PaletteTokenSet = when (palette) {
        PastelPalette.SAGE_MINT -> PaletteTokenSet(
            surface = R.color.palette_sage_surface,
            elevated = R.color.palette_sage_surface_elevated,
            containerHigh = R.color.palette_sage_surface_container_high,
            outlineVariant = R.color.palette_sage_outline,
            primary = R.color.palette_sage_primary,
            primaryContainer = R.color.palette_sage_primary_container,
            onPrimaryContainer = R.color.palette_sage_on_primary_container,
            secondary = R.color.palette_sage_secondary,
            secondaryContainer = R.color.palette_sage_secondary_container,
            onSecondaryContainer = R.color.palette_sage_on_secondary_container,
            tertiary = R.color.palette_sage_tertiary,
            tertiaryContainer = R.color.palette_sage_tertiary_container,
            onTertiaryContainer = R.color.palette_sage_on_tertiary_container,
            error = R.color.palette_sage_error,
            errorContainer = R.color.palette_sage_error_container,
            onErrorContainer = R.color.palette_sage_on_error_container,
            onSurface = R.color.palette_sage_on_surface,
            onSurfaceVariant = R.color.palette_sage_on_surface_variant,
            onSurfaceDim = R.color.palette_sage_on_surface_dim,
            weatherSunnyWash = R.color.palette_sage_amb_sunny,
            weatherCloudyWash = R.color.palette_sage_amb_cloudy,
            weatherRainWash = R.color.palette_sage_amb_rain
        )
        PastelPalette.EARTH_TERRACOTTA -> PaletteTokenSet(
            surface = R.color.palette_terracotta_surface,
            elevated = R.color.palette_terracotta_surface_elevated,
            containerHigh = R.color.palette_terracotta_surface_container_high,
            outlineVariant = R.color.palette_terracotta_outline,
            primary = R.color.palette_terracotta_primary,
            primaryContainer = R.color.palette_terracotta_primary_container,
            onPrimaryContainer = R.color.palette_terracotta_on_primary_container,
            secondary = R.color.palette_terracotta_secondary,
            secondaryContainer = R.color.palette_terracotta_secondary_container,
            onSecondaryContainer = R.color.palette_terracotta_on_secondary_container,
            tertiary = R.color.palette_terracotta_tertiary,
            tertiaryContainer = R.color.palette_terracotta_tertiary_container,
            onTertiaryContainer = R.color.palette_terracotta_on_tertiary_container,
            error = R.color.palette_terracotta_error,
            errorContainer = R.color.palette_terracotta_error_container,
            onErrorContainer = R.color.palette_terracotta_on_error_container,
            onSurface = R.color.palette_terracotta_on_surface,
            onSurfaceVariant = R.color.palette_terracotta_on_surface_variant,
            onSurfaceDim = R.color.palette_terracotta_on_surface_dim,
            weatherSunnyWash = R.color.palette_terracotta_amb_sunny,
            weatherCloudyWash = R.color.palette_terracotta_amb_cloudy,
            weatherRainWash = R.color.palette_terracotta_amb_rain
        )
        PastelPalette.SKY_BREEZE -> PaletteTokenSet(
            surface = R.color.palette_sky_surface,
            elevated = R.color.palette_sky_surface_elevated,
            containerHigh = R.color.palette_sky_surface_container_high,
            outlineVariant = R.color.palette_sky_outline,
            primary = R.color.palette_sky_primary,
            primaryContainer = R.color.palette_sky_primary_container,
            onPrimaryContainer = R.color.palette_sky_on_primary_container,
            secondary = R.color.palette_sky_secondary,
            secondaryContainer = R.color.palette_sky_secondary_container,
            onSecondaryContainer = R.color.palette_sky_on_secondary_container,
            tertiary = R.color.palette_sky_tertiary,
            tertiaryContainer = R.color.palette_sky_tertiary_container,
            onTertiaryContainer = R.color.palette_sky_on_tertiary_container,
            error = R.color.palette_sky_error,
            errorContainer = R.color.palette_sky_error_container,
            onErrorContainer = R.color.palette_sky_on_error_container,
            onSurface = R.color.palette_sky_on_surface,
            onSurfaceVariant = R.color.palette_sky_on_surface_variant,
            onSurfaceDim = R.color.palette_sky_on_surface_dim,
            weatherSunnyWash = R.color.palette_sky_amb_sunny,
            weatherCloudyWash = R.color.palette_sky_amb_cloudy,
            weatherRainWash = R.color.palette_sky_amb_rain
        )
        PastelPalette.ROSE_QUARTZ -> PaletteTokenSet(
            surface = R.color.palette_rose_surface,
            elevated = R.color.palette_rose_surface_elevated,
            containerHigh = R.color.palette_rose_surface_container_high,
            outlineVariant = R.color.palette_rose_outline,
            primary = R.color.palette_rose_primary,
            primaryContainer = R.color.palette_rose_primary_container,
            onPrimaryContainer = R.color.palette_rose_on_primary_container,
            secondary = R.color.palette_rose_secondary,
            secondaryContainer = R.color.palette_rose_secondary_container,
            onSecondaryContainer = R.color.palette_rose_on_secondary_container,
            tertiary = R.color.palette_rose_tertiary,
            tertiaryContainer = R.color.palette_rose_tertiary_container,
            onTertiaryContainer = R.color.palette_rose_on_tertiary_container,
            error = R.color.palette_rose_error,
            errorContainer = R.color.palette_rose_error_container,
            onErrorContainer = R.color.palette_rose_on_error_container,
            onSurface = R.color.palette_rose_on_surface,
            onSurfaceVariant = R.color.palette_rose_on_surface_variant,
            onSurfaceDim = R.color.palette_rose_on_surface_dim,
            weatherSunnyWash = R.color.palette_rose_amb_sunny,
            weatherCloudyWash = R.color.palette_rose_amb_cloudy,
            weatherRainWash = R.color.palette_rose_amb_rain
        )
    }
}
