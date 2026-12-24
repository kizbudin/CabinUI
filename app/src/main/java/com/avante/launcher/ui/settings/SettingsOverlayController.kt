package com.avante.launcher.ui.settings

import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.avante.launcher.R
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.CaliperColor
import com.avante.launcher.data.model.GreetStyle
import com.avante.launcher.data.model.HandMode
import com.avante.launcher.data.model.LightsMode
import com.avante.launcher.data.model.LyricSize
import com.avante.launcher.data.model.LyricSourceMode
import com.avante.launcher.data.model.PastelPalette
import com.avante.launcher.data.model.SystemStatus
import com.avante.launcher.data.model.ThemeMode
import com.avante.launcher.data.model.WheelStyle
import com.avante.launcher.databinding.OverlaySettingsBinding
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import kotlin.math.roundToInt

/**
 * Snapshot of all persisted user preferences rendered by [SettingsOverlayController].
 */
data class SettingsState(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val palette: PastelPalette = PastelPalette.SAGE_MINT,
    val nickname: String = LauncherPrefs.DEFAULT_NICKNAME,
    val greetStyle: GreetStyle = GreetStyle.WARM,
    val plate: String = LauncherPrefs.DEFAULT_PLATE,
    val hidePlate: Boolean = false,
    val wheelStyle: WheelStyle = WheelStyle.TE37,
    val caliperColor: CaliperColor = CaliperColor.RED,
    val lightsMode: LightsMode = LightsMode.AUTO,
    val handMode: HandMode = HandMode.RHD,
    val lyricSize: LyricSize = LyricSize.NORMAL,
    val appLanguage: AppLanguage = AppLanguage.INDONESIAN,
    val lyricSourceMode: LyricSourceMode = LyricSourceMode.MEDIASESSION,
    val weatherAnimEnabled: Boolean = true
)

/**
 * Action callbacks emitted by [SettingsOverlayController].
 */
data class SettingsCallbacks(
    val onSelectThemeMode: (ThemeMode) -> Unit = {},
    val onSelectPalette: (PastelPalette) -> Unit = {},
    val onApplyNickname: (String) -> Unit = {},
    val onSelectGreetStyle: (GreetStyle) -> Unit = {},
    val onApplyPlate: (String) -> Unit = {},
    val onToggleHidePlate: (Boolean) -> Unit = {},
    val onSelectWheelStyle: (WheelStyle) -> Unit = {},
    val onSelectCaliperColor: (CaliperColor) -> Unit = {},
    val onSelectLightsMode: (LightsMode) -> Unit = {},
    val onSelectHandMode: (HandMode) -> Unit = {},
    val onSelectLyricSize: (LyricSize) -> Unit = {},
    val onSelectAppLanguage: (AppLanguage) -> Unit = {},
    val onSelectLyricSourceMode: (LyricSourceMode) -> Unit = {},
    val onToggleWeatherAnim: (Boolean) -> Unit = {},
    val onOpenNotificationListenerSettings: () -> Unit = {},
    val onOpenWriteSettings: () -> Unit = {},
    val onRequestGpsPermission: () -> Unit = {},
    val onResetDefaults: () -> Unit = {},
    val onClose: () -> Unit = {}
)

/**
 * Controls [R.layout.overlay_settings] (strictly bounded inside Row 2 `668dp` container):
 * 5-tab M3 pastel open-canvas settings for Theme/Palette, Greeting, Vehicle/Plate,
 * Ergonomics/Lyrics, and AC8257 System controls.
 */
