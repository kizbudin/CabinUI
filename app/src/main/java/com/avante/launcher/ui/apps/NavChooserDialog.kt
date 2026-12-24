package com.avante.launcher.ui.apps

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDialog
import androidx.core.content.ContextCompat
import com.avante.launcher.R
import com.avante.launcher.data.model.NavAppTarget
import com.avante.launcher.databinding.DialogNavChooserBinding

/**
 * Centered M3 pastel sheet triggered by long-pressing the `Peta` dock button.
 * Lets the driver choose Google Maps, Maps Lite, or Waze while checking actual
 * installation status cleanly (e.g., Waze is not preinstalled on AC8257 head units).
 */
class NavChooserDialog(
    context: Context,
    private val currentDefault: NavAppTarget,
    private val onSelectTarget: (NavAppTarget) -> Unit,
    private val onSelectMapsLite: (() -> Unit)? = null
) : AppCompatDialog(context) {

    private lateinit var binding: DialogNavChooserBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = DialogNavChooserBinding.inflate(layoutInflater)
        setContentView(binding.root)

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            setDimAmount(0.36f)
        }

        bindOptions()
        binding.btnCloseNavChooser.setOnClickListener { dismiss() }
    }

    private fun bindOptions() {
        val gmapsInstalled = isPackageLaunchable(NavAppTarget.GMAPS.packageName)
        val mapsLiteInstalled = isPackageLaunchable(MAPS_LITE_PACKAGE)
        val wazeInstalled = isPackageLaunchable(NavAppTarget.WAZE.packageName)

        bindIcon(binding.ivGmapsIcon, NavAppTarget.GMAPS.packageName, R.drawable.ic_dock_maps)
        bindIcon(binding.ivMapsLiteIcon, MAPS_LITE_PACKAGE, R.drawable.ic_dock_maps)
        bindIcon(binding.ivWazeIcon, NavAppTarget.WAZE.packageName, R.drawable.ic_nav_arrow)

        // Google Maps
        val isGmapsDefault = currentDefault == NavAppTarget.GMAPS && gmapsInstalled
        binding.optionGmaps.alpha = if (gmapsInstalled) 1f else DISABLED_ALPHA
        binding.tvGmapsStatus.text = context.getString(
            if (gmapsInstalled) R.string.nav_status_installed_format else R.string.nav_status_not_installed_format,
            NavAppTarget.GMAPS.packageName
        )
        styleBadge(
            badge = binding.badgeGmaps,
            text = context.getString(
                when {
                    isGmapsDefault -> R.string.nav_badge_default
                    gmapsInstalled -> R.string.nav_badge_select
                    else -> R.string.nav_badge_not_installed
                }
            ),
            selected = isGmapsDefault
        )
        binding.optionGmaps.setOnClickListener {
            if (gmapsInstalled) {
                onSelectTarget(NavAppTarget.GMAPS)
                dismiss()
            } else {
                showNotInstalledToast(context.getString(R.string.nav_gmaps))
            }
        }

        // Google Maps Lite
        val isMapsLiteFallback = currentDefault == NavAppTarget.GMAPS && !gmapsInstalled && mapsLiteInstalled
        binding.optionMapsLite.alpha = if (mapsLiteInstalled) 1f else DISABLED_ALPHA
        binding.tvMapsLiteStatus.text = context.getString(
            if (mapsLiteInstalled) R.string.nav_status_installed_format else R.string.nav_status_not_installed_format,
            MAPS_LITE_PACKAGE
        )
        styleBadge(
            badge = binding.badgeMapsLite,
            text = context.getString(
                when {
                    isMapsLiteFallback -> R.string.nav_badge_default_fallback
                    mapsLiteInstalled -> R.string.nav_badge_open
                    else -> R.string.nav_badge_not_installed
                }
            ),
            selected = isMapsLiteFallback
        )
        binding.optionMapsLite.setOnClickListener {
            if (mapsLiteInstalled) {
                if (onSelectMapsLite != null) {
                    onSelectMapsLite.invoke()
                } else {
                    onSelectTarget(NavAppTarget.GMAPS)
                    launchPackage(MAPS_LITE_PACKAGE)
                }
                dismiss()
            } else {
                showNotInstalledToast(context.getString(R.string.nav_maps_lite))
            }
        }

        // Waze
        val isWazeDefault = currentDefault == NavAppTarget.WAZE && wazeInstalled
        binding.optionWaze.alpha = if (wazeInstalled) 1f else DISABLED_ALPHA
        binding.tvWazeStatus.text = context.getString(
            if (wazeInstalled) R.string.nav_status_installed_format else R.string.nav_status_not_installed_format,
            NavAppTarget.WAZE.packageName
        )
        styleBadge(
            badge = binding.badgeWaze,
            text = context.getString(
                when {
                    isWazeDefault -> R.string.nav_badge_default
                    wazeInstalled -> R.string.nav_badge_select
                    else -> R.string.nav_badge_not_installed
                }
            ),
            selected = isWazeDefault
        )
        binding.optionWaze.setOnClickListener {
            if (wazeInstalled) {
                onSelectTarget(NavAppTarget.WAZE)
                dismiss()
            } else {
                showNotInstalledToast(context.getString(R.string.nav_waze))
            }
        }
    }

    private fun bindIcon(imageView: ImageView, packageName: String, fallbackRes: Int) {
        val radiusPx = 12f * context.resources.displayMetrics.density
        imageView.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
            }
        }
        imageView.clipToOutline = true

        val drawable = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
        if (drawable != null) {
            imageView.setImageDrawable(drawable)
        } else {
            imageView.setImageResource(fallbackRes)
        }
    }

    private fun styleBadge(badge: TextView, text: String, selected: Boolean) {
        badge.text = text
        if (selected) {
            badge.setBackgroundResource(R.drawable.bg_pill_primary_container)
            badge.setTextColor(ContextCompat.getColor(context, R.color.md_on_primary_container))
        } else {
            badge.setBackgroundResource(R.drawable.bg_pill_container_high)
            badge.setTextColor(ContextCompat.getColor(context, R.color.md_on_surface_variant))
        }
    }

    private fun isPackageLaunchable(packageName: String): Boolean {
        return context.packageManager.getLaunchIntentForPackage(packageName) != null
    }

    private fun launchPackage(packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun showNotInstalledToast(appName: String) {
        Toast.makeText(
            context,
            "$appName: ${context.getString(R.string.nav_not_installed)}",
            Toast.LENGTH_SHORT
        ).show()
    }

    companion object {
        const val MAPS_LITE_PACKAGE = "com.google.android.apps.mapslite"
        private const val DISABLED_ALPHA = 0.55f
    }
}
