package com.avante.launcher.ui.apps

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.avante.launcher.data.model.AppInfo
import com.avante.launcher.data.model.SystemStatus
import com.avante.launcher.databinding.OverlayAllAppsBinding
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import kotlin.math.roundToInt

/**
 * Controls [R.layout.overlay_all_apps]: real-time search pill filtering,
 * missing permission helper pills, and 4-column landscape app drawer grid.
 */
class AllAppsOverlayController(
    private val rootView: View,
    iconProvider: (String) -> Drawable?,
    private val onAppClick: (AppInfo) -> Unit,
    private val onTogglePin: (AppInfo) -> Unit,
    private val onOpenNotificationListenerSettings: () -> Unit = {},
    private val onOpenWriteSettings: () -> Unit = {},
    private val onRequestGpsPermission: () -> Unit = {},
    private val onClose: () -> Unit
) {

    private val binding = OverlayAllAppsBinding.bind(rootView)
    private val context = rootView.context

    private val appsAdapter = AllAppsAdapter(
        iconProvider = iconProvider,
        onAppClick = { app ->
            hideKeyboard()
            onAppClick(app)
        },
        onTogglePinClick = onTogglePin
    )

    private var allApps: List<AppInfo> = emptyList()
    private var currentQuery: String = ""

    val isVisible: Boolean
        get() = binding.overlayAllApps.visibility == View.VISIBLE

    init {
        setupRecycler()
        setupSearch()
        setupButtons()
    }

    fun show() {
        val view = binding.overlayAllApps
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
    }

    fun hide() {
        hideKeyboard()
        val view = binding.overlayAllApps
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

    fun submitApps(apps: List<AppInfo>) {
        allApps = apps
        applyFilter()
    }

    fun applyPalette(colors: PaletteColors) {
        binding.overlayAllApps.setBackgroundColor(colors.surface)
        binding.tvAppsTitle.setTextColor(colors.onSurface)
        binding.tvAppsSubtitle.setTextColor(colors.onSurfaceVariant)
        binding.tvAppsEmpty.setTextColor(colors.onSurfaceVariant)

        binding.searchPillContainer.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.ivAppSearchIcon.imageTintList = ColorStateList.valueOf(colors.onSurfaceVariant)
        binding.btnClearSearch.imageTintList = ColorStateList.valueOf(colors.onSurfaceVariant)
        binding.etAppSearch.setTextColor(colors.onSurface)
        binding.etAppSearch.setHintTextColor(colors.onSurfaceVariant)

        binding.btnCloseApps.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.ivCloseAppsIcon.imageTintList = ColorStateList.valueOf(colors.onSurface)
        binding.tvCloseAppsLabel.setTextColor(colors.onSurface)

        binding.tvPermNotifListener.background = PaletteThemeManager.pillDrawable(colors.errorContainer)
        binding.tvPermNotifListener.setTextColor(colors.onErrorContainer)
        binding.tvPermWriteSettings.background = PaletteThemeManager.pillDrawable(colors.secondaryContainer)
        binding.tvPermWriteSettings.setTextColor(colors.onSecondaryContainer)
        binding.tvPermGps.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
        binding.tvPermGps.setTextColor(colors.onPrimaryContainer)

        appsAdapter.applyPalette(colors)
    }

    fun updatePermissions(status: SystemStatus) {
        val missingNotif = !status.hasNotificationListenerPermission
        val missingWrite = !status.hasWriteSettingsPermission
        val missingGps = !status.hasGpsPermission

        binding.btnPermNotifListener.visibility = if (missingNotif) View.VISIBLE else View.GONE
        binding.btnPermWriteSettings.visibility = if (missingWrite) View.VISIBLE else View.GONE
        binding.btnPermGps.visibility = if (missingGps) View.VISIBLE else View.GONE

        binding.layoutPermissionPills.visibility =
            if (missingNotif || missingWrite || missingGps) View.VISIBLE else View.GONE
    }

    private fun setupRecycler() {
        val gapPx = (GRID_GAP_DP * context.resources.displayMetrics.density).roundToInt()
        binding.rvAllApps.apply {
            layoutManager = GridLayoutManager(context, GRID_SPAN_COUNT)
            adapter = appsAdapter
            itemAnimator = null
            if (itemDecorationCount == 0) {
                addItemDecoration(GridSpacingItemDecoration(GRID_SPAN_COUNT, gapPx))
            }
        }
    }

    private fun setupSearch() {
        binding.searchPillTouchWrapper.setOnClickListener {
            binding.etAppSearch.requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(binding.etAppSearch, InputMethodManager.SHOW_IMPLICIT)
        }

        binding.etAppSearch.doAfterTextChanged { editable ->
            currentQuery = editable?.toString().orEmpty()
            binding.btnClearSearch.visibility =
                if (currentQuery.isNotEmpty()) View.VISIBLE else View.GONE
            applyFilter()
        }

        binding.etAppSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard()
                true
            } else {
                false
            }
        }

        binding.btnClearSearch.setOnClickListener {
            binding.etAppSearch.text?.clear()
            hideKeyboard()
        }
    }

    private fun setupButtons() {
        binding.btnCloseApps.setOnClickListener { onClose() }
        binding.btnPermNotifListener.setOnClickListener { onOpenNotificationListenerSettings() }
        binding.btnPermWriteSettings.setOnClickListener { onOpenWriteSettings() }
        binding.btnPermGps.setOnClickListener { onRequestGpsPermission() }
    }

    private fun applyFilter() {
        val query = currentQuery.trim().lowercase()
        val filtered = if (query.isEmpty()) {
            allApps
        } else {
            allApps.filter { app ->
                app.label.lowercase().contains(query) ||
                    app.packageName.lowercase().contains(query)
            }
        }
        appsAdapter.submitList(filtered)
        binding.tvAppsEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun hideKeyboard() {
        binding.etAppSearch.clearFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.etAppSearch.windowToken, 0)
    }

    private class GridSpacingItemDecoration(
        private val spanCount: Int,
        private val spacingPx: Int
    ) : RecyclerView.ItemDecoration() {

        override fun getItemOffsets(
            outRect: Rect,
            view: View,
            parent: RecyclerView,
            state: RecyclerView.State
        ) {
            val position = parent.getChildAdapterPosition(view)
            if (position == RecyclerView.NO_POSITION) return
            val column = position % spanCount
            outRect.left = column * spacingPx / spanCount
            outRect.right = spacingPx - (column + 1) * spacingPx / spanCount
            if (position >= spanCount) {
                outRect.top = spacingPx
            }
        }
    }

    companion object {
        private const val GRID_SPAN_COUNT = 4
        private const val GRID_GAP_DP = 14f
        private const val OVERLAY_ANIM_MS = 220L
    }
}
