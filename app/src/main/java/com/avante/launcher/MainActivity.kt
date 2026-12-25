package com.avante.launcher

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.ForecastSlot
import com.avante.launcher.data.model.GreetingIconType
import com.avante.launcher.data.model.HandMode
import com.avante.launcher.data.model.LightsMode
import com.avante.launcher.data.model.LyricSize
import com.avante.launcher.data.model.LyricsState
import com.avante.launcher.data.model.MediaState
import com.avante.launcher.data.model.SpeedState
import com.avante.launcher.data.model.SystemStatus
import com.avante.launcher.data.model.ThemeMode
import com.avante.launcher.data.model.VolumeState
import com.avante.launcher.data.model.WeatherCondition
import com.avante.launcher.data.model.WeatherState
import com.avante.launcher.databinding.ActivityMainBinding
import com.avante.launcher.ui.ActiveOverlay
import com.avante.launcher.ui.MainViewModel
import com.avante.launcher.ui.apps.AllAppsOverlayController
import com.avante.launcher.ui.apps.GanjilGenapDialog
import com.avante.launcher.ui.apps.NavChooserDialog
import com.avante.launcher.ui.dock.FloatingDockController
import com.avante.launcher.ui.home.AmbientWashController
import com.avante.launcher.ui.home.HomeShortcutsAdapter
import com.avante.launcher.ui.lyrics.CenterSmoothScroller
import com.avante.launcher.ui.lyrics.LyricsAdapter
import com.avante.launcher.ui.lyrics.LyricsOverlayController
import com.avante.launcher.ui.settings.SettingsCallbacks
import com.avante.launcher.ui.settings.SettingsOverlayController
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import com.avante.launcher.util.GanjilGenapHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by lazy {
        ViewModelProvider(this)[MainViewModel::class.java]
    }

    private lateinit var ambientWashController: AmbientWashController
    private lateinit var dockController: FloatingDockController
    private lateinit var shortcutsAdapter: HomeShortcutsAdapter
    private lateinit var inlineLyricsAdapter: LyricsAdapter
    private lateinit var lyricsOverlayController: LyricsOverlayController
    private lateinit var allAppsOverlayController: AllAppsOverlayController
    private lateinit var settingsOverlayController: SettingsOverlayController

    private var isSeekingMedia = false
    private var isDraggingVolume = false
    private var isLifecycleResumed = false
    private var lastInlineLyricsKey = ""
    private var lastInlineActiveIndex = -1
    private var lastArtTrackKey: String? = null
    private var lastHasArt: Boolean = false
    private var hasPromptedGpsThisSession = false
    private var lastWriteSettingsToastAtMs = -WRITE_SETTINGS_TOAST_INTERVAL_MS
    private var timeReceiverRegistered = false
    private var appliedHandMode: HandMode = HandMode.RHD
    private var currentColors: PaletteColors? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshGpsPermission()
        viewModel.refreshSystemStatus()
        if (granted) {
            viewModel.refreshWeather()
        }
    }

    private val timeTickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            viewModel.refreshClockTick()
            updateDateTimeAndCockpitHeader()
            applyNightMode(viewModel.themeMode.value)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val tag = LauncherPrefs.readLanguageTag(newBase)
        val locale = if (tag == AppLanguage.ENGLISH.tag) Locale.US else Locale("id", "ID")
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyNightMode(viewModel.themeMode.value)
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsetsAndImmersive()
        setupViews()
        observeState()

        requestGpsIfFirstLaunch()
    }

    override fun onStart() {
        super.onStart()
        registerTimeReceiver()
    }

    override fun onResume() {
        super.onResume()
        isLifecycleResumed = true
        applyImmersiveMode()
        viewModel.refreshClockTick()
        updateDateTimeAndCockpitHeader()
        viewModel.refreshSystemStatus()
        viewModel.refreshMediaSessions()
        viewModel.refreshVolume()
        viewModel.refreshGpsPermission()
        updateShowcaseState()
        updateShowcasePauseState()
    }

    override fun onPause() {
        isLifecycleResumed = false
        updateShowcasePauseState()
        super.onPause()
    }

    override fun onStop() {
        unregisterTimeReceiver()
        super.onStop()
    }

    override fun onDestroy() {
        if (::ambientWashController.isInitialized) {
            ambientWashController.release()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.closeOverlays()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (!viewModel.adjustVolume(VOLUME_STEP_PERCENT)) {
                    promptWriteSettingsToast()
                    return super.onKeyDown(keyCode, event)
                }
                true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (!viewModel.adjustVolume(-VOLUME_STEP_PERCENT)) {
                    promptWriteSettingsToast()
                    return super.onKeyDown(keyCode, event)
                }
                true
            }
            KeyEvent.KEYCODE_MUTE -> {
                if (!viewModel.toggleMute()) {
                    promptWriteSettingsToast()
                    return super.onKeyDown(keyCode, event)
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KEYCODE_HCN_STEP_FORWARD -> {
                viewModel.nextTrack()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KEYCODE_HCN_STEP_BACKWARD -> {
                viewModel.previousTrack()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KEYCODE_HCN_MUSIC -> {
                viewModel.playPause()
                true
            }
            KEYCODE_HCN_LAUNCHER_APPS -> {
                viewModel.toggleOverlay(ActiveOverlay.APPS)
                true
            }
            KeyEvent.KEYCODE_HOME -> {
                viewModel.closeOverlays()
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                // Close active overlay; consume at Home so launcher never exits
                viewModel.closeOverlays()
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun setupWindowInsetsAndImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootCanvas) { view, windowInsets ->
            val sysBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
            windowInsets
        }
        applyImmersiveMode()
    }

    private fun applyImmersiveMode() {
        val controller = WindowCompat.getInsetsController(window, binding.rootCanvas)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
        val isNight = viewModel.isDarkTheme.value
        controller.isAppearanceLightStatusBars = !isNight
        controller.isAppearanceLightNavigationBars = !isNight
    }

    private fun setupViews() {
        ambientWashController = AmbientWashController(
            context = this,
            weatherWashView = binding.weatherWashView,
            musicWashView = binding.musicWashView
        )

        setupTopBar()
        setupCockpit()
        setupMediaAndInlineLyrics()
        setupShortcuts()
        setupVolumeRail()
        setupOverlaysAndDock()
    }

    private fun setupTopBar() {
        updateDateTimeAndCockpitHeader()
        binding.btnTopWeather.setOnClickListener {
            viewModel.refreshWeather()
            Toast.makeText(this, R.string.weather_refreshing, Toast.LENGTH_SHORT).show()
        }
        binding.btnThemeToggle.setOnClickListener {
            val nextMode = viewModel.cycleThemeMode()
            applyNightMode(nextMode)
        }
        binding.btnSettings.setOnClickListener {
            viewModel.toggleOverlay(ActiveOverlay.SETTINGS)
        }
    }

    private fun setupCockpit() {
        binding.greetingBlock.setOnClickListener {
            viewModel.setOverlay(ActiveOverlay.SETTINGS)
            settingsOverlayController.showTab(SettingsOverlayController.Tab.GREET)
        }

        binding.btnGagePill.setOnClickListener {
            GanjilGenapDialog(
                context = this,
                status = viewModel.evaluateGanjilGenap(),
                colors = currentColors,
                onOpenSettings = {
                    viewModel.setOverlay(ActiveOverlay.SETTINGS)
                    settingsOverlayController.showTab(SettingsOverlayController.Tab.CAR)
                }
            ).show()
        }

        binding.weatherBlock.setOnClickListener {
            viewModel.refreshWeather()
            Toast.makeText(this, R.string.weather_refreshing, Toast.LENGTH_SHORT).show()
        }

        binding.btnCarWheel.setOnClickListener {
            val nextWheel = viewModel.cycleWheelStyle()
            Toast.makeText(
                this,
                getString(R.string.toast_wheel_format, nextWheel.displayName),
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.btnCarPlate.setOnClickListener {
            viewModel.toggleHidePlate()
        }

        binding.btnCarLights.setOnClickListener {
            viewModel.cycleLightsMode()
        }
    }

    private fun setupMediaAndInlineLyrics() {
        val artRadiusPx = resources.getDimension(R.dimen.album_art_radius)
        binding.ivAlbumArt.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, artRadiusPx)
            }
        }
        binding.ivAlbumArt.clipToOutline = true
        binding.ivAlbumArt.setOnClickListener { viewModel.openBitChord() }

        binding.btnLyricsSourcePill.setOnClickListener {
            viewModel.setOverlay(ActiveOverlay.SETTINGS)
            settingsOverlayController.showTab(SettingsOverlayController.Tab.SYSTEM)
        }
        binding.btnMediaPrev.setOnClickListener { viewModel.previousTrack() }
        binding.btnMediaPlayPause.setOnClickListener { viewModel.playPause() }
        binding.btnMediaNext.setOnClickListener { viewModel.nextTrack() }
        binding.btnMediaExpand.setOnClickListener { viewModel.setOverlay(ActiveOverlay.LYRICS) }

        binding.sbMediaProgress.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val duration = viewModel.mediaState.value.durationMs
                    if (duration > 0L) {
                        val previewPos = duration * progress / SCRUBBER_MAX
                        binding.tvMediaElapsed.text = formatDuration(previewPos)
                    }
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isSeekingMedia = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val duration = viewModel.mediaState.value.durationMs
                val progress = seekBar?.progress ?: 0
                if (duration > 0L) {
                    viewModel.seekTo(duration * progress / SCRUBBER_MAX)
                }
                isSeekingMedia = false
            }
        })

        inlineLyricsAdapter = LyricsAdapter(
            mode = LyricsAdapter.Mode.INLINE,
            onLineClick = { line -> viewModel.seekToLyric(line) }
        )
        binding.rvInlineLyrics.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = inlineLyricsAdapter
            itemAnimator = null
        }
    }

    private fun setupShortcuts() {
        binding.btnManageShortcuts.setOnClickListener {
            viewModel.setOverlay(ActiveOverlay.APPS)
        }
        shortcutsAdapter = HomeShortcutsAdapter(
            iconProvider = { pkg -> viewModel.getAppIcon(pkg) },
            onAppClick = { app ->
                if (!viewModel.launchApp(app.packageName)) {
                    Toast.makeText(this, app.label, Toast.LENGTH_SHORT).show()
                }
            },
            onManageClick = { viewModel.setOverlay(ActiveOverlay.APPS) }
        )
        binding.rvHomeShortcuts.apply {
            layoutManager = LinearLayoutManager(this@MainActivity, RecyclerView.HORIZONTAL, false)
            adapter = shortcutsAdapter
        }
    }

    private fun setupVolumeRail() {
        binding.volumeRailView.onDragStateListener = { dragging ->
            isDraggingVolume = dragging
            updateVolumePercentStyle(
                isMuted = viewModel.volumeState.value.isMuted,
                isDragging = dragging
            )
        }
        binding.volumeRailView.onVolumeChangeListener = { pct, fromUser ->
            if (fromUser) {
                binding.tvVolumePercent.text = "$pct%"
                if (!viewModel.setVolume(pct)) {
                    promptWriteSettingsToast()
                }
            }
        }
        binding.volumeRailView.onDragEndListener = { finalPct ->
            val currentVolume = viewModel.volumeState.value
            if (!canWriteSettings() || finalPct != currentVolume.percentage) {
                renderVolume(currentVolume)
            }
        }
        binding.btnVolumeMute.setOnClickListener {
            if (!viewModel.toggleMute()) {
                promptWriteSettingsToast(force = true)
                if (!canWriteSettings()) {
                    viewModel.openWriteSettings()
                }
            }
        }
        binding.btnVolumeMute.setOnLongClickListener {
            viewModel.showSystemVolumeUi()
            true
        }
        binding.btnVolumeDown.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (!viewModel.adjustVolume(-VOLUME_STEP_PERCENT)) {
                promptWriteSettingsToast()
            }
        }
        binding.btnVolumeUp.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (!viewModel.adjustVolume(VOLUME_STEP_PERCENT)) {
                promptWriteSettingsToast()
            }
        }
    }

    private fun setupOverlaysAndDock() {
        val lyricsRoot = binding.root.findViewById<View>(R.id.overlayFullscreenLyrics)
        lyricsOverlayController = LyricsOverlayController(
            rootView = lyricsRoot,
            onPlayPause = { viewModel.playPause() },
            onPrevious = { viewModel.previousTrack() },
            onNext = { viewModel.nextTrack() },
            onSeekTo = { posMs -> viewModel.seekTo(posMs) },
            onLineClick = { line -> viewModel.seekToLyric(line) },
            onRefreshLyrics = { viewModel.refreshLyrics() },
            onOpenNotificationListenerSettings = { viewModel.openNotificationListenerSettings() },
            onClose = { viewModel.closeOverlays() },
            onSelectLyricSource = { mode -> viewModel.setLyricSourceMode(mode) }
        )

        val appsRoot = binding.root.findViewById<View>(R.id.overlayAllApps)
        allAppsOverlayController = AllAppsOverlayController(
            rootView = appsRoot,
            iconProvider = { pkg -> viewModel.getAppIcon(pkg) },
            onAppClick = { app ->
                if (viewModel.launchApp(app.packageName)) {
                    viewModel.closeOverlays()
                }
            },
            onTogglePin = { app -> viewModel.togglePinApp(app.packageName) },
            onOpenNotificationListenerSettings = { viewModel.openNotificationListenerSettings() },
            onOpenWriteSettings = { viewModel.openWriteSettings() },
            onRequestGpsPermission = { requestGpsPermission() },
            onClose = { viewModel.closeOverlays() }
        )

        val settingsRoot = binding.root.findViewById<View>(R.id.overlaySettings)
        settingsOverlayController = SettingsOverlayController(
            rootView = settingsRoot,
            callbacks = SettingsCallbacks(
                onSelectThemeMode = { mode ->
                    viewModel.setThemeMode(mode)
                    applyNightMode(mode)
                },
                onSelectPalette = { palette -> viewModel.setPalette(palette) },
                onApplyNickname = { nickname -> viewModel.setNickname(nickname) },
                onSelectGreetStyle = { style -> viewModel.setGreetStyle(style) },
                onApplyPlate = { plate -> viewModel.setPlate(plate) },
                onToggleHidePlate = { hide -> viewModel.setHidePlate(hide) },
                onSelectWheelStyle = { wheel -> viewModel.setWheelStyle(wheel) },
                onSelectCaliperColor = { color -> viewModel.setCaliperColor(color) },
                onSelectLightsMode = { mode -> viewModel.setLightsMode(mode) },
                onSelectHandMode = { hand -> viewModel.setHandMode(hand) },
                onSelectLyricSize = { size -> viewModel.setLyricSize(size) },
                onSelectAppLanguage = { language ->
                    if (viewModel.appLanguage.value != language) {
                        viewModel.setAppLanguage(language)
                        recreate()
                    }
                },
                onSelectLyricSourceMode = { mode -> viewModel.setLyricSourceMode(mode) },
                onToggleWeatherAnim = { enabled -> viewModel.setWeatherAnimEnabled(enabled) },
                onOpenNotificationListenerSettings = { viewModel.openNotificationListenerSettings() },
                onOpenWriteSettings = { viewModel.openWriteSettings() },
                onRequestGpsPermission = { requestGpsPermission() },
                onResetDefaults = {
                    val languageChanged = viewModel.appLanguage.value != AppLanguage.INDONESIAN
                    viewModel.resetSettingsToDefaults()
                    applyNightMode(viewModel.themeMode.value)
                    Toast.makeText(this, R.string.settings_reset_toast, Toast.LENGTH_SHORT).show()
                    if (languageChanged) {
                        recreate()
                    }
                },
                onClose = { viewModel.closeOverlays() }
            )
        )

        dockController = FloatingDockController(
            context = this,
            dockContainer = binding.floatingDock,
            itemHome = binding.dockItemHome,
            iconHome = binding.dockIconHome,
            labelHome = binding.dockLabelHome,
            itemMaps = binding.dockItemMaps,
            iconMaps = binding.dockIconMaps,
            labelMaps = binding.dockLabelMaps,
            itemLyrics = binding.dockItemLyrics,
            iconLyrics = binding.dockIconLyrics,
            labelLyrics = binding.dockLabelLyrics,
            itemApps = binding.dockItemApps,
            iconApps = binding.dockIconApps,
            labelApps = binding.dockLabelApps,
            onHomeClick = { viewModel.closeOverlays() },
            onMapsClick = {
                if (!viewModel.launchNavigation()) {
                    Toast.makeText(this, R.string.nav_not_installed, Toast.LENGTH_SHORT).show()
                }
            },
            onMapsLongClick = { showNavChooserDialog() },
            onLyricsClick = { viewModel.toggleOverlay(ActiveOverlay.LYRICS) },
            onAppsClick = { viewModel.toggleOverlay(ActiveOverlay.APPS) }
        )
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.paletteColors.collect { colors ->
                        currentColors = colors
                        applyPalette(colors)
                    }
                }
                launch {
                    viewModel.isDarkTheme.collect { dark ->
                        applyNightMode(viewModel.themeMode.value)
                        applyImmersiveMode()
                        renderThemePill(viewModel.themeMode.value, dark)
                        updateShowcaseState()
                    }
                }
                launch {
                    viewModel.themeMode.collect { mode ->
                        renderThemePill(mode, viewModel.isDarkTheme.value)
                    }
                }
                launch {
                    viewModel.settingsState.collect { state ->
                        applyHandMode(state.handMode)
                        renderGreeting()
                        renderGanjilGenap()
                        renderCarMetaBar()
                        applyLyricSize(state.lyricSize)
                        lyricsOverlayController.updateLyricSourceMode(state.lyricSourceMode)
                        updateShowcaseState()
                        renderSettingsOverlay()
                    }
                }
                launch {
                    viewModel.systemStatus.collect { status ->
                        renderSystemStatus(status)
                        lyricsOverlayController.updateSystemStatus(status)
                        allAppsOverlayController.updatePermissions(status)
                        renderSettingsOverlay()
                    }
                }
                launch {
                    viewModel.speedState.collect { speed ->
                        renderSpeed(speed)
                        updateShowcaseState()
                    }
                }
                launch {
                    viewModel.weatherState.collect { weather ->
                        renderWeather(weather)
                        ambientWashController.updateWeather(weather.condition, viewModel.isDarkTheme.value)
                        updateShowcaseState()
                    }
                }
                launch {
                    viewModel.mediaState.collect { media ->
                        renderMedia(media)
                        ambientWashController.updateMusic(media, viewModel.isDarkTheme.value)
                        lyricsOverlayController.render(
                            mediaState = media,
                            lyricsState = viewModel.lyricsState.value,
                            isDarkTheme = viewModel.isDarkTheme.value
                        )
                    }
                }
                launch {
                    viewModel.lyricsState.collect { lyrics ->
                        renderInlineLyrics(lyrics)
                        lyricsOverlayController.render(
                            mediaState = viewModel.mediaState.value,
                            lyricsState = lyrics,
                            isDarkTheme = viewModel.isDarkTheme.value
                        )
                    }
                }
                launch {
                    viewModel.volumeState.collect { volume ->
                        renderVolume(volume)
                    }
                }
                launch {
                    viewModel.pinnedApps.collect { apps ->
                        shortcutsAdapter.submitApps(apps)
                    }
                }
                launch {
                    viewModel.allApps.collect { apps ->
                        allAppsOverlayController.submitApps(apps)
                    }
                }
                launch {
                    viewModel.activeOverlay.collect { overlay ->
                        renderActiveOverlay(overlay)
                    }
                }
            }
        }
    }

    private fun applyPalette(colors: PaletteColors) {
        val density = resources.displayMetrics.density
        val strokePx = density.roundToInt().coerceAtLeast(1)
        val artRadiusPx = resources.getDimension(R.dimen.album_art_radius)

        // Root & Row Surfaces
        binding.rootCanvas.setBackgroundColor(colors.surface)
        binding.rowDock.setBackgroundColor(colors.surface)
        binding.topBarHairline.setBackgroundColor(colors.outlineVariant)
        binding.dockTopHairline.setBackgroundColor(colors.outlineVariant)
        binding.cockpitRightHairline.background = createFadingHairline(colors.outlineVariant, vertical = true)
        binding.cockpitHairline1.background = createFadingHairline(colors.outlineVariant, vertical = false)
        binding.cockpitHairline2.background = createFadingHairline(colors.outlineVariant, vertical = false)
        binding.speedWeatherDivider.background = createFadingHairline(colors.outlineVariant, vertical = true)
        binding.mediaHairline1.background = createFadingHairline(colors.outlineVariant, vertical = false)
        binding.mediaHairline2.background = createFadingHairline(colors.outlineVariant, vertical = false)
        binding.mediaHairline3.background = createFadingHairline(colors.outlineVariant, vertical = false)
        binding.weatherSlotsDivider.setBackgroundColor(colors.outlineVariant)

        // Row 1 Top Bar
        binding.pillGpsStatus.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.pillBtStatus.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.btnTopWeather.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.btnThemeToggle.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
        binding.tvGpsStatus.setTextColor(colors.onSurfaceVariant)
        binding.tvBtStatus.setTextColor(colors.onSurfaceVariant)
        binding.tvTopWeather.setTextColor(colors.onSurface)
        binding.tvThemeLabel.setTextColor(colors.onSurface)
        binding.ivThemeIcon.imageTintList = ColorStateList.valueOf(colors.onSurface)
        styleSettingsTopButton(colors, viewModel.activeOverlay.value == ActiveOverlay.SETTINGS)

        // Cockpit: Hero Clock, Greeting, Speedometer, Weather, Car Meta
        binding.tvHeroClock.setTextColor(colors.onSurface)
        binding.tvClockWib.setTextColor(colors.onSurfaceDim)
        binding.tvCockpitDate.setTextColor(colors.onSurface)
        binding.tvGreetTitle.setTextColor(colors.onSurface)
        binding.tvGreetSub.setTextColor(colors.onSurfaceVariant)

        binding.speedometerView.applyPalette(colors)
        binding.tvSpeedValue.setTextColor(colors.onSurface)
        binding.tvSpeedUnit.setTextColor(colors.onSurfaceVariant)

        binding.tvWeatherTemp.setTextColor(colors.onSurface)
        binding.tvWeatherCondition.setTextColor(colors.onSurface)
        binding.tvWeatherDetail.setTextColor(colors.onSurfaceVariant)
        binding.tvWetRoadBadge.background = PaletteThemeManager.pillDrawable(colors.secondaryContainer)
        binding.tvWetRoadBadge.setTextColor(colors.onSecondaryContainer)
        binding.tvForecastLabel1.setTextColor(colors.onSurfaceDim)
        binding.tvForecastLabel2.setTextColor(colors.onSurfaceDim)
        binding.tvForecastLabel3.setTextColor(colors.onSurfaceDim)
        binding.tvForecastValue1.setTextColor(colors.onSurface)
        binding.tvForecastValue2.setTextColor(colors.onSurface)
        binding.tvForecastValue3.setTextColor(colors.onSurface)

        binding.tvCarShowcaseTitle.setTextColor(colors.onSurfaceVariant)

        // Media & Lyrics Column
        binding.btnLyricsSourcePill.background = PaletteThemeManager.pillDrawable(colors.secondaryContainer)
        binding.viewNpSourceDot.background = PaletteThemeManager.circleDrawable(colors.secondary)
        binding.tvLyricsSourceBadge.setTextColor(colors.onSecondaryContainer)
        binding.tvTrackTitle.setTextColor(colors.onSurface)
        binding.tvTrackArtist.setTextColor(colors.onSurfaceVariant)
        binding.btnMediaPrev.imageTintList = ColorStateList.valueOf(colors.onSurfaceVariant)
        binding.btnMediaNext.imageTintList = ColorStateList.valueOf(colors.onSurfaceVariant)
        binding.btnMediaPlayPause.background = PaletteThemeManager.circleDrawable(colors.secondaryContainer)
        binding.btnMediaPlayPause.imageTintList = ColorStateList.valueOf(colors.onSecondaryContainer)
        binding.sbMediaProgress.progressTintList = ColorStateList.valueOf(colors.secondary)
        binding.sbMediaProgress.thumbTintList = ColorStateList.valueOf(colors.secondary)
        binding.sbMediaProgress.progressBackgroundTintList = ColorStateList.valueOf(colors.containerHigh)
        binding.tvMediaElapsed.setTextColor(colors.onSurfaceDim)
        binding.tvMediaTimeSep.setTextColor(colors.onSurfaceDim)
        binding.tvMediaDuration.setTextColor(colors.onSurfaceDim)
        binding.tvInlineLyricsHead.setTextColor(colors.onSurfaceDim)
        binding.tvShortcutsTitle.setTextColor(colors.onSurfaceDim)
        binding.tvInlineLyricsEmpty.setTextColor(colors.onSurfaceVariant)

        val miniPillBg = {
            PaletteThemeManager.pillDrawable(
                fillColor = colors.elevated,
                strokeColor = colors.outlineVariant,
                strokeWidthPx = strokePx
            )
        }
        binding.btnMediaExpand.background = miniPillBg()
        binding.ivMediaExpandIcon.imageTintList = ColorStateList.valueOf(colors.onSurface)
        binding.tvMediaExpandLabel.setTextColor(colors.onSurface)
        binding.btnManageShortcuts.background = miniPillBg()
        binding.tvShortcutsTitle.setTextColor(colors.onSurfaceDim)
        binding.btnManageShortcuts.setTextColor(colors.onSurface)

        if (!lastHasArt) {
            binding.ivAlbumArt.background = PaletteThemeManager.roundedDrawable(colors.secondaryContainer, artRadiusPx)
            binding.ivAlbumArt.imageTintList = ColorStateList.valueOf(colors.onSecondaryContainer)
        }

        // Horizontal Volume Bar
        binding.rowVolumeBar.setBackgroundColor(Color.TRANSPARENT)
        binding.volumeRailView.applyPalette(colors)
        styleVolumeStepButtons(colors, isMuted = viewModel.volumeState.value.isMuted)
        updateVolumePercentStyle(
            isMuted = viewModel.volumeState.value.isMuted,
            isDragging = isDraggingVolume
        )

        // Sub-controllers & Adapters
        ambientWashController.applyPalette(
            colors = colors,
            condition = viewModel.weatherState.value.condition,
            mediaState = viewModel.mediaState.value,
            isNightMode = viewModel.isDarkTheme.value
        )
        dockController.applyPalette(colors)
        shortcutsAdapter.applyPalette(colors)
        inlineLyricsAdapter.applyPalette(colors)
        lyricsOverlayController.applyPalette(colors)
        allAppsOverlayController.applyPalette(colors)

        // Re-render stateful badges with new palette
        renderSystemStatus(viewModel.systemStatus.value)
        renderGreeting()
        renderGanjilGenap()
        renderSpeed(viewModel.speedState.value)
        renderCarMetaBar()
        renderVolume(viewModel.volumeState.value)
        renderSettingsOverlay()
    }

    private fun styleSettingsTopButton(colors: PaletteColors, isActive: Boolean) {
        val strokePx = resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        if (isActive) {
            binding.ivSettingsBtnCircle.background = PaletteThemeManager.circleDrawable(colors.primaryContainer)
            binding.ivSettingsBtnCircle.imageTintList = ColorStateList.valueOf(colors.onPrimaryContainer)
        } else {
            binding.ivSettingsBtnCircle.background = PaletteThemeManager.circleDrawable(
                fillColor = colors.elevated,
                strokeColor = colors.outlineVariant,
                strokeWidthPx = strokePx
            )
            binding.ivSettingsBtnCircle.imageTintList = ColorStateList.valueOf(colors.onSurface)
        }
    }

    private fun applyHandMode(handMode: HandMode) {
        if (appliedHandMode == handMode) return
        appliedHandMode = handMode

        val cockpitGapPx = resources.getDimensionPixelSize(R.dimen.cockpit_padding_end)
        val mediaGapPx = resources.getDimensionPixelSize(R.dimen.workspace_column_gap)

        binding.homeStage.removeAllViews()
        if (handMode == HandMode.LHD) {
            binding.colMedia.setPaddingRelative(0, 0, mediaGapPx, 0)
            binding.colCockpit.setPaddingRelative(cockpitGapPx, 0, 0, 0)
            binding.homeStage.addView(binding.colMedia)
            binding.homeStage.addView(binding.cockpitRightHairline)
            binding.homeStage.addView(binding.colCockpit)
        } else {
            binding.colCockpit.setPaddingRelative(0, 0, cockpitGapPx, 0)
            binding.colMedia.setPaddingRelative(mediaGapPx, 0, 0, 0)
            binding.homeStage.addView(binding.colCockpit)
            binding.homeStage.addView(binding.cockpitRightHairline)
            binding.homeStage.addView(binding.colMedia)
        }
    }

    private fun applyLyricSize(size: LyricSize) {
        inlineLyricsAdapter.setLyricSize(size)
        lyricsOverlayController.setLyricSize(size)
    }

    private fun activeLocale(): Locale {
        return when (viewModel.appLanguage.value) {
            AppLanguage.ENGLISH -> Locale.US
            AppLanguage.INDONESIAN -> Locale("id", "ID")
        }
    }

    private fun updateDateTimeAndCockpitHeader() {
        binding.tvHeroClock.text = SimpleDateFormat("HH:mm", activeLocale()).format(Date())
        renderGreeting()
        renderGanjilGenap()
    }

    private fun renderGanjilGenap() {
        val status = viewModel.evaluateGanjilGenap()
        binding.tvCockpitDate.text = status.formattedDate.ifBlank {
            SimpleDateFormat("EEE, d MMM yyyy", activeLocale()).format(Date())
        }
        binding.tvGagePill.text = status.summaryLabel

        val colors = currentColors
        if (colors != null) {
            val (bg, fg) = when {
                status.isWeekend -> colors.secondaryContainer to colors.onSecondaryContainer
                status.isAllowedToday -> colors.primaryContainer to colors.onPrimaryContainer
                else -> colors.errorContainer to colors.onErrorContainer
            }
            binding.btnGagePill.background = PaletteThemeManager.pillDrawable(bg)
            binding.tvGagePill.setTextColor(fg)
            binding.ivGageIcon.imageTintList = ColorStateList.valueOf(fg)
        } else {
            val bgRes: Int
            val fgRes: Int
            when {
                status.isWeekend -> {
                    bgRes = R.drawable.bg_pill_secondary_container
                    fgRes = R.color.md_on_secondary_container
                }
                status.isAllowedToday -> {
                    bgRes = R.drawable.bg_pill_primary_container
                    fgRes = R.color.md_on_primary_container
                }
                else -> {
                    bgRes = R.drawable.bg_pill_error_container
                    fgRes = R.color.md_on_error_container
                }
            }
            binding.btnGagePill.setBackgroundResource(bgRes)
            val fgColor = ContextCompat.getColor(this, fgRes)
            binding.tvGagePill.setTextColor(fgColor)
            binding.ivGageIcon.imageTintList = ColorStateList.valueOf(fgColor)
        }
    }

    private fun renderGreeting() {
        val info = viewModel.computeGreeting()
        val colors = currentColors
        val nickname = viewModel.nickname.value.trim()

        val titleColor = colors?.primary ?: ContextCompat.getColor(this, R.color.md_primary)
        if (nickname.isNotEmpty()) {
            val startIdx = info.greeting.indexOf(nickname, ignoreCase = true)
            if (startIdx >= 0) {
                val spannable = SpannableString(info.greeting)
                spannable.setSpan(
                    ForegroundColorSpan(titleColor),
                    startIdx,
                    startIdx + nickname.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                binding.tvGreetTitle.text = spannable
            } else {
                binding.tvGreetTitle.text = info.greeting
            }
        } else {
            binding.tvGreetTitle.text = info.greeting
        }

        binding.tvGreetSub.text = info.subtitle
        binding.ivGreetIcon.setImageResource(
            when (info.iconType) {
                GreetingIconType.SUN -> R.drawable.ic_theme_sun
                GreetingIconType.SUNSET -> R.drawable.ic_theme_sunset
                GreetingIconType.MOON -> R.drawable.ic_theme_moon
            }
        )

        val isMoon = info.iconType == GreetingIconType.MOON
        val accentColor = when {
            colors != null && isMoon -> colors.secondary
            colors != null -> colors.tertiary
            isMoon -> ContextCompat.getColor(this, R.color.md_secondary)
            else -> ContextCompat.getColor(this, R.color.md_tertiary)
        }
        val medallionBg = when {
            colors != null && isMoon -> colors.secondaryContainer
            colors != null -> colors.tertiaryContainer
            isMoon -> ContextCompat.getColor(this, R.color.md_secondary_container)
            else -> ContextCompat.getColor(this, R.color.md_tertiary_container)
        }
        val medallionFg = when {
            colors != null && isMoon -> colors.onSecondaryContainer
            colors != null -> colors.onTertiaryContainer
            isMoon -> ContextCompat.getColor(this, R.color.md_on_secondary_container)
            else -> ContextCompat.getColor(this, R.color.md_on_tertiary_container)
        }

        val bannerRadiusPx = resources.getDimension(R.dimen.greeting_block_radius)
        val softTint = ColorUtils.setAlphaComponent(medallionBg, 158)
        val transparentTint = ColorUtils.setAlphaComponent(medallionBg, 0)
        binding.greetingBlock.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(softTint, transparentTint)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = bannerRadiusPx
        }
        binding.viewGreetAccentBar.background = PaletteThemeManager.pillDrawable(accentColor)
        binding.greetIconWrap.background = PaletteThemeManager.circleDrawable(medallionBg)
        binding.ivGreetIcon.imageTintList = ColorStateList.valueOf(medallionFg)
    }

    private fun renderCarMetaBar() {
        val wheel = viewModel.wheelStyle.value
        val plateText = GanjilGenapHelper.formatDisplayPlate(
            plate = viewModel.plate.value,
            hidePlate = viewModel.hidePlate.value
        )
        val lights = viewModel.lightsMode.value
        val isDark = viewModel.isDarkTheme.value
        val lightsOn = lights.isLightsOn(isDark)

        binding.btnCarWheel.text = wheel.displayName
        binding.btnCarPlate.text = plateText
        binding.tvCarLights.text = when (lights) {
            LightsMode.AUTO -> getString(R.string.lights_auto_malam)
            LightsMode.ON -> getString(R.string.lights_on)
            LightsMode.OFF -> getString(R.string.lights_off)
        }

        val colors = currentColors
        val strokePx = resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        if (colors != null) {
            val defaultBg = {
                PaletteThemeManager.pillDrawable(
                    fillColor = colors.elevated,
                    strokeColor = colors.outlineVariant,
                    strokeWidthPx = strokePx
                )
            }
            binding.btnCarWheel.background = defaultBg()
            binding.btnCarWheel.setTextColor(colors.onSurfaceVariant)

            binding.btnCarPlate.background = defaultBg()
            binding.btnCarPlate.setTextColor(colors.onSurface)

            if (lightsOn) {
                binding.btnCarLights.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
                binding.tvCarLights.setTextColor(colors.onPrimaryContainer)
                binding.ivCarLightsIcon.imageTintList = ColorStateList.valueOf(colors.onPrimaryContainer)
            } else {
                binding.btnCarLights.background = defaultBg()
                binding.tvCarLights.setTextColor(colors.onSurfaceVariant)
                binding.ivCarLightsIcon.imageTintList = ColorStateList.valueOf(colors.onSurfaceVariant)
            }
        }
    }

    private fun updateShowcaseState() {
        binding.marchShowcaseView.updateState(
            speedKmh = viewModel.speedState.value.rawSpeedKmh,
            weather = viewModel.weatherState.value.condition,
            wheelStyle = viewModel.wheelStyle.value,
            caliperColor = viewModel.caliperColor.value,
            lightsMode = viewModel.lightsMode.value,
            isDarkTheme = viewModel.isDarkTheme.value,
            weatherAnimEnabled = viewModel.weatherAnimEnabled.value
        )
    }

    private fun updateShowcasePauseState() {
        val shouldPause = !isLifecycleResumed || viewModel.activeOverlay.value != ActiveOverlay.NONE
        binding.marchShowcaseView.setPaused(shouldPause)
        renderSettingsOverlay()
    }

    private fun renderThemePill(mode: ThemeMode, isDark: Boolean) {
        binding.ivThemeIcon.setImageResource(
            if (isDark) R.drawable.ic_theme_moon else R.drawable.ic_theme_sun
        )
        binding.tvThemeLabel.setText(
            when (mode) {
                ThemeMode.LIGHT -> R.string.theme_light
                ThemeMode.DARK -> R.string.theme_dark
                ThemeMode.AUTO -> if (isDark) R.string.theme_auto_dark else R.string.theme_auto_light
            }
        )
    }

    private fun renderSystemStatus(status: SystemStatus) {
        val colors = currentColors
        val gpsDotColor = when {
            status.hasGpsFix || status.hasGpsPermission -> colors?.primary ?: ContextCompat.getColor(this, R.color.md_primary)
            else -> colors?.error ?: ContextCompat.getColor(this, R.color.md_error)
        }
        binding.ivGpsDot.imageTintList = ColorStateList.valueOf(gpsDotColor)

        val locationName = viewModel.weatherState.value.locationName
            .ifBlank { getString(R.string.weather_location_fallback) }
        binding.tvGpsStatus.text = if (status.hasGpsPermission) {
            getString(R.string.status_location_gps_format, locationName)
        } else {
            getString(R.string.speed_gps_permission_needed)
        }
        binding.tvGpsStatus.alpha = if (status.hasGpsPermission) 1f else 0.72f

        binding.pillBtStatus.alpha = if (status.isBluetoothEnabled) 1f else 0.55f
        val btTint = if (status.isBluetoothConnected) {
            colors?.primary ?: ContextCompat.getColor(this, R.color.md_primary)
        } else {
            colors?.onSurfaceVariant ?: ContextCompat.getColor(this, R.color.md_on_surface_variant)
        }
        binding.ivBtIcon.imageTintList = ColorStateList.valueOf(btTint)
        binding.tvBtStatus.text = status.bluetoothDeviceName.ifBlank {
            getString(R.string.status_bt_audio)
        }

        when {
            !status.hasNotificationListenerPermission -> {
                binding.btnPermissionPill.visibility = View.VISIBLE
                binding.btnPermissionPill.setText(R.string.lyrics_permission_cta)
                if (colors != null) {
                    binding.btnPermissionPill.background = PaletteThemeManager.pillDrawable(colors.errorContainer)
                    binding.btnPermissionPill.setTextColor(colors.onErrorContainer)
                }
                binding.btnPermissionPill.setOnClickListener {
                    viewModel.openNotificationListenerSettings()
                }
            }
            !status.hasWriteSettingsPermission -> {
                binding.btnPermissionPill.visibility = View.VISIBLE
                binding.btnPermissionPill.setText(R.string.volume_permission_pill)
                if (colors != null) {
                    binding.btnPermissionPill.background = PaletteThemeManager.pillDrawable(colors.secondaryContainer)
                    binding.btnPermissionPill.setTextColor(colors.onSecondaryContainer)
                }
                binding.btnPermissionPill.setOnClickListener {
                    viewModel.openWriteSettings()
                }
            }
            !status.hasGpsPermission -> {
                binding.btnPermissionPill.visibility = View.VISIBLE
                binding.btnPermissionPill.setText(R.string.speed_gps_permission_needed)
                if (colors != null) {
                    binding.btnPermissionPill.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
                    binding.btnPermissionPill.setTextColor(colors.onPrimaryContainer)
                }
                binding.btnPermissionPill.setOnClickListener {
                    requestGpsPermission()
                }
            }
            else -> {
                binding.btnPermissionPill.visibility = View.GONE
            }
        }
    }

    private fun renderSpeed(speed: SpeedState) {
        binding.speedometerView.setSpeed(speed.rawSpeedKmh)
        binding.tvSpeedValue.text = speed.speedKmh.toString()

        val isMoving = speed.speedKmh > 0
        binding.tvSpeedGpsText.setText(
            if (isMoving) R.string.gps_chip_moving else R.string.gps_chip_idle
        )

        val colors = currentColors
        if (colors != null) {
            binding.ivSpeedGpsDot.imageTintList = ColorStateList.valueOf(
                if (speed.hasGpsFix || isMoving) colors.primary else colors.onSurfaceDim
            )
            if (isMoving) {
                binding.gpsChip.background = PaletteThemeManager.pillDrawable(colors.primaryContainer)
                binding.tvSpeedGpsText.setTextColor(colors.onPrimaryContainer)
            } else {
                binding.gpsChip.background = PaletteThemeManager.pillDrawable(colors.containerHigh)
                binding.tvSpeedGpsText.setTextColor(colors.onSurfaceVariant)
            }
        }
    }

    private fun renderWeather(weather: WeatherState) {
        binding.ivWeatherIcon.setImageResource(weatherIconRes(weather.condition))
        binding.tvWeatherTemp.text = "${weather.temperatureC}°"
        binding.tvWeatherCondition.text = weather.conditionLabel.ifBlank {
            getString(R.string.weather_sunny)
        }
        binding.tvWetRoadBadge.visibility = if (weather.isWetRoad) View.VISIBLE else View.GONE

        val location = weather.locationName.ifBlank { getString(R.string.weather_location_fallback) }
        binding.tvWeatherDetail.text = "$location · ${
            getString(
                R.string.weather_meta_compact_format,
                weather.humidityPercent,
                weather.precipitationProbability
            )
        }"

        val shortWeatherLabel = when (weather.condition) {
            WeatherCondition.SUNNY -> getString(R.string.top_weather_sunny_short)
            WeatherCondition.CLOUDY -> getString(R.string.top_weather_cloudy_short)
            WeatherCondition.RAIN -> getString(R.string.top_weather_rain_short)
        }
        binding.tvTopWeather.text = getString(
            R.string.top_weather_pill_format,
            weather.temperatureC,
            shortWeatherLabel
        )
        if (viewModel.systemStatus.value.hasGpsPermission) {
            binding.tvGpsStatus.text = getString(R.string.status_location_gps_format, location)
        }

        bindForecastSlot(
            slot = weather.forecast.getOrNull(0),
            icon = binding.ivForecastIcon1,
            label = binding.tvForecastLabel1,
            value = binding.tvForecastValue1,
            fallbackLabel = getString(R.string.weather_slot_1h)
        )
        bindForecastSlot(
            slot = weather.forecast.getOrNull(1),
            icon = binding.ivForecastIcon2,
            label = binding.tvForecastLabel2,
            value = binding.tvForecastValue2,
            fallbackLabel = getString(R.string.weather_slot_3h)
        )
        bindForecastSlot(
            slot = weather.forecast.getOrNull(2),
            icon = binding.ivForecastIcon3,
            label = binding.tvForecastLabel3,
            value = binding.tvForecastValue3,
            fallbackLabel = getString(R.string.weather_slot_5h)
        )
    }

    private fun bindForecastSlot(
        slot: ForecastSlot?,
        icon: ImageView,
        label: TextView,
        value: TextView,
        fallbackLabel: String
    ) {
        if (slot == null) {
            label.text = fallbackLabel
            value.text = "--"
            icon.setImageResource(R.drawable.ic_weather_cloudy)
            return
        }
        label.text = slot.label
        value.text = "${slot.temperatureC}°"
        icon.setImageResource(weatherIconRes(slot.condition))
    }

    private fun renderMedia(media: MediaState) {
        val hasTitle = media.hasActiveSession && media.title.isNotBlank()
        binding.tvTrackTitle.text = if (hasTitle) {
            media.title
        } else {
            getString(R.string.bitchord_idle_title)
        }

        val subtitle = buildString {
            if (media.artist.isNotBlank()) append(media.artist)
            if (media.album.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(media.album)
            }
        }
        binding.tvTrackArtist.text = subtitle.ifBlank {
            getString(R.string.bitchord_idle_artist)
        }

        binding.btnMediaPlayPause.setImageResource(
            if (media.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
        )

        val bitmap = media.albumArt?.takeUnless { it.isRecycled }
        val trackKey = "${media.packageName}|${media.title}|${media.artist}|${media.album}|${media.durationMs}"
        val hasArt = bitmap != null
        if (trackKey != lastArtTrackKey || hasArt != lastHasArt) {
            lastArtTrackKey = trackKey
            lastHasArt = hasArt
            if (bitmap != null) {
                binding.ivAlbumArt.setPadding(0, 0, 0, 0)
                binding.ivAlbumArt.imageTintList = null
                binding.ivAlbumArt.scaleType = ImageView.ScaleType.CENTER_CROP
                binding.ivAlbumArt.setImageBitmap(bitmap)
            } else {
                val pad = dpToPx(16)
                binding.ivAlbumArt.setPadding(pad, pad, pad, pad)
                binding.ivAlbumArt.scaleType = ImageView.ScaleType.FIT_CENTER
                binding.ivAlbumArt.setImageResource(R.drawable.ic_music_note)
                val colors = currentColors
                if (colors != null) {
                    val artRadiusPx = resources.getDimension(R.dimen.album_art_radius)
                    binding.ivAlbumArt.background = PaletteThemeManager.roundedDrawable(colors.secondaryContainer, artRadiusPx)
                    binding.ivAlbumArt.imageTintList = ColorStateList.valueOf(colors.onSecondaryContainer)
                }
            }
        }

        if (!isSeekingMedia) {
            updateScrubber(media.positionMs, media.durationMs)
        }
    }

    private fun renderInlineLyrics(lyrics: LyricsState) {
        binding.tvLyricsSourceBadge.setText(R.string.bitchord_badge_mediasession)
        binding.tvInlineLyricsHead.setText(R.string.lyrics_head_synced)

        if (lyrics.lines.isEmpty()) {
            inlineLyricsAdapter.submitLyrics(emptyList(), -1)
            lastInlineLyricsKey = ""
            lastInlineActiveIndex = -1
            binding.rvInlineLyrics.visibility = View.INVISIBLE
            binding.tvInlineLyricsEmpty.visibility = View.VISIBLE
            binding.tvInlineLyricsEmpty.text = when {
                lyrics.isLoading -> getString(R.string.lyrics_loading)
                !lyrics.errorMessage.isNullOrBlank() -> lyrics.errorMessage
                viewModel.mediaState.value.hasActiveSession -> getString(R.string.lyrics_not_found)
                else -> getString(R.string.lyrics_empty_hint)
            }
        } else {
            binding.rvInlineLyrics.visibility = View.VISIBLE
            binding.tvInlineLyricsEmpty.visibility = View.GONE

            val trackChanged = lyrics.trackKey != lastInlineLyricsKey
            if (trackChanged) {
                lastInlineLyricsKey = lyrics.trackKey
                lastInlineActiveIndex = -1
                inlineLyricsAdapter.submitLyrics(lyrics.lines, lyrics.activeLineIndex)
            } else {
                inlineLyricsAdapter.setActiveLine(lyrics.activeLineIndex)
            }

            if (lyrics.activeLineIndex >= 0 && lyrics.activeLineIndex != lastInlineActiveIndex) {
                val animateScroll = !trackChanged && lastInlineActiveIndex >= 0
                lastInlineActiveIndex = lyrics.activeLineIndex
                binding.rvInlineLyrics.post {
                    CenterSmoothScroller.scrollToCenter(
                        recyclerView = binding.rvInlineLyrics,
                        position = lyrics.activeLineIndex,
                        animate = animateScroll
                    )
                }
            }
        }

        if (!isSeekingMedia) {
            val media = viewModel.mediaState.value
            val pos = if (lyrics.positionMs > 0L) lyrics.positionMs else media.positionMs
            updateScrubber(pos, media.durationMs)
        }
    }

    private fun updateScrubber(positionMs: Long, durationMs: Long) {
        binding.tvMediaElapsed.text = formatDuration(positionMs)
        binding.tvMediaDuration.text = formatDuration(durationMs)
        val progress = if (durationMs > 0L) {
            ((positionMs.toFloat() / durationMs.toFloat()) * SCRUBBER_MAX)
                .toInt()
                .coerceIn(0, SCRUBBER_MAX)
        } else {
            0
        }
        binding.sbMediaProgress.progress = progress
    }

    private fun renderVolume(volume: VolumeState) {
        binding.tvVolumePercent.text = "${volume.percentage}%"
        binding.volumeRailView.setVolume(volume.percentage, volume.isMuted)
        updateVolumePercentStyle(isMuted = volume.isMuted, isDragging = isDraggingVolume)

        val colors = currentColors
        val strokePx = resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        if (colors != null) {
            styleVolumeStepButtons(colors, isMuted = volume.isMuted)
            if (volume.isMuted) {
                binding.btnVolumeMute.background = PaletteThemeManager.circleDrawable(colors.errorContainer)
                binding.btnVolumeMute.setImageResource(R.drawable.ic_volume_mute)
                binding.btnVolumeMute.imageTintList = ColorStateList.valueOf(colors.onErrorContainer)
            } else {
                binding.btnVolumeMute.background = PaletteThemeManager.circleDrawable(
                    fillColor = colors.elevated,
                    strokeColor = colors.outlineVariant,
                    strokeWidthPx = strokePx
                )
                binding.btnVolumeMute.setImageResource(R.drawable.ic_volume_up)
                binding.btnVolumeMute.imageTintList = ColorStateList.valueOf(colors.onSurfaceVariant)
            }
            return
        }

        val stepTextColor = ContextCompat.getColor(
            this,
            if (volume.isMuted) R.color.md_on_surface_variant else R.color.md_on_surface
        )
        binding.btnVolumeDown.setBackgroundResource(R.drawable.bg_circle_elevated_outline)
        binding.btnVolumeDown.setTextColor(stepTextColor)
        binding.btnVolumeUp.setBackgroundResource(R.drawable.bg_circle_elevated_outline)
        binding.btnVolumeUp.setTextColor(stepTextColor)

        if (volume.isMuted) {
            binding.btnVolumeMute.setBackgroundResource(R.drawable.bg_pill_error_container)
            binding.btnVolumeMute.setImageResource(R.drawable.ic_volume_mute)
            binding.btnVolumeMute.imageTintList = ContextCompat.getColorStateList(
                this,
                R.color.md_on_error_container
            )
        } else {
            binding.btnVolumeMute.setBackgroundResource(R.drawable.bg_circle_elevated_outline)
            binding.btnVolumeMute.setImageResource(R.drawable.ic_volume_up)
            binding.btnVolumeMute.imageTintList = ContextCompat.getColorStateList(
                this,
                R.color.md_on_surface_variant
            )
        }
    }

    private fun styleVolumeStepButtons(colors: PaletteColors, isMuted: Boolean) {
        val strokePx = resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        val stepTextColor = if (isMuted) colors.onSurfaceVariant else colors.onSurface
        val circleBg = {
            PaletteThemeManager.circleDrawable(
                fillColor = colors.elevated,
                strokeColor = colors.outlineVariant,
                strokeWidthPx = strokePx
            )
        }
        binding.btnVolumeDown.background = circleBg()
        binding.btnVolumeDown.setTextColor(stepTextColor)
        binding.btnVolumeUp.background = circleBg()
        binding.btnVolumeUp.setTextColor(stepTextColor)
    }

    private fun updateVolumePercentStyle(isMuted: Boolean, isDragging: Boolean) {
        val colors = currentColors
        val strokePx = resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        if (colors != null) {
            val textColor = when {
                isDragging -> colors.primary
                isMuted -> colors.error
                else -> colors.onSurface
            }
            val strokeColor = when {
                isDragging -> colors.primary
                isMuted -> colors.error
                else -> colors.outlineVariant
            }
            binding.tvVolumePercent.setTextColor(textColor)
            binding.tvVolumePercent.background = PaletteThemeManager.pillDrawable(
                fillColor = colors.elevated,
                strokeColor = strokeColor,
                strokeWidthPx = strokePx
            )
        } else {
            val textColorRes = when {
                isDragging -> R.color.md_primary
                isMuted -> R.color.md_error
                else -> R.color.md_on_surface
            }
            binding.tvVolumePercent.setTextColor(ContextCompat.getColor(this, textColorRes))
            binding.tvVolumePercent.setBackgroundResource(R.drawable.bg_pill_elevated_outline)
        }
    }

    private fun renderActiveOverlay(overlay: ActiveOverlay) {
        dockController.updateActiveOverlay(overlay)
        currentColors?.let { styleSettingsTopButton(it, overlay == ActiveOverlay.SETTINGS) }

        when (overlay) {
            ActiveOverlay.NONE -> {
                lyricsOverlayController.hide()
                allAppsOverlayController.hide()
                settingsOverlayController.hide()
            }
            ActiveOverlay.LYRICS -> {
                allAppsOverlayController.hide()
                settingsOverlayController.hide()
                lyricsOverlayController.show()
            }
            ActiveOverlay.APPS -> {
                lyricsOverlayController.hide()
                settingsOverlayController.hide()
                allAppsOverlayController.show()
            }
            ActiveOverlay.SETTINGS -> {
                lyricsOverlayController.hide()
                allAppsOverlayController.hide()
                settingsOverlayController.show()
            }
        }
        updateShowcasePauseState()
    }

    private fun renderSettingsOverlay() {
        val colors = currentColors ?: return
        if (!::settingsOverlayController.isInitialized) return
        settingsOverlayController.render(
            state = viewModel.settingsState.value,
            isWeatherAnimRunning = binding.marchShowcaseView.isAnimRunning(),
            systemStatus = viewModel.systemStatus.value,
            colors = colors
        )
    }

    private fun showNavChooserDialog() {
        NavChooserDialog(
            context = this,
            currentDefault = viewModel.defaultNavApp.value,
            onSelectTarget = { target ->
                viewModel.setDefaultNavApp(target)
                if (!viewModel.launchNavigation(target)) {
                    Toast.makeText(this, R.string.nav_not_installed, Toast.LENGTH_SHORT).show()
                }
            },
            onSelectMapsLite = {
                if (!viewModel.launchApp(MAPS_LITE_PACKAGE)) {
                    Toast.makeText(this, R.string.nav_not_installed, Toast.LENGTH_SHORT).show()
                }
            }
        ).show()
    }

    private fun applyNightMode(mode: ThemeMode) {
        val targetNight = if (viewModel.isNightMode(mode)) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        if (AppCompatDelegate.getDefaultNightMode() != targetNight) {
            AppCompatDelegate.setDefaultNightMode(targetNight)
        }
    }

    private fun createFadingHairline(color: Int, vertical: Boolean): GradientDrawable {
        return GradientDrawable(
            if (vertical) GradientDrawable.Orientation.TOP_BOTTOM else GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.TRANSPARENT, color, color, Color.TRANSPARENT)
        )
    }

    private fun registerTimeReceiver() {
        if (timeReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        registerReceiver(timeTickReceiver, filter)
        timeReceiverRegistered = true
    }

    private fun unregisterTimeReceiver() {
        if (!timeReceiverRegistered) return
        runCatching { unregisterReceiver(timeTickReceiver) }
        timeReceiverRegistered = false
    }

    private fun requestGpsIfFirstLaunch() {
        if (hasPromptedGpsThisSession) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            hasPromptedGpsThisSession = true
            requestGpsPermission()
        } else {
            viewModel.startGps()
        }
    }

    private fun requestGpsPermission() {
        locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun canWriteSettings(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(this)
    }

    private fun promptWriteSettingsToast(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastWriteSettingsToastAtMs < WRITE_SETTINGS_TOAST_INTERVAL_MS) {
            return
        }
        lastWriteSettingsToastAtMs = now
        Toast.makeText(this, R.string.volume_permission_needed, Toast.LENGTH_SHORT).show()
    }

    private fun weatherIconRes(condition: WeatherCondition): Int {
        return when (condition) {
            WeatherCondition.SUNNY -> R.drawable.ic_weather_sunny
            WeatherCondition.CLOUDY -> R.drawable.ic_weather_cloudy
            WeatherCondition.RAIN -> R.drawable.ic_weather_rain
        }
    }

    private fun formatDuration(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        return String.format(activeLocale(), "%d:%02d", minutes, seconds)
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    companion object {
        private const val VOLUME_STEP_PERCENT = 5
        private const val WRITE_SETTINGS_TOAST_INTERVAL_MS = 2500L
        private const val SCRUBBER_MAX = 1000
        private const val MAPS_LITE_PACKAGE = "com.google.android.apps.mapslite"

        // AC8257 SWC / panel keycodes from hu/keymaps.xml
        private const val KEYCODE_HCN_LAUNCHER_APPS = 142
        private const val KEYCODE_HCN_STEP_FORWARD = 193
        private const val KEYCODE_HCN_STEP_BACKWARD = 194
        private const val KEYCODE_HCN_MUSIC = 209
    }
}
