package com.avante.launcher.ui

import android.app.Application
import android.graphics.drawable.Drawable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.avante.launcher.data.LauncherContainer
import com.avante.launcher.data.model.AppInfo
import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.CaliperColor
import com.avante.launcher.data.model.GanjilGenapStatus
import com.avante.launcher.data.model.GreetStyle
import com.avante.launcher.data.model.GreetingInfo
import com.avante.launcher.data.model.HandMode
import com.avante.launcher.data.model.LightsMode
import com.avante.launcher.data.model.LyricLine
import com.avante.launcher.data.model.LyricSize
import com.avante.launcher.data.model.LyricSourceMode
import com.avante.launcher.data.model.LyricsState
import com.avante.launcher.data.model.MediaState
import com.avante.launcher.data.model.NavAppTarget
import com.avante.launcher.data.model.PastelPalette
import com.avante.launcher.data.model.SpeedState
import com.avante.launcher.data.model.SystemStatus
import com.avante.launcher.data.model.ThemeMode
import com.avante.launcher.data.model.VolumeState
import com.avante.launcher.data.model.WeatherState
import com.avante.launcher.data.model.WheelStyle
import com.avante.launcher.ui.settings.SettingsState
import com.avante.launcher.ui.theme.PaletteColors
import com.avante.launcher.ui.theme.PaletteThemeManager
import com.avante.launcher.util.GanjilGenapHelper
import com.avante.launcher.util.GreetingHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class ActiveOverlay {
    NONE,
    LYRICS,
    APPS,
    SETTINGS
}