class SettingsOverlayController(
    rootView: View,
    private val callbacks: SettingsCallbacks
) {

    enum class Tab {
        THEME,
        GREET,
        CAR,
        LAYOUT,
        SYSTEM
    }

    private val binding = OverlaySettingsBinding.bind(rootView)
    private val context = rootView.context

    private var activeTab: Tab = Tab.THEME
    private var currentState: SettingsState = SettingsState()
    private var currentColors: PaletteColors? = null

    val isVisible: Boolean
        get() = binding.overlaySettings.visibility == View.VISIBLE

    init {
        setupTabs()
        setupStaticSwatches()
        setupControls()
        selectTab(Tab.THEME)
    }

    fun show() {
        val view = binding.overlaySettings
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

    fun showTab(tab: Tab) {
        selectTab(tab)
        show()
    }

    fun selectTab(tab: Tab) {
        activeTab = tab
        binding.paneTheme.visibility = if (tab == Tab.THEME) View.VISIBLE else View.GONE
        binding.paneGreet.visibility = if (tab == Tab.GREET) View.VISIBLE else View.GONE
        binding.paneCar.visibility = if (tab == Tab.CAR) View.VISIBLE else View.GONE
        binding.paneLayout.visibility = if (tab == Tab.LAYOUT) View.VISIBLE else View.GONE
        binding.paneSystem.visibility = if (tab == Tab.SYSTEM) View.VISIBLE else View.GONE
        binding.svSettingsPane.scrollTo(0, 0)
        renderTabStyles()
    }

    fun hide() {
        hideKeyboard()
        val view = binding.overlaySettings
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

    fun render(
        state: SettingsState,
        isWeatherAnimRunning: Boolean,
        systemStatus: SystemStatus,
        colors: PaletteColors
    ) {
        currentState = state
        currentColors = colors

        applySurfaceAndHeaders(colors)
        renderTabStyles()
        renderThemeAndPalette(state, colors)
        renderGreeting(state, colors)
        renderVehicle(state, colors)
        renderErgonomics(state, colors)
        renderSystem(state, isWeatherAnimRunning, systemStatus, colors)
    }

    private fun setupTabs() {
        binding.tabTheme.setOnClickListener { selectTab(Tab.THEME) }
        binding.tabGreet.setOnClickListener { selectTab(Tab.GREET) }
        binding.tabCar.setOnClickListener { selectTab(Tab.CAR) }
        binding.tabLayout.setOnClickListener { selectTab(Tab.LAYOUT) }
        binding.tabSystem.setOnClickListener { selectTab(Tab.SYSTEM) }
    }

    private fun setupStaticSwatches() {
        binding.swatchSage.background = PaletteThemeManager.circleDrawable(
            ContextCompat.getColor(context, R.color.palette_swatch_sage)
        )
        binding.swatchTerracotta.background = PaletteThemeManager.circleDrawable(
            ContextCompat.getColor(context, R.color.palette_swatch_terracotta)
        )
        binding.swatchSky.background = PaletteThemeManager.circleDrawable(
            ContextCompat.getColor(context, R.color.palette_swatch_sky)
        )
        binding.swatchRose.background = PaletteThemeManager.circleDrawable(
            ContextCompat.getColor(context, R.color.palette_swatch_rose)
        )

        binding.swatchCaliperRed.background = PaletteThemeManager.circleDrawable(
            CaliperColor.RED.argbHex
        )
        binding.swatchCaliperSilver.background = PaletteThemeManager.circleDrawable(
            CaliperColor.SILVER.argbHex
        )
        binding.swatchCaliperMint.background = PaletteThemeManager.circleDrawable(
            CaliperColor.MINT.argbHex
        )
    }

    private fun setupControls() {
        binding.btnCloseSettings.setOnClickListener { callbacks.onClose() }

        // Tab 1: Theme & Palette
        binding.btnThemeLight.setOnClickListener { callbacks.onSelectThemeMode(ThemeMode.LIGHT) }
        binding.btnThemeDark.setOnClickListener { callbacks.onSelectThemeMode(ThemeMode.DARK) }
        binding.btnThemeAuto.setOnClickListener { callbacks.onSelectThemeMode(ThemeMode.AUTO) }

        binding.btnPaletteSage.setOnClickListener { callbacks.onSelectPalette(PastelPalette.SAGE_MINT) }
        binding.btnPaletteTerracotta.setOnClickListener {
            callbacks.onSelectPalette(PastelPalette.EARTH_TERRACOTTA)
        }
        binding.btnPaletteSky.setOnClickListener { callbacks.onSelectPalette(PastelPalette.SKY_BREEZE) }
        binding.btnPaletteRose.setOnClickListener { callbacks.onSelectPalette(PastelPalette.ROSE_QUARTZ) }

        binding.btnLangId.setOnClickListener { callbacks.onSelectAppLanguage(AppLanguage.INDONESIAN) }
        binding.btnLangEn.setOnClickListener { callbacks.onSelectAppLanguage(AppLanguage.ENGLISH) }

        // Tab 2: Greeting
        binding.btnApplyNickname.setOnClickListener { submitNickname() }
        binding.etNickname.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitNickname()
                true
            } else {
                false
            }
        }
        binding.btnGreetWarm.setOnClickListener { callbacks.onSelectGreetStyle(GreetStyle.WARM) }
        binding.btnGreetShort.setOnClickListener { callbacks.onSelectGreetStyle(GreetStyle.SHORT) }
        binding.btnGreetFormal.setOnClickListener { callbacks.onSelectGreetStyle(GreetStyle.FORMAL) }

        // Tab 3: Vehicle & Plate
        binding.btnApplyPlate.setOnClickListener { submitPlate() }
        binding.etPlate.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitPlate()
                true
            } else {
                false
            }
        }
        binding.btnToggleHidePlate.setOnClickListener {
            callbacks.onToggleHidePlate(!currentState.hidePlate)
        }
        binding.btnWheelTe37.setOnClickListener { callbacks.onSelectWheelStyle(WheelStyle.TE37) }
        binding.btnWheelRpf1.setOnClickListener { callbacks.onSelectWheelStyle(WheelStyle.RPF1) }
        binding.btnWheelWork.setOnClickListener { callbacks.onSelectWheelStyle(WheelStyle.WORK) }

        binding.btnCaliperRed.setOnClickListener { callbacks.onSelectCaliperColor(CaliperColor.RED) }
        binding.btnCaliperSilver.setOnClickListener { callbacks.onSelectCaliperColor(CaliperColor.SILVER) }
        binding.btnCaliperMint.setOnClickListener { callbacks.onSelectCaliperColor(CaliperColor.MINT) }

        binding.btnLightsAuto.setOnClickListener { callbacks.onSelectLightsMode(LightsMode.AUTO) }
        binding.btnLightsOn.setOnClickListener { callbacks.onSelectLightsMode(LightsMode.ON) }
        binding.btnLightsOff.setOnClickListener { callbacks.onSelectLightsMode(LightsMode.OFF) }

        // Tab 4: Ergonomics & Display
        binding.btnHandRhd.setOnClickListener { callbacks.onSelectHandMode(HandMode.RHD) }
        binding.btnHandLhd.setOnClickListener { callbacks.onSelectHandMode(HandMode.LHD) }

        binding.btnLyricCompact.setOnClickListener { callbacks.onSelectLyricSize(LyricSize.COMPACT) }
        binding.btnLyricNormal.setOnClickListener { callbacks.onSelectLyricSize(LyricSize.NORMAL) }
        binding.btnLyricLarge.setOnClickListener { callbacks.onSelectLyricSize(LyricSize.LARGE) }

        // Tab 5: AC8257 System
        binding.btnToggleWeatherAnim.setOnClickListener {
            callbacks.onToggleWeatherAnim(!currentState.weatherAnimEnabled)
        }
        binding.btnSysPermNotif.setOnClickListener {
            callbacks.onOpenNotificationListenerSettings()
        }
        binding.btnSysPermWriteSettings.setOnClickListener {
            callbacks.onOpenWriteSettings()
        }
        binding.btnSysPermGps.setOnClickListener {
            callbacks.onRequestGpsPermission()
        }
        binding.btnResetDefaults.setOnClickListener {
            callbacks.onResetDefaults()
        }
    }

    private fun submitNickname() {
        val raw = binding.etNickname.text?.toString()?.trim().orEmpty()
        val resolved = raw.ifEmpty { LauncherPrefs.DEFAULT_NICKNAME }
        binding.etNickname.setText(resolved)
        hideKeyboard()
        callbacks.onApplyNickname(resolved)
    }

    private fun submitPlate() {
        val raw = binding.etPlate.text?.toString()?.trim()?.uppercase().orEmpty()
        val resolved = raw.ifEmpty { LauncherPrefs.DEFAULT_PLATE }
        binding.etPlate.setText(resolved)
        hideKeyboard()
        callbacks.onApplyPlate(resolved)
    }

    private fun applySurfaceAndHeaders(colors: PaletteColors) {
        binding.overlaySettings.setBackgroundColor(colors.surface)
        binding.tvSettingsTitle.setTextColor(colors.onSurface)
        binding.tvSettingsSubtitle.setTextColor(colors.onSurfaceVariant)
        binding.btnCloseSettings.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.ivCloseSettingsIcon.imageTintList = ColorStateList.valueOf(colors.onSurface)
        binding.tvCloseSettingsLabel.setTextColor(colors.onSurface)
        binding.viewSettingsDivider.setBackgroundColor(colors.outlineVariant)

        val rowRadiusPx = context.resources.getDimension(R.dimen.settings_row_radius)
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        val rowBg = {
            PaletteThemeManager.roundedDrawable(
                fillColor = colors.elevated,
                cornerRadiusPx = rowRadiusPx,
                strokeColor = colors.outlineVariant,
                strokeWidthPx = strokePx
            )
        }
        listOf(
            binding.rowThemeMode,
            binding.rowPalette,
            binding.rowLanguage,
            binding.rowNickname,
            binding.rowGreetStyle,
            binding.rowPlate,
            binding.rowHidePlate,
            binding.rowWheel,
            binding.rowCaliper,
            binding.rowLights,
            binding.rowHandMode,
            binding.rowLyricSize,
            binding.rowWeatherAnim,
            binding.rowSystemInfo,
            binding.rowPermissions,
            binding.rowReset
        ).forEach { it.background = rowBg() }

        listOf(
            binding.tvThemeModeTitle,
            binding.tvPaletteTitle,
            binding.tvLanguageTitle,
            binding.tvNicknameTitle,
            binding.tvGreetStyleTitle,
            binding.tvPlateTitle,
            binding.tvHidePlateTitle,
            binding.tvWheelTitle,
            binding.tvCaliperTitle,
            binding.tvLightsTitle,
            binding.tvHandTitle,
            binding.tvLyricSizeTitle,
            binding.tvWeatherAnimTitle,
            binding.tvSystemInfoTitle,
            binding.tvPermissionsTitle,
            binding.tvResetTitle
        ).forEach { it.setTextColor(colors.onSurface) }

        listOf(
            binding.tvThemeModeDesc,
            binding.tvPaletteDesc,
            binding.tvLanguageDesc,
            binding.tvNicknameDesc,
            binding.tvGreetStyleDesc,
            binding.tvPlateDesc,
            binding.tvHidePlateDesc,
            binding.tvWheelDesc,
            binding.tvCaliperDesc,
            binding.tvLightsDesc,
            binding.tvHandDesc,
            binding.tvLyricSizeDesc,
            binding.tvSystemInfoDesc,
            binding.tvPermissionsDesc,
            binding.tvResetDesc
        ).forEach { it.setTextColor(colors.onSurfaceVariant) }
    }

    private fun renderTabStyles() {
        val colors = currentColors
        val tabRadiusPx = context.resources.getDimension(R.dimen.settings_tab_radius)

        fun styleTab(container: View, icon: ImageView, label: TextView, selected: Boolean) {
            if (colors != null) {
                container.background = if (selected) {
                    PaletteThemeManager.roundedDrawable(colors.primaryContainer, tabRadiusPx)
                } else {
                    null
                }
                val fg = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                icon.imageTintList = ColorStateList.valueOf(fg)
                label.setTextColor(fg)
            } else {
                if (selected) {
                    container.setBackgroundResource(R.drawable.bg_settings_tab_active)
                } else {
                    container.background = null
                }
                val fg = ContextCompat.getColor(
                    context,
                    if (selected) R.color.md_on_primary_container else R.color.md_on_surface_variant
                )
                icon.imageTintList = ColorStateList.valueOf(fg)
                label.setTextColor(fg)
            }
        }

        styleTab(binding.tabTheme, binding.ivTabTheme, binding.tvTabTheme, activeTab == Tab.THEME)
        styleTab(binding.tabGreet, binding.ivTabGreet, binding.tvTabGreet, activeTab == Tab.GREET)
        styleTab(binding.tabCar, binding.ivTabCar, binding.tvTabCar, activeTab == Tab.CAR)
        styleTab(binding.tabLayout, binding.ivTabLayout, binding.tvTabLayout, activeTab == Tab.LAYOUT)
        styleTab(binding.tabSystem, binding.ivTabSystem, binding.tvTabSystem, activeTab == Tab.SYSTEM)
    }

    private fun renderThemeAndPalette(state: SettingsState, colors: PaletteColors) {
        styleTextPill(binding.btnThemeLight, state.themeMode == ThemeMode.LIGHT, colors)
        styleTextPill(binding.btnThemeDark, state.themeMode == ThemeMode.DARK, colors)
        styleTextPill(binding.btnThemeAuto, state.themeMode == ThemeMode.AUTO, colors)

        styleContainerPill(
            binding.btnPaletteSage,
            binding.tvPaletteSage,
            state.palette == PastelPalette.SAGE_MINT,
            colors
        )
        styleContainerPill(
            binding.btnPaletteTerracotta,
            binding.tvPaletteTerracotta,
            state.palette == PastelPalette.EARTH_TERRACOTTA,
            colors
        )
        styleContainerPill(
            binding.btnPaletteSky,
            binding.tvPaletteSky,
            state.palette == PastelPalette.SKY_BREEZE,
            colors
        )
        styleContainerPill(
            binding.btnPaletteRose,
            binding.tvPaletteRose,
            state.palette == PastelPalette.ROSE_QUARTZ,
            colors
        )

        styleTextPill(binding.btnLangId, state.appLanguage == AppLanguage.INDONESIAN, colors)
        styleTextPill(binding.btnLangEn, state.appLanguage == AppLanguage.ENGLISH, colors)
    }

    private fun renderGreeting(state: SettingsState, colors: PaletteColors) {
        val inputRadiusPx = 12f * context.resources.displayMetrics.density
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        binding.etNickname.background = PaletteThemeManager.roundedDrawable(
            fillColor = colors.containerHigh,
            cornerRadiusPx = inputRadiusPx,
            strokeColor = colors.outlineVariant,
            strokeWidthPx = strokePx
        )
        binding.etNickname.setTextColor(colors.onSurface)
        binding.etNickname.setHintTextColor(colors.onSurfaceVariant)
        if (!binding.etNickname.hasFocus() && binding.etNickname.text?.toString() != state.nickname) {
            binding.etNickname.setText(state.nickname)
        }

        binding.btnApplyNickname.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
        binding.btnApplyNickname.setTextColor(colors.onPrimaryContainer)

        styleTextPill(binding.btnGreetWarm, state.greetStyle == GreetStyle.WARM, colors)
        styleTextPill(binding.btnGreetShort, state.greetStyle == GreetStyle.SHORT, colors)
        styleTextPill(binding.btnGreetFormal, state.greetStyle == GreetStyle.FORMAL, colors)
    }

    private fun renderVehicle(state: SettingsState, colors: PaletteColors) {
        val inputRadiusPx = 12f * context.resources.displayMetrics.density
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        binding.etPlate.background = PaletteThemeManager.roundedDrawable(
            fillColor = colors.containerHigh,
            cornerRadiusPx = inputRadiusPx,
            strokeColor = colors.outlineVariant,
            strokeWidthPx = strokePx
        )
        binding.etPlate.setTextColor(colors.onSurface)
        binding.etPlate.setHintTextColor(colors.onSurfaceVariant)
        if (!binding.etPlate.hasFocus() && binding.etPlate.text?.toString() != state.plate) {
            binding.etPlate.setText(state.plate)
        }

        binding.btnApplyPlate.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
        binding.btnApplyPlate.setTextColor(colors.onPrimaryContainer)

        renderSwitch(
            track = binding.trackHidePlate,
            thumb = binding.thumbHidePlate,
            checked = state.hidePlate,
            colors = colors
        )

        styleTextPill(binding.btnWheelTe37, state.wheelStyle == WheelStyle.TE37, colors)
        styleTextPill(binding.btnWheelRpf1, state.wheelStyle == WheelStyle.RPF1, colors)
        styleTextPill(binding.btnWheelWork, state.wheelStyle == WheelStyle.WORK, colors)

        styleContainerPill(
            binding.btnCaliperRed,
            binding.tvCaliperRed,
            state.caliperColor == CaliperColor.RED,
            colors
        )
        styleContainerPill(
            binding.btnCaliperSilver,
            binding.tvCaliperSilver,
            state.caliperColor == CaliperColor.SILVER,
            colors
        )
        styleContainerPill(
            binding.btnCaliperMint,
            binding.tvCaliperMint,
            state.caliperColor == CaliperColor.MINT,
            colors
        )

        styleTextPill(binding.btnLightsAuto, state.lightsMode == LightsMode.AUTO, colors)
        styleTextPill(binding.btnLightsOn, state.lightsMode == LightsMode.ON, colors)
        styleTextPill(binding.btnLightsOff, state.lightsMode == LightsMode.OFF, colors)
    }

    private fun renderErgonomics(state: SettingsState, colors: PaletteColors) {
        styleTextPill(binding.btnHandRhd, state.handMode == HandMode.RHD, colors)
        styleTextPill(binding.btnHandLhd, state.handMode == HandMode.LHD, colors)

        styleTextPill(binding.btnLyricCompact, state.lyricSize == LyricSize.COMPACT, colors)
        styleTextPill(binding.btnLyricNormal, state.lyricSize == LyricSize.NORMAL, colors)
        styleTextPill(binding.btnLyricLarge, state.lyricSize == LyricSize.LARGE, colors)
    }

    private fun renderSystem(
        state: SettingsState,
        isWeatherAnimRunning: Boolean,
        systemStatus: SystemStatus,
        colors: PaletteColors
    ) {
        renderSwitch(
            track = binding.trackWeatherAnim,
            thumb = binding.thumbWeatherAnim,
            checked = state.weatherAnimEnabled,
            colors = colors
        )

        when {
            !state.weatherAnimEnabled -> {
                binding.tvWeatherAnimStatus.setText(R.string.settings_weather_anim_off)
                binding.tvWeatherAnimStatus.setTextColor(colors.onSurfaceVariant)
            }
            isWeatherAnimRunning -> {
                binding.tvWeatherAnimStatus.setText(R.string.settings_weather_anim_active)
                binding.tvWeatherAnimStatus.setTextColor(colors.primary)
            }
            else -> {
                binding.tvWeatherAnimStatus.setText(R.string.settings_weather_anim_paused)
                binding.tvWeatherAnimStatus.setTextColor(colors.secondary)
            }
        }

        renderPermissionButton(
            button = binding.btnSysPermNotif,
            label = "NotificationListener",
            granted = systemStatus.hasNotificationListenerPermission,
            colors = colors
        )
        renderPermissionButton(
            button = binding.btnSysPermWriteSettings,
            label = "WRITE_SETTINGS",
            granted = systemStatus.hasWriteSettingsPermission,
            colors = colors
        )
        renderPermissionButton(
            button = binding.btnSysPermGps,
            label = "GPS",
            granted = systemStatus.hasGpsPermission,
            colors = colors
        )

        binding.btnResetDefaults.background = PaletteThemeManager.pillDrawable(colors.errorContainer)
        binding.btnResetDefaults.setTextColor(colors.onErrorContainer)
    }

    private fun renderPermissionButton(
        button: TextView,
        label: String,
        granted: Boolean,
        colors: PaletteColors
    ) {
        if (granted) {
            button.text = context.getString(R.string.settings_perm_active_format, label)
            button.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
            button.setTextColor(colors.onPrimaryContainer)
        } else {
            button.text = context.getString(R.string.settings_perm_grant_format, label)
            button.background = PaletteThemeManager.pillDrawable(colors.errorContainer)
            button.setTextColor(colors.onErrorContainer)
        }
    }

    private fun renderSwitch(
        track: View,
        thumb: View,
        checked: Boolean,
        colors: PaletteColors
    ) {
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        track.background = PaletteThemeManager.pillDrawable(
            fillColor = if (checked) colors.primary else colors.containerHigh,
            strokeColor = if (checked) null else colors.outlineVariant,
            strokeWidthPx = if (checked) 0 else strokePx
        )
        thumb.background = PaletteThemeManager.circleDrawable(
            fillColor = if (checked) colors.elevated else colors.onSurfaceVariant
        )
        val travelPx = 24f * context.resources.displayMetrics.density
        thumb.translationX = if (checked) travelPx else 0f
    }

    private fun styleTextPill(pill: TextView, selected: Boolean, colors: PaletteColors) {
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        if (selected) {
            pill.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
            pill.setTextColor(colors.onPrimaryContainer)
        } else {
            pill.background = PaletteThemeManager.pillDrawable(
                fillColor = colors.containerHigh,
                strokeColor = colors.outlineVariant,
                strokeWidthPx = strokePx
            )
            pill.setTextColor(colors.onSurfaceVariant)
        }
    }

    private fun styleContainerPill(
        container: View,
        label: TextView,
        selected: Boolean,
        colors: PaletteColors
    ) {
        val strokePx = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        if (selected) {
            container.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
            label.setTextColor(colors.onPrimaryContainer)
        } else {
            container.background = PaletteThemeManager.pillDrawable(
                fillColor = colors.containerHigh,
                strokeColor = colors.outlineVariant,
                strokeWidthPx = strokePx
            )
            label.setTextColor(colors.onSurfaceVariant)
        }
    }

    private fun hideKeyboard() {
        binding.etNickname.clearFocus()
        binding.etPlate.clearFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.overlaySettings.windowToken, 0)
    }

    companion object {
        private const val OVERLAY_ANIM_MS = 220L
    }
}
