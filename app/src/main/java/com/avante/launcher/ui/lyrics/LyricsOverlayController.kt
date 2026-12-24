package com.avante.launcher.ui.lyrics

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.avante.launcher.R
import com.avante.launcher.data.model.LyricLine
import com.avante.launcher.data.model.LyricSize
import com.avante.launcher.data.model.LyricSourceMode
import com.avante.launcher.data.model.LyricsSource
import com.avante.launcher.data.model.LyricsState
import com.avante.launcher.data.model.MediaState
import com.avante.launcher.data.model.SystemStatus
import com.avante.launcher.databinding.OverlayFullscreenLyricsBinding
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager

/**
 * Controls [R.layout.overlay_fullscreen_lyrics] with 12-col split layout,
 * radial pastel Palette ambient wash (pure GradientDrawable), SeekBar scrubber, and synced lyrics list.
 */
class LyricsOverlayController(
    private val rootView: View,
    private val onPlayPause: () -> Unit,
    private val onPrevious: () -> Unit,
    private val onNext: () -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onLineClick: (LyricLine) -> Unit,
    private val onRefreshLyrics: () -> Unit = {},
    private val onOpenNotificationListenerSettings: () -> Unit = {},
    private val onClose: () -> Unit,
    private val onSelectLyricSource: (LyricSourceMode) -> Unit = {}
) {

    private val binding = OverlayFullscreenLyricsBinding.bind(rootView)
    private val context = rootView.context

    private val lyricsAdapter = LyricsAdapter(
        mode = LyricsAdapter.Mode.FULLSCREEN,
        onLineClick = onLineClick
    )

    private var isUserSeeking = false
    private var lastTrackKey: String = ""
    private var lastActiveLineIndex: Int = -1
    private var lastAmbientColor: Int? = null
    private var lastAmbientWasDark: Boolean? = null
    private var lastAmbientSurfaceColor: Int? = null
    private var hasNotifPermission: Boolean = true
    private var selectedSourceMode: LyricSourceMode? = null
    private var currentSource: LyricsSource = LyricsSource.NONE
    private var paletteColors: PaletteColors? = null

    val isVisible: Boolean
        get() = binding.overlayFullscreenLyrics.visibility == View.VISIBLE

    init {
        setupAlbumArtOutline()
        setupLyricsRecycler()
        setupControls()
    }

    fun show() {
        val view = binding.overlayFullscreenLyrics
        if (view.visibility == View.VISIBLE && view.alpha == 1f) return

        view.animate().cancel()
        view.alpha = 0f
        view.translationY = 20f
        view.visibility = View.VISIBLE
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(OVERLAY_ANIM_MS)
            .start()

        if (lastActiveLineIndex >= 0) {
            binding.rvFsLyrics.post {
                CenterSmoothScroller.scrollToCenter(
                    binding.rvFsLyrics,
                    lastActiveLineIndex,
                    animate = false
                )
            }
        }
    }

    fun hide() {
        val view = binding.overlayFullscreenLyrics
        if (view.visibility != View.VISIBLE) return

        view.animate().cancel()
        view.animate()
            .alpha(0f)
            .translationY(16f)
            .setDuration(OVERLAY_ANIM_MS)
            .withEndAction {
                view.visibility = View.GONE
                view.translationY = 0f
            }
            .start()
    }

    fun render(mediaState: MediaState, lyricsState: LyricsState) {
        val nightFlag = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        render(mediaState, lyricsState, isDarkTheme = nightFlag == Configuration.UI_MODE_NIGHT_YES)
    }

    fun render(mediaState: MediaState, lyricsState: LyricsState, isDarkTheme: Boolean) {
        renderTrackMetadata(mediaState, lyricsState)
        renderSourcePills(lyricsState.source)
        renderAmbientWash(mediaState, isDarkTheme)
        renderProgress(mediaState, lyricsState)
        renderLyricsList(mediaState, lyricsState)
    }

    fun updateLyricSourceMode(mode: LyricSourceMode) {
        selectedSourceMode = mode
        renderSourcePills(currentSource)
    }

    fun setLyricSize(size: LyricSize) {
        lyricsAdapter.setLyricSize(size)
    }

    fun applyPalette(colors: PaletteColors) {
        paletteColors = colors
        binding.overlayFullscreenLyrics.setBackgroundColor(colors.surface)
        binding.tvLyricsHeader.setTextColor(colors.onSurfaceVariant)
        binding.pillSourceGroup.background = PaletteThemeManager.pillDrawable(colors.containerHigh)

        binding.btnCloseLyrics.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.ivCloseLyricsIcon.imageTintList = ColorStateList.valueOf(colors.onSurface)
        binding.tvCloseLyricsLabel.setTextColor(colors.onSurface)

        val artRadiusPx = context.resources.getDimension(R.dimen.album_art_radius)
        binding.layoutFsAlbumArt.background = PaletteThemeManager.roundedDrawable(
            fillColor = colors.secondaryContainer,
            cornerRadiusPx = artRadiusPx
        )
        binding.ivFsAlbumArtPlaceholder.imageTintList = ColorStateList.valueOf(colors.onSecondaryContainer)

        binding.tvFsTitle.setTextColor(colors.onSurface)
        binding.tvFsArtist.setTextColor(colors.onSurfaceVariant)
        binding.pillFsSourceBadge.background = PaletteThemeManager.pillDrawable(colors.secondaryContainer)
        binding.viewFsSourceDot.background = PaletteThemeManager.circleDrawable(colors.secondary)
        binding.tvFsSourceBadge.setTextColor(colors.onSecondaryContainer)

        binding.seekFsProgress.progressTintList = ColorStateList.valueOf(colors.secondary)
        binding.seekFsProgress.thumbTintList = ColorStateList.valueOf(colors.secondary)
        binding.seekFsProgress.progressBackgroundTintList = ColorStateList.valueOf(colors.outlineVariant)
        binding.tvFsElapsed.setTextColor(colors.onSurfaceVariant)
        binding.tvFsDuration.setTextColor(colors.onSurfaceVariant)

        binding.btnFsPrev.imageTintList = ColorStateList.valueOf(colors.onSurface)
        binding.btnFsNext.imageTintList = ColorStateList.valueOf(colors.onSurface)
        binding.btnFsPlayPause.background = PaletteThemeManager.pillDrawable(colors.secondaryContainer)
        binding.btnFsPlayPause.imageTintList = ColorStateList.valueOf(colors.onSecondaryContainer)

        binding.tvFsLyricsEmpty.setTextColor(colors.onSurfaceVariant)
        binding.btnFsEnableNotif.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
        binding.btnFsEnableNotif.setTextColor(colors.onPrimaryContainer)

        renderSourcePills(currentSource)
        lyricsAdapter.applyPalette(colors)
        // Force ambient wash transparent edge to match new surface
        lastAmbientSurfaceColor = null
    }

    fun updateSystemStatus(status: SystemStatus) {
        hasNotifPermission = status.hasNotificationListenerPermission
        binding.btnFsEnableNotif.visibility = if (!hasNotifPermission && lyricsAdapter.itemCount == 0) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun setupAlbumArtOutline() {
        val radiusPx = context.resources.getDimension(R.dimen.album_art_fs_radius)
        binding.ivFsAlbumArt.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
            }
        }
        binding.ivFsAlbumArt.clipToOutline = true
    }

    private fun setupLyricsRecycler() {
        binding.rvFsLyrics.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = lyricsAdapter
            itemAnimator = null
            setHasFixedSize(false)
        }
    }

    private fun setupControls() {
        binding.btnCloseLyrics.setOnClickListener { onClose() }
        binding.btnFsPlayPause.setOnClickListener { onPlayPause() }
        binding.btnFsPrev.setOnClickListener { onPrevious() }
        binding.btnFsNext.setOnClickListener { onNext() }
        binding.btnSourceMediaSession.setOnClickListener {
            updateLyricSourceMode(LyricSourceMode.MEDIASESSION)
            onSelectLyricSource(LyricSourceMode.MEDIASESSION)
            onRefreshLyrics()
        }
        binding.btnSourceFallbackLrc.setOnClickListener {
            updateLyricSourceMode(LyricSourceMode.LRCLIB)
            onSelectLyricSource(LyricSourceMode.LRCLIB)
            onRefreshLyrics()
        }
        binding.btnFsEnableNotif.setOnClickListener { onOpenNotificationListenerSettings() }

        binding.seekFsProgress.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    binding.tvFsElapsed.text = formatDuration(progress.toLong())
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = false
                seekBar?.let { onSeekTo(it.progress.toLong()) }
            }
        })
    }

    private fun renderTrackMetadata(mediaState: MediaState, lyricsState: LyricsState) {
        if (mediaState.hasActiveSession && mediaState.title.isNotBlank()) {
            binding.tvFsTitle.text = mediaState.title
            binding.tvFsArtist.text = listOf(mediaState.artist, mediaState.album)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { context.getString(R.string.bitchord_idle_artist) }
        } else {
            binding.tvFsTitle.text = context.getString(R.string.bitchord_idle_title)
            binding.tvFsArtist.text = context.getString(R.string.bitchord_idle_artist)
        }

        val art = mediaState.albumArt
        if (art != null && !art.isRecycled) {
            binding.ivFsAlbumArt.setImageBitmap(art)
            binding.ivFsAlbumArt.visibility = View.VISIBLE
            binding.ivFsAlbumArtPlaceholder.visibility = View.GONE
        } else {
            binding.ivFsAlbumArt.setImageDrawable(null)
            binding.ivFsAlbumArt.visibility = View.INVISIBLE
            binding.ivFsAlbumArtPlaceholder.visibility = View.VISIBLE
        }

        binding.btnFsPlayPause.setImageResource(
            if (mediaState.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
        )

        binding.tvFsSourceBadge.text = when (lyricsState.source) {
            LyricsSource.MEDIA_SESSION -> context.getString(R.string.bitchord_badge_mediasession)
            LyricsSource.LOCAL_CACHE,
            LyricsSource.LRCLIB_API,
            LyricsSource.DEMO,
            LyricsSource.NONE -> context.getString(R.string.bitchord_badge_lrc_auto)
        }
    }

    private fun renderSourcePills(source: LyricsSource) {
        currentSource = source
        val isMediaSessionSelected = when (selectedSourceMode) {
            LyricSourceMode.MEDIASESSION -> true
            LyricSourceMode.LRCLIB -> false
            null -> source == LyricsSource.MEDIA_SESSION || source == LyricsSource.NONE
        }
        styleSourcePill(binding.tvSourceMediaSession, isSelected = isMediaSessionSelected)
        styleSourcePill(binding.tvSourceFallbackLrc, isSelected = !isMediaSessionSelected)
    }

    private fun styleSourcePill(label: TextView, isSelected: Boolean) {
        val colors = paletteColors
        if (colors != null) {
            if (isSelected) {
                label.background = PaletteThemeManager.pillDrawable(colors.secondaryContainer)
                label.setTextColor(colors.onSecondaryContainer)
            } else {
                label.background = null
                label.setTextColor(colors.onSurfaceVariant)
            }
            return
        }
        if (isSelected) {
            label.setBackgroundResource(R.drawable.bg_pill_secondary_container)
            label.setTextColor(ContextCompat.getColor(context, R.color.md_on_secondary_container))
        } else {
            label.background = null
            label.setTextColor(ContextCompat.getColor(context, R.color.md_on_surface_variant))
        }
    }

    private fun renderAmbientWash(mediaState: MediaState, isDarkTheme: Boolean) {
        val palette = paletteColors
        val paletteColor = if (isDarkTheme) {
            mediaState.accentColorDark
        } else {
            mediaState.accentColorLight
        } ?: palette?.primaryContainer ?: ContextCompat.getColor(context, R.color.amb_music_default)

        val transparentSurface = if (palette != null) {
            palette.surface and 0x00FFFFFF
        } else {
            ContextCompat.getColor(context, R.color.surface_transparent)
        }

        if (paletteColor == lastAmbientColor &&
            isDarkTheme == lastAmbientWasDark &&
            transparentSurface == lastAmbientSurfaceColor
        ) {
            return
        }
        lastAmbientColor = paletteColor
        lastAmbientWasDark = isDarkTheme
        lastAmbientSurfaceColor = transparentSurface

        val radiusPx = 420f * context.resources.displayMetrics.density
        val gradient = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            gradientType = GradientDrawable.RADIAL_GRADIENT
            setGradientCenter(0.68f, 0.36f)
            gradientRadius = radiusPx
            colors = intArrayOf(paletteColor, transparentSurface)
        }
        binding.viewLyricsAmbientWash.background = gradient
    }

    private fun renderProgress(mediaState: MediaState, lyricsState: LyricsState) {
        val durationMs = mediaState.durationMs.coerceAtLeast(0L)
        val positionMs = if (lyricsState.positionMs > 0L) {
            lyricsState.positionMs
        } else {
            mediaState.positionMs
        }.let { pos ->
            if (durationMs > 0L) pos.coerceIn(0L, durationMs) else pos.coerceAtLeast(0L)
        }

        val maxProgress = durationMs.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        if (binding.seekFsProgress.max != maxProgress) {
            binding.seekFsProgress.max = maxProgress
        }
        binding.seekFsProgress.isEnabled = durationMs > 0L

        if (!isUserSeeking) {
            binding.seekFsProgress.progress = positionMs.coerceIn(0L, maxProgress.toLong()).toInt()
            binding.tvFsElapsed.text = formatDuration(positionMs)
        }
        binding.tvFsDuration.text = formatDuration(durationMs)
    }

    private fun renderLyricsList(mediaState: MediaState, lyricsState: LyricsState) {
        val trackChanged = lyricsState.trackKey != lastTrackKey
        lastTrackKey = lyricsState.trackKey

        val lines = lyricsState.lines
        val activeIndex = lyricsState.activeLineIndex
        lyricsAdapter.submitLyrics(lines, activeIndex)

        if (lines.isEmpty()) {
            binding.rvFsLyrics.visibility = View.INVISIBLE
            binding.layoutFsLyricsEmpty.visibility = View.VISIBLE
            binding.tvFsLyricsEmpty.text = when {
                lyricsState.isLoading -> context.getString(R.string.lyrics_loading)
                !mediaState.hasActiveSession -> context.getString(R.string.lyrics_empty_hint)
                !lyricsState.errorMessage.isNullOrBlank() -> lyricsState.errorMessage
                else -> context.getString(R.string.lyrics_not_found)
            }
            binding.btnFsEnableNotif.visibility = if (!hasNotifPermission) View.VISIBLE else View.GONE
            lastActiveLineIndex = -1
            return
        }

        binding.rvFsLyrics.visibility = View.VISIBLE
        binding.layoutFsLyricsEmpty.visibility = View.GONE

        if (activeIndex != lastActiveLineIndex || trackChanged) {
            val shouldAnimate = !trackChanged && isVisible
            lastActiveLineIndex = activeIndex
            if (activeIndex in lines.indices && isVisible) {
                binding.rvFsLyrics.post {
                    CenterSmoothScroller.scrollToCenter(
                        binding.rvFsLyrics,
                        activeIndex,
                        animate = shouldAnimate
                    )
                }
            }
        }
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "$minutes:${seconds.toString().padStart(2, '0')}"
    }

    companion object {
        private const val OVERLAY_ANIM_MS = 220L
    }
}
