package com.avante.launcher.ui.lyrics

import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.RecyclerView
import com.avante.launcher.R
import com.avante.launcher.data.model.LyricLine
import com.avante.launcher.data.model.LyricSize
import com.avante.launcher.databinding.ItemLyricLineBinding
import com.avante.launcher.databinding.ItemLyricLineFullscreenBinding
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Synced lyrics adapter supporting both [Mode.INLINE] (Home 176dp viewport) and
 * [Mode.FULLSCREEN] (438dp overlay viewport) with stepped pastel opacity/scale and tap-to-seek.
 */
class LyricsAdapter(
    private val mode: Mode = Mode.INLINE,
    private val onLineClick: (LyricLine) -> Unit
) : RecyclerView.Adapter<LyricsAdapter.LyricViewHolder>() {

    enum class Mode {
        INLINE,
        FULLSCREEN
    }

    private var lines: List<LyricLine> = emptyList()
    private var activeLineIndex: Int = -1
    private var lyricSize: LyricSize = LyricSize.NORMAL
    private var paletteColors: PaletteColors? = null

    private var semiboldTypeface: Typeface? = null
    private var boldTypeface: Typeface? = null

    fun setLyricSize(size: LyricSize) {
        if (lyricSize == size) return
        lyricSize = size
        if (lines.isNotEmpty()) {
            notifyItemRangeChanged(0, lines.size, PAYLOAD_APPEARANCE)
        }
    }

    fun applyPalette(colors: PaletteColors) {
        paletteColors = colors
        if (lines.isNotEmpty()) {
            notifyItemRangeChanged(0, lines.size, PAYLOAD_APPEARANCE)
        }
    }

    fun submitLyrics(newLines: List<LyricLine>, activeIndex: Int = -1) {
        if (newLines == lines) {
            setActiveLine(activeIndex)
            return
        }
        lines = newLines
        activeLineIndex = activeIndex
        notifyDataSetChanged()
    }

    fun setActiveLine(newActiveIndex: Int) {
        val oldIndex = activeLineIndex
        if (oldIndex == newActiveIndex) return
        activeLineIndex = newActiveIndex

        if (lines.isEmpty()) return

        if (oldIndex < 0 || newActiveIndex < 0 || abs(newActiveIndex - oldIndex) > 10) {
            notifyItemRangeChanged(0, lines.size, PAYLOAD_STYLE)
            return
        }

        val start = max(0, min(oldIndex, newActiveIndex) - 1)
        val end = min(lines.lastIndex, max(oldIndex, newActiveIndex) + 2)
        if (end >= start) {
            notifyItemRangeChanged(start, end - start + 1, PAYLOAD_STYLE)
        }
    }

    override fun getItemCount(): Int = lines.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LyricViewHolder {
        ensureTypefaces(parent)
        val inflater = LayoutInflater.from(parent.context)
        return when (mode) {
            Mode.INLINE -> {
                val binding = ItemLyricLineBinding.inflate(inflater, parent, false)
                LyricViewHolder(
                    itemView = binding.root,
                    dotView = binding.viewLyricDot,
                    textView = binding.tvLyricText
                )
            }
            Mode.FULLSCREEN -> {
                val binding = ItemLyricLineFullscreenBinding.inflate(inflater, parent, false)
                LyricViewHolder(
                    itemView = binding.root,
                    dotView = binding.viewLyricDot,
                    textView = binding.tvLyricText
                )
            }
        }
    }

    override fun onBindViewHolder(holder: LyricViewHolder, position: Int) {
        val line = lines[position]
        holder.bindLine(line, onLineClick)
        holder.applyVisualState(
            delta = position - activeLineIndex,
            hasActive = activeLineIndex in lines.indices,
            animate = false
        )
    }

    override fun onBindViewHolder(
        holder: LyricViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.contains(PAYLOAD_STYLE)) {
            holder.applyVisualState(
                delta = position - activeLineIndex,
                hasActive = activeLineIndex in lines.indices,
                animate = true
            )
        } else if (payloads.contains(PAYLOAD_APPEARANCE)) {
            holder.applyVisualState(
                delta = position - activeLineIndex,
                hasActive = activeLineIndex in lines.indices,
                animate = false
            )
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    override fun onViewRecycled(holder: LyricViewHolder) {
        holder.cancelAnimations()
        super.onViewRecycled(holder)
    }

    private fun ensureTypefaces(parent: ViewGroup) {
        if (semiboldTypeface != null && boldTypeface != null) return
        val base = runCatching {
            ResourcesCompat.getFont(parent.context, R.font.plus_jakarta_sans)
        }.getOrNull() ?: Typeface.SANS_SERIF

        semiboldTypeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(base, 600, false)
        } else {
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        boldTypeface = Typeface.create(base, Typeface.BOLD)
    }

    inner class LyricViewHolder(
        itemView: View,
        private val dotView: View,
        private val textView: TextView
    ) : RecyclerView.ViewHolder(itemView) {

        init {
            textView.pivotX = 0f
            textView.addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
                v.pivotY = (bottom - top) * 0.5f
            }
        }

        private fun activeTextSizeSp(): Float = when (mode) {
            Mode.INLINE -> when (lyricSize) {
                LyricSize.COMPACT -> 19f
                LyricSize.NORMAL -> 22f
                LyricSize.LARGE -> 26f
            }
            Mode.FULLSCREEN -> when (lyricSize) {
                LyricSize.COMPACT -> 29f
                LyricSize.NORMAL -> 33f
                LyricSize.LARGE -> 37f
            }
        }

        private fun inactiveTextSizeSp(): Float = when (mode) {
            Mode.INLINE -> when (lyricSize) {
                LyricSize.COMPACT -> 15f
                LyricSize.NORMAL -> 17f
                LyricSize.LARGE -> 20f
            }
            Mode.FULLSCREEN -> when (lyricSize) {
                LyricSize.COMPACT -> 22f
                LyricSize.NORMAL -> 25f
                LyricSize.LARGE -> 28f
            }
        }

        fun bindLine(line: LyricLine, onClick: (LyricLine) -> Unit) {
            textView.text = line.text
            itemView.setOnClickListener { onClick(line) }
        }

        fun applyVisualState(delta: Int, hasActive: Boolean, animate: Boolean) {
            val isActive = hasActive && delta == 0

            val targetAlpha: Float
            val targetScale: Float
            if (!hasActive) {
                targetAlpha = ALPHA_REST
                targetScale = SCALE_REST
            } else {
                when {
                    delta == 0 -> {
                        targetAlpha = 1.0f
                        targetScale = 1.0f
                    }
                    delta == 1 -> {
                        targetAlpha = ALPHA_NEXT_1
                        targetScale = SCALE_NEXT_1
                    }
                    delta == 2 -> {
                        targetAlpha = ALPHA_NEXT_2
                        targetScale = SCALE_NEXT_2
                    }
                    delta < 0 -> {
                        targetAlpha = ALPHA_PAST
                        targetScale = SCALE_PAST
                    }
                    else -> {
                        targetAlpha = ALPHA_REST
                        targetScale = SCALE_REST
                    }
                }
            }

            textView.setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                if (isActive) activeTextSizeSp() else inactiveTextSizeSp()
            )
            textView.typeface = if (isActive) boldTypeface else semiboldTypeface
            val colors = paletteColors
            if (colors != null) {
                textView.setTextColor(colors.onSurface)
                dotView.background = PaletteThemeManager.circleDrawable(colors.secondary)
            } else {
                textView.setTextColor(ContextCompat.getColor(itemView.context, R.color.md_on_surface))
                dotView.setBackgroundResource(R.drawable.bg_lyric_dot)
            }

            textView.animate().cancel()
            dotView.animate().cancel()

            if (animate) {
                textView.animate()
                    .alpha(targetAlpha)
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .setDuration(TRANSITION_DURATION_MS)
                    .start()

                if (isActive) {
                    if (dotView.visibility != View.VISIBLE) {
                        dotView.alpha = 0f
                        dotView.scaleX = 0f
                        dotView.scaleY = 0f
                        dotView.visibility = View.VISIBLE
                    }
                    dotView.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(DOT_DURATION_MS)
                        .start()
                } else if (dotView.visibility == View.VISIBLE) {
                    dotView.animate()
                        .alpha(0f)
                        .scaleX(0f)
                        .scaleY(0f)
                        .setDuration(DOT_DURATION_MS)
                        .withEndAction { dotView.visibility = View.INVISIBLE }
                        .start()
                }
            } else {
                textView.alpha = targetAlpha
                textView.scaleX = targetScale
                textView.scaleY = targetScale
                if (isActive) {
                    dotView.visibility = View.VISIBLE
                    dotView.alpha = 1f
                    dotView.scaleX = 1f
                    dotView.scaleY = 1f
                } else {
                    dotView.visibility = View.INVISIBLE
                    dotView.alpha = 0f
                    dotView.scaleX = 0f
                    dotView.scaleY = 0f
                }
            }
        }

        fun cancelAnimations() {
            textView.animate().cancel()
            dotView.animate().cancel()
        }
    }

    companion object {
        private const val PAYLOAD_STYLE = "style"
        private const val PAYLOAD_APPEARANCE = "appearance"
        private const val TRANSITION_DURATION_MS = 320L
        private const val DOT_DURATION_MS = 260L

        private const val ALPHA_NEXT_1 = 0.56f
        private const val ALPHA_NEXT_2 = 0.34f
        private const val ALPHA_PAST = 0.22f
        private const val ALPHA_REST = 0.24f

        private const val SCALE_NEXT_1 = 0.98f
        private const val SCALE_NEXT_2 = 0.96f
        private const val SCALE_PAST = 0.94f
        private const val SCALE_REST = 0.96f
    }
}
