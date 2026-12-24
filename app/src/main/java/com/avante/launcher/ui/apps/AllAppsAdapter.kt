package com.avante.launcher.ui.apps

import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.avante.launcher.R
import com.avante.launcher.data.model.AppInfo
import com.avante.launcher.databinding.ItemAppDrawerBinding
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import kotlin.math.roundToInt

/**
 * 4-column landscape All Apps Drawer adapter with cached PackageManager icons
 * and independent `+ Semat` / `Disematkan` pin toggles synced to Room.
 */
class AllAppsAdapter(
    private val iconProvider: (String) -> Drawable?,
    private val onAppClick: (AppInfo) -> Unit,
    private val onTogglePinClick: (AppInfo) -> Unit
) : ListAdapter<AppInfo, AllAppsAdapter.AppViewHolder>(AppDiffCallback) {

    private val iconCache = LruCache<String, Drawable>(MAX_CACHED_ICONS)
    private var paletteColors: PaletteColors? = null

    fun applyPalette(colors: PaletteColors) {
        paletteColors = colors
        if (itemCount > 0) {
            notifyItemRangeChanged(0, itemCount, PAYLOAD_PALETTE)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppDrawerBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return AppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(
        holder: AppViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.contains(PAYLOAD_PIN_STATE)) {
            holder.bindPinState(getItem(position))
        } else if (payloads.contains(PAYLOAD_PALETTE)) {
            holder.applyCardPalette()
            holder.bindPinState(getItem(position))
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    private fun resolveIcon(packageName: String): Drawable? {
        iconCache.get(packageName)?.let { return it }
        return iconProvider(packageName)?.also { iconCache.put(packageName, it) }
    }

    inner class AppViewHolder(
        private val binding: ItemAppDrawerBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            val radiusPx = binding.root.resources.getDimension(R.dimen.app_card_icon_radius)
            binding.ivAppIcon.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            binding.ivAppIcon.clipToOutline = true
        }

        fun bind(app: AppInfo) {
            binding.tvAppName.text = app.label
            binding.tvAppSubtitle.text = app.packageName

            val icon = resolveIcon(app.packageName)
            if (icon != null) {
                binding.ivAppIcon.setImageDrawable(icon)
            } else {
                binding.ivAppIcon.setImageResource(R.drawable.ic_app_launcher)
            }

            binding.btnAppLaunch.setOnClickListener { onAppClick(app) }
            applyCardPalette()
            bindPinState(app)
        }

        fun applyCardPalette() {
            val colors = paletteColors
            val ctx = binding.root.context
            if (colors != null) {
                val radiusPx = ctx.resources.getDimension(R.dimen.app_card_radius)
                val strokePx = ctx.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
                binding.root.background = PaletteThemeManager.roundedDrawable(
                    fillColor = colors.elevated,
                    cornerRadiusPx = radiusPx,
                    strokeColor = colors.outlineVariant,
                    strokeWidthPx = strokePx
                )
                binding.tvAppName.setTextColor(colors.onSurface)
                binding.tvAppSubtitle.setTextColor(colors.onSurfaceVariant)
            } else {
                binding.root.setBackgroundResource(R.drawable.bg_app_card)
                binding.tvAppName.setTextColor(ContextCompat.getColor(ctx, R.color.md_on_surface))
                binding.tvAppSubtitle.setTextColor(ContextCompat.getColor(ctx, R.color.md_on_surface_variant))
            }
        }

        fun bindPinState(app: AppInfo) {
            val ctx = binding.root.context
            val colors = paletteColors
            if (app.isPinned) {
                binding.tvPinBadge.text = ctx.getString(R.string.apps_pinned)
                if (colors != null) {
                    binding.tvPinBadge.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
                    binding.tvPinBadge.setTextColor(colors.onPrimaryContainer)
                } else {
                    binding.tvPinBadge.setBackgroundResource(R.drawable.bg_pill_primary_container)
                    binding.tvPinBadge.setTextColor(
                        ContextCompat.getColor(ctx, R.color.md_on_primary_container)
                    )
                }
            } else {
                binding.tvPinBadge.text = "+ ${ctx.getString(R.string.apps_pin)}"
                if (colors != null) {
                    binding.tvPinBadge.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
                    binding.tvPinBadge.setTextColor(colors.onSurfaceVariant)
                } else {
                    binding.tvPinBadge.setBackgroundResource(R.drawable.bg_pill_container_high)
                    binding.tvPinBadge.setTextColor(
                        ContextCompat.getColor(ctx, R.color.md_on_surface_variant)
                    )
                }
            }
            binding.btnTogglePin.setOnClickListener { onTogglePinClick(app) }
        }
    }

    private object AppDiffCallback : DiffUtil.ItemCallback<AppInfo>() {
        override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem.packageName == newItem.packageName
        }

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem == newItem
        }

        override fun getChangePayload(oldItem: AppInfo, newItem: AppInfo): Any? {
            return if (oldItem.packageName == newItem.packageName &&
                oldItem.label == newItem.label &&
                oldItem.isPinned != newItem.isPinned
            ) {
                PAYLOAD_PIN_STATE
            } else {
                null
            }
        }
    }

    companion object {
        private const val PAYLOAD_PIN_STATE = "pin_state"
        private const val PAYLOAD_PALETTE = "palette"
        private const val MAX_CACHED_ICONS = 64
    }
}
