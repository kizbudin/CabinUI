package com.avante.launcher.ui.dock

import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.avante.launcher.R
import com.avante.launcher.ui.ActiveOverlay
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import kotlin.math.roundToInt

/**
 * Controls the 5-item Floating Bottom Pill Dock (`Beranda`, `Peta`, `Lirik`, `Kamera`, `Apps`)
 * inside dedicated Row 3 (`84dp`).
 */
class FloatingDockController(
    private val context: Context,
    private val dockContainer: View,
    private val itemHome: LinearLayout,
    private val iconHome: ImageView,
    private val labelHome: TextView,
    private val itemMaps: LinearLayout,
    private val iconMaps: ImageView,
    private val labelMaps: TextView,
    private val itemLyrics: LinearLayout,
    private val iconLyrics: ImageView,
    private val labelLyrics: TextView,
    private val itemCamera: LinearLayout,
    private val iconCamera: ImageView,
    private val labelCamera: TextView,
    private val itemApps: LinearLayout,
    private val iconApps: ImageView,
    private val labelApps: TextView,
    private val onHomeClick: () -> Unit,
    private val onMapsClick: () -> Unit,
    private val onMapsLongClick: () -> Unit,
    private val onLyricsClick: () -> Unit,
    private val onCameraClick: () -> Unit,
    private val onAppsClick: () -> Unit
) {

    private var paletteColors: PaletteColors? = null
    private var currentOverlay: ActiveOverlay = ActiveOverlay.NONE

    init {
        itemHome.setOnClickListener { onHomeClick() }
        itemMaps.setOnClickListener { onMapsClick() }
        itemMaps.setOnLongClickListener {
            onMapsLongClick()
            true
        }
        itemLyrics.setOnClickListener { onLyricsClick() }
        itemCamera.setOnClickListener { onCameraClick() }
        itemApps.setOnClickListener { onAppsClick() }
        updateActiveOverlay(ActiveOverlay.NONE)
    }

    fun applyPalette(colors: PaletteColors) {
        paletteColors = colors
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        dockContainer.background = PaletteThemeManager.pillDrawable(
            fillColor = colors.containerHigh,
            strokeColor = colors.outlineVariant,
            strokeWidthPx = strokePx
        )
        updateActiveOverlay(currentOverlay)
    }

    fun updateActiveOverlay(overlay: ActiveOverlay) {
        currentOverlay = overlay
        setItemActive(itemHome, iconHome, labelHome, overlay == ActiveOverlay.NONE)
        setItemActive(itemMaps, iconMaps, labelMaps, false)
        setItemActive(itemLyrics, iconLyrics, labelLyrics, overlay == ActiveOverlay.LYRICS)
        setItemActive(itemCamera, iconCamera, labelCamera, false)
        setItemActive(itemApps, iconApps, labelApps, overlay == ActiveOverlay.APPS)
    }

    private fun setItemActive(
        container: View,
        icon: ImageView,
        label: TextView,
        active: Boolean
    ) {
        val colors = paletteColors
        if (colors != null) {
            if (active) {
                container.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
                label.setTextColor(colors.onPrimaryContainer)
                icon.imageTintList = ColorStateList.valueOf(colors.onPrimaryContainer)
            } else {
                container.background = null
                label.setTextColor(colors.onSurfaceVariant)
                icon.imageTintList = ColorStateList.valueOf(colors.onSurfaceVariant)
            }
            return
        }

        val activeTextColor = ContextCompat.getColor(context, R.color.md_on_primary_container)
        val inactiveTextColor = ContextCompat.getColor(context, R.color.md_on_surface_variant)
        if (active) {
            container.setBackgroundResource(R.drawable.bg_pill_primary_container)
            label.setTextColor(activeTextColor)
            icon.imageTintList = ColorStateList.valueOf(activeTextColor)
        } else {
            container.background = null
            label.setTextColor(inactiveTextColor)
            icon.imageTintList = ColorStateList.valueOf(inactiveTextColor)
        }
    }
}
