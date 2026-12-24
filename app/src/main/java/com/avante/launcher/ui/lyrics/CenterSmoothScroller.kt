package com.avante.launcher.ui.lyrics

import android.content.Context
import android.util.DisplayMetrics
import android.view.View
import android.view.animation.PathInterpolator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Smoothly scrolls a lyric item to the vertical center of its [RecyclerView] viewport
 * using an ease-out curve tuned for 60 FPS on the AC8257 head unit.
 */
class CenterSmoothScroller(context: Context) : LinearSmoothScroller(context) {

    private val lyricInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    override fun calculateDtToFit(
        viewStart: Int,
        viewEnd: Int,
        boxStart: Int,
        boxEnd: Int,
        snapPreference: Int
    ): Int {
        return (boxStart + (boxEnd - boxStart) / 2) - (viewStart + (viewEnd - viewStart) / 2)
    }

    override fun calculateSpeedPerPixel(displayMetrics: DisplayMetrics): Float {
        return MILLISECONDS_PER_INCH / displayMetrics.densityDpi
    }

    override fun calculateTimeForScrolling(dx: Int): Int {
        return super.calculateTimeForScrolling(dx).coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
    }

    override fun onTargetFound(targetView: View, state: RecyclerView.State, action: Action) {
        val dx = calculateDxToMakeVisible(targetView, horizontalSnapPreference)
        val dy = calculateDyToMakeVisible(targetView, verticalSnapPreference)
        val distance = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toInt()
        val time = calculateTimeForDeceleration(distance).coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        if (time > 0) {
            action.update(-dx, -dy, time, lyricInterpolator)
        }
    }

    companion object {
        private const val MILLISECONDS_PER_INCH = 110f
        private const val MIN_DURATION_MS = 220
        private const val MAX_DURATION_MS = 420
        private const val MAX_SMOOTH_SCROLL_ITEMS = 10

        /**
         * Centers [position] inside [recyclerView]. Uses instant offset jump when seeking far
         * across a track to avoid multi-page scroll jank, and [CenterSmoothScroller] otherwise.
         */
        fun scrollToCenter(
            recyclerView: RecyclerView,
            position: Int,
            animate: Boolean = true
        ) {
            val adapter = recyclerView.adapter ?: return
            if (position !in 0 until adapter.itemCount) return
            val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return

            val firstVisible = lm.findFirstVisibleItemPosition()
            val lastVisible = lm.findLastVisibleItemPosition()
            val currentCenter = if (firstVisible != RecyclerView.NO_POSITION &&
                lastVisible != RecyclerView.NO_POSITION
            ) {
                (firstVisible + lastVisible) / 2
            } else {
                position
            }

            if (!animate || abs(position - currentCenter) > MAX_SMOOTH_SCROLL_ITEMS || recyclerView.height == 0) {
                val centerView = lm.findViewByPosition(currentCenter)
                val estimatedItemHeight = centerView?.height?.takeIf { it > 0 }
                    ?: (42f * recyclerView.resources.displayMetrics.density).roundToInt()
                val contentHeight = (recyclerView.height - recyclerView.paddingTop - recyclerView.paddingBottom)
                    .coerceAtLeast(0)
                val offsetFromPaddingTop = ((contentHeight - estimatedItemHeight) / 2).coerceAtLeast(0)
                lm.scrollToPositionWithOffset(position, offsetFromPaddingTop)
                return
            }

            val scroller = CenterSmoothScroller(recyclerView.context).apply {
                targetPosition = position
            }
            lm.startSmoothScroll(scroller)
        }
    }
}