/**
 * Shared launcher ViewModel bridging [LauncherContainer] repositories/helpers
 * with the 3-row Home screen, RHD/LHD volume rail, floating dock, and overlays.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = LauncherContainer.getInstance(application)

    val mediaState: StateFlow<MediaState> = container.mediaController.mediaState
    val lyricsState: StateFlow<LyricsState> = container.lyricsRepository.lyricsState
    val speedState: StateFlow<SpeedState> = container.gpsSpeedRepository.speedState
    val weatherState: StateFlow<WeatherState> = container.weatherRepository.weatherState
    val volumeState: StateFlow<VolumeState> = container.audioVolumeHelper.volumeState
    val systemStatus: StateFlow<SystemStatus> = container.systemStatusHelper.systemStatus
    val allApps: StateFlow<List<AppInfo>> = container.appsRepository.allApps
    val pinnedApps: StateFlow<List<AppInfo>> = container.appsRepository.pinnedApps
    val themeMode: StateFlow<ThemeMode> = container.prefs.themeMode
    val defaultNavApp: StateFlow<NavAppTarget> = container.prefs.defaultNavApp

    val palette: StateFlow<PastelPalette> = container.prefs.palette
    val nickname: StateFlow<String> = container.prefs.nickname
    val greetStyle: StateFlow<GreetStyle> = container.prefs.greetStyle
    val plate: StateFlow<String> = container.prefs.plate
    val hidePlate: StateFlow<Boolean> = container.prefs.hidePlate
    val wheelStyle: StateFlow<WheelStyle> = container.prefs.wheelStyle
    val caliperColor: StateFlow<CaliperColor> = container.prefs.caliperColor
    val lightsMode: StateFlow<LightsMode> = container.prefs.lightsMode
    val handMode: StateFlow<HandMode> = container.prefs.handMode
    val lyricSize: StateFlow<LyricSize> = container.prefs.lyricSize
    val appLanguage: StateFlow<AppLanguage> = container.prefs.appLanguage
    val lyricSourceMode: StateFlow<LyricSourceMode> = container.lyricsRepository.lyricSourceMode
    val weatherAnimEnabled: StateFlow<Boolean> = container.prefs.weatherAnimEnabled

    private val _currentHour = MutableStateFlow(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    val isDarkTheme: StateFlow<Boolean> = combine(themeMode, _currentHour) { mode, hour ->
        mode.isDarkAt(hour)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = isNightMode()
    )

    val paletteColors: StateFlow<PaletteColors> = combine(palette, isDarkTheme) { pal, dark ->
        PaletteThemeManager.resolve(getApplication(), pal, dark)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PaletteThemeManager.resolve(getApplication(), palette.value, isNightMode())
    )

    private val appearancePrefsFlow = combine(
        themeMode,
        palette,
        nickname,
        greetStyle
    ) { mode, pal, nick, greet ->
        AppearancePrefs(mode, pal, nick, greet)
    }

    private val vehiclePrefsFlow = combine(
        plate,
        hidePlate,
        wheelStyle,
        caliperColor,
        lightsMode
    ) { plt, hide, wheel, caliper, lights ->
        VehiclePrefs(plt, hide, wheel, caliper, lights)
    }

    private val systemPrefsFlow = combine(
        handMode,
        lyricSize,
        appLanguage,
        lyricSourceMode,
        weatherAnimEnabled
    ) { hand, size, lang, src, anim ->
        SystemPrefs(hand, size, lang, src, anim)
    }

    val settingsState: StateFlow<SettingsState> = combine(
        appearancePrefsFlow,
        vehiclePrefsFlow,
        systemPrefsFlow
    ) { appearance, vehicle, system ->
        SettingsState(
            themeMode = appearance.themeMode,
            palette = appearance.palette,
            nickname = appearance.nickname,
            greetStyle = appearance.greetStyle,
            plate = vehicle.plate,
            hidePlate = vehicle.hidePlate,
            wheelStyle = vehicle.wheelStyle,
            caliperColor = vehicle.caliperColor,
            lightsMode = vehicle.lightsMode,
            handMode = system.handMode,
            lyricSize = system.lyricSize,
            appLanguage = system.appLanguage,
            lyricSourceMode = system.lyricSourceMode,
            weatherAnimEnabled = system.weatherAnimEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SettingsState()
    )

    private val _activeOverlay = MutableStateFlow(ActiveOverlay.NONE)
    val activeOverlay: StateFlow<ActiveOverlay> = _activeOverlay.asStateFlow()

    fun setOverlay(overlay: ActiveOverlay) {
        _activeOverlay.value = overlay
    }

    fun toggleOverlay(overlay: ActiveOverlay) {
        _activeOverlay.value = if (_activeOverlay.value == overlay) ActiveOverlay.NONE else overlay
    }

    fun closeOverlays(): Boolean {
        val wasOpen = _activeOverlay.value != ActiveOverlay.NONE
        _activeOverlay.value = ActiveOverlay.NONE
        return wasOpen
    }

    fun refreshClockTick() {
        _currentHour.value = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    }

    /**
     * Resolves whether dark mode should be active (`AUTO` dark window `18:00–04:59`).
     */
    fun isNightMode(
        mode: ThemeMode = themeMode.value,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Boolean = mode.isDarkAt(hourOfDay)

    fun setThemeMode(mode: ThemeMode) {
        container.prefs.setThemeMode(mode)
        container.brightnessHelper.applyDayNightBrightness(isNightMode(mode))
    }

    fun cycleThemeMode(): ThemeMode {
        val next = when (themeMode.value) {
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.AUTO
            ThemeMode.AUTO -> ThemeMode.LIGHT
        }
        setThemeMode(next)
        return next
    }

    // Personalization, Vehicle & Ergonomics Settings
    fun setPalette(palette: PastelPalette) = container.prefs.setPalette(palette)
    fun setNickname(nickname: String) = container.prefs.setNickname(nickname)
    fun setGreetStyle(style: GreetStyle) = container.prefs.setGreetStyle(style)
    fun setPlate(plate: String) = container.prefs.setPlate(plate)
    fun setHidePlate(hide: Boolean) = container.prefs.setHidePlate(hide)

    fun toggleHidePlate(): Boolean {
        val next = !hidePlate.value
        container.prefs.setHidePlate(next)
        return next
    }

    fun setWheelStyle(style: WheelStyle) = container.prefs.setWheelStyle(style)

    fun cycleWheelStyle(): WheelStyle {
        val next = when (wheelStyle.value) {
            WheelStyle.TE37 -> WheelStyle.RPF1
            WheelStyle.RPF1 -> WheelStyle.WORK
            WheelStyle.WORK -> WheelStyle.TE37
        }
        container.prefs.setWheelStyle(next)
        return next
    }

    fun setCaliperColor(color: CaliperColor) = container.prefs.setCaliperColor(color)
    fun setLightsMode(mode: LightsMode) = container.prefs.setLightsMode(mode)

    fun cycleLightsMode(): LightsMode {
        val next = when (lightsMode.value) {
            LightsMode.AUTO -> LightsMode.ON
            LightsMode.ON -> LightsMode.OFF
            LightsMode.OFF -> LightsMode.AUTO
        }
        container.prefs.setLightsMode(next)
        return next
    }

    fun setHandMode(mode: HandMode) = container.prefs.setHandMode(mode)
    fun setLyricSize(size: LyricSize) = container.prefs.setLyricSize(size)
    fun setAppLanguage(language: AppLanguage) = container.prefs.setAppLanguage(language)
    fun setLyricSourceMode(mode: LyricSourceMode) = container.lyricsRepository.setLyricSourceMode(mode)
    fun setWeatherAnimEnabled(enabled: Boolean) = container.prefs.setWeatherAnimEnabled(enabled)

    fun resetSettingsToDefaults() {
        container.prefs.resetToDefaults()
        container.brightnessHelper.applyDayNightBrightness(isNightMode())
    }

    fun computeGreeting(calendar: Calendar = Calendar.getInstance()): GreetingInfo {
        return GreetingHelper.compute(
            nickname = nickname.value,
            style = greetStyle.value,
            calendar = calendar,
            language = appLanguage.value
        )
    }

    fun evaluateGanjilGenap(calendar: Calendar = Calendar.getInstance()): GanjilGenapStatus {
        return GanjilGenapHelper.evaluate(
            plate = plate.value,
            calendar = calendar,
            hidePlate = hidePlate.value,
            language = appLanguage.value
        )
    }

    // Media & Lyrics
    fun playPause() = container.mediaController.playPause()
    fun nextTrack() = container.mediaController.next()
    fun previousTrack() = container.mediaController.previous()
    fun seekTo(positionMs: Long) = container.mediaController.seekTo(positionMs)
    fun openBitChord(): Boolean = container.mediaController.openBitChord()
    fun refreshMediaSessions() = container.mediaController.refreshSessions()
    fun seekToLyric(line: LyricLine) = container.lyricsRepository.seekToLine(line)
    fun refreshLyrics() = container.lyricsRepository.refreshCurrentTrack()

    // GPS Speedometer
    fun startGps() = container.gpsSpeedRepository.startListening()
    fun refreshGpsPermission() = container.gpsSpeedRepository.refreshPermissionAndStart()
    fun resetTrip() = container.gpsSpeedRepository.resetTrip()
    fun setSpeedDemoMode(enabled: Boolean) = container.gpsSpeedRepository.setDemoMode(enabled)

    // Weather
    fun refreshWeather() = container.weatherRepository.refreshWeather(force = true)

    // HCN Amplifier Volume (hcnhw/audio_amp_percentage + 3-layer zero-leak mute)
    fun setVolume(percentage: Int): Boolean = container.audioVolumeHelper.setVolume(percentage)
    fun adjustVolume(delta: Int): Boolean = container.audioVolumeHelper.adjustVolume(delta)
    fun toggleMute(): Boolean = container.audioVolumeHelper.toggleMute()
    fun refreshVolume() = container.audioVolumeHelper.refreshState()
    fun showSystemVolumeUi() = container.audioVolumeHelper.showSystemVolumeUi()

    // Apps, Navigation & Rear Camera
    fun togglePinApp(packageName: String) {
        viewModelScope.launch {
            container.appsRepository.togglePin(packageName)
        }
    }

    fun refreshApps() {
        viewModelScope.launch {
            container.appsRepository.refreshApps()
        }
    }

    fun launchApp(packageName: String): Boolean = container.appsRepository.launchApp(packageName)

    fun launchNavigation(target: NavAppTarget? = null): Boolean =
        container.appsRepository.launchNavigation(target)

    fun setDefaultNavApp(target: NavAppTarget) = container.prefs.setDefaultNavApp(target)

    fun launchRearCamera(): Boolean = container.appsRepository.launchRearCamera()

    fun getAppIcon(packageName: String): Drawable? = container.appsRepository.getAppIcon(packageName)

    // System Status & Permissions
    fun refreshSystemStatus() = container.systemStatusHelper.refreshStatus()
    fun openNotificationListenerSettings() = container.systemStatusHelper.openNotificationListenerSettings()
    fun openWriteSettings() = container.systemStatusHelper.openWriteSettings()

    private data class AppearancePrefs(
        val themeMode: ThemeMode,
        val palette: PastelPalette,
        val nickname: String,
        val greetStyle: GreetStyle
    )

    private data class VehiclePrefs(
        val plate: String,
        val hidePlate: Boolean,
        val wheelStyle: WheelStyle,
        val caliperColor: CaliperColor,
        val lightsMode: LightsMode
    )

    private data class SystemPrefs(
        val handMode: HandMode,
        val lyricSize: LyricSize,
        val appLanguage: AppLanguage,
        val lyricSourceMode: LyricSourceMode,
        val weatherAnimEnabled: Boolean
    )
}
