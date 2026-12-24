package com.avante.launcher.ui.home

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.avante.launcher.R
import com.avante.launcher.data.model.AppInfo
import com.avante.launcher.databinding.ItemHomeShortcutBinding
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import kotlin.math.roundToInt

sealed class ShortcutRowItem {
    data class PinnedApp(val app: AppInfo) : ShortcutRowItem()
    data object ManageButton : ShortcutRowItem()
}

/**
 * Horizontal open-canvas adapter for Home pinned app shortcuts + trailing `+ Atur` trigger.
 */
class HomeShortcutsAdapter(
    private val iconProvider: (String) -> Drawable?,
    private val onAppClick: (AppInfo) -> Unit,
    private val onManageClick: () -> Unit
) : ListAdapter<ShortcutRowItem, HomeShortcutsAdapter.ShortcutViewHolder>(DiffCallback) {

    private var paletteColors: PaletteColors? = null

    fun applyPalette(colors: PaletteColors) {
        paletteColors = colors
        if (itemCount > 0) {
            notifyItemRangeChanged(0, itemCount)
        }
    }

    fun submitApps(apps: List<AppInfo>) {
        val items = apps.map { ShortcutRowItem.PinnedApp(it) } + ShortcutRowItem.ManageButton
        submitList(items)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ShortcutViewHolder {
        val binding = ItemHomeShortcutBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ShortcutViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ShortcutViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ShortcutViewHolder(
        private val binding: ItemHomeShortcutBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ShortcutRowItem) {
            val context = binding.root.context
            val colors = paletteColors
            val tileRadiusPx = context.resources.getDimension(R.dimen.shortcut_tile_radius)
            val density = context.resources.displayMetrics.density
            val strokePx = density.roundToInt().coerceAtLeast(1)

            when (item) {
                is ShortcutRowItem.PinnedApp -> {
                    if (colors != null) {
                        binding.shortcutTile.background = PaletteThemeManager.roundedDrawable(
                            fillColor = colors.elevated,
                            cornerRadiusPx = tileRadiusPx,
                            strokeColor = colors.outlineVariant,
                            strokeWidthPx = strokePx
                        )
                        binding.tvShortcutLabel.setTextColor(colors.onSurfaceVariant)
                    } else {
                        binding.shortcutTile.setBackgroundResource(R.drawable.bg_shortcut_tile)
                        binding.tvShortcutLabel.setTextColor(
                            ContextCompat.getColor(context, R.color.md_on_surface_variant)
                        )
                    }
                    val iconDrawable = iconProvider(item.app.packageName)
                    if (iconDrawable != null) {
                        binding.ivShortcutIcon.load(iconDrawable) {
                            crossfade(false)
                        }
                    } else {
                        binding.ivShortcutIcon.setImageResource(R.drawable.ic_app_launcher)
                    }
                    binding.ivShortcutIcon.imageTintList = null
                    binding.tvShortcutLabel.text = item.app.label
                    binding.root.contentDescription = item.app.label
                    binding.root.setOnClickListener { onAppClick(item.app) }
                }

                ShortcutRowItem.ManageButton -> {
                    if (colors != null) {
                        val dashedBg = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = tileRadiusPx
                            setColor(colors.containerHigh)
                            setStroke(
                                (1.5f * density).roundToInt().coerceAtLeast(1),
                                colors.outlineVariant,
                                5f * density,
                                4f * density
                            )
                        }
                        binding.shortcutTile.background = dashedBg
                        binding.ivShortcutIcon.imageTintList = ColorStateList.valueOf(colors.onSurfaceDim)
                        binding.tvShortcutLabel.setTextColor(colors.onSurfaceVariant)
                    } else {
                        binding.shortcutTile.setBackgroundResource(R.drawable.bg_shortcut_add)
                        binding.ivShortcutIcon.imageTintList = ContextCompat.getColorStateList(
                            context,
                            R.color.md_on_surface_variant
                        )
                        binding.tvShortcutLabel.setTextColor(
                            ContextCompat.getColor(context, R.color.md_on_surface_variant)
                        )
                    }
                    binding.ivShortcutIcon.setImageResource(R.drawable.ic_plus)
                    binding.tvShortcutLabel.setText(R.string.shortcut_add_label)
                    binding.root.contentDescription = context.getString(R.string.shortcut_manage)
                    binding.root.setOnClickListener { onManageClick() }
                }
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ShortcutRowItem>() {
        override fun areItemsTheSame(oldItem: ShortcutRowItem, newItem: ShortcutRowItem): Boolean {
            return when {
                oldItem is ShortcutRowItem.PinnedApp && newItem is ShortcutRowItem.PinnedApp ->
                    oldItem.app.packageName == newItem.app.packageName
                oldItem is ShortcutRowItem.ManageButton && newItem is ShortcutRowItem.ManageButton -> true
                else -> false
            }
        }

        override fun areContentsTheSame(oldItem: ShortcutRowItem, newItem: ShortcutRowItem): Boolean {
            return oldItem == newItem
        }
    }
}
