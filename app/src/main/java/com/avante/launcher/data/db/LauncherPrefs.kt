package com.avante.launcher.data.db

import android.content.Context
import android.content.SharedPreferences
import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.CaliperColor
import com.avante.launcher.data.model.GreetStyle
import com.avante.launcher.data.model.HandMode
import com.avante.launcher.data.model.LightsMode
import com.avante.launcher.data.model.LyricSize
import com.avante.launcher.data.model.LyricSourceMode
import com.avante.launcher.data.model.NavAppTarget
import com.avante.launcher.data.model.PastelPalette
import com.avante.launcher.data.model.ThemeMode
import com.avante.launcher.data.model.WheelStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Thread-safe SharedPreferences wrapper for launcher settings and lightweight telemetry state.
 */
class LauncherPrefs(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(readEnum(KEY_THEME_MODE, ThemeMode.AUTO))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _defaultNavApp = MutableStateFlow(readEnum(KEY_DEFAULT_NAV_APP, NavAppTarget.GMAPS))
    val defaultNavApp: StateFlow<NavAppTarget> = _defaultNavApp.asStateFlow()

    private val _useKmh = MutableStateFlow(prefs.getBoolean(KEY_USE_KMH, true))
    val useKmh: StateFlow<Boolean> = _useKmh.asStateFlow()

    private val _useCelsius = MutableStateFlow(prefs.getBoolean(KEY_USE_CELSIUS, true))
    val useCelsius: StateFlow<Boolean> = _useCelsius.asStateFlow()

    private val _palette = MutableStateFlow(readEnum(KEY_PALETTE, PastelPalette.SAGE_MINT))
    val palette: StateFlow<PastelPalette> = _palette.asStateFlow()

    private val _nickname = MutableStateFlow(readString(KEY_NICKNAME, DEFAULT_NICKNAME))
    val nickname: StateFlow<String> = _nickname.asStateFlow()

    private val _greetStyle = MutableStateFlow(readEnum(KEY_GREET_STYLE, GreetStyle.WARM))
    val greetStyle: StateFlow<GreetStyle> = _greetStyle.asStateFlow()

    private val _plate = MutableStateFlow(readString(KEY_PLATE, DEFAULT_PLATE))
    val plate: StateFlow<String> = _plate.asStateFlow()

    private val _hidePlate = MutableStateFlow(prefs.getBoolean(KEY_HIDE_PLATE, false))
    val hidePlate: StateFlow<Boolean> = _hidePlate.asStateFlow()

    private val _wheelStyle = MutableStateFlow(readEnum(KEY_WHEEL_STYLE, WheelStyle.TE37))
    val wheelStyle: StateFlow<WheelStyle> = _wheelStyle.asStateFlow()

    private val _caliperColor = MutableStateFlow(readEnum(KEY_CALIPER_COLOR, CaliperColor.RED))
    val caliperColor: StateFlow<CaliperColor> = _caliperColor.asStateFlow()

    private val _lightsMode = MutableStateFlow(readEnum(KEY_LIGHTS_MODE, LightsMode.AUTO))
    val lightsMode: StateFlow<LightsMode> = _lightsMode.asStateFlow()

    private val _handMode = MutableStateFlow(readEnum(KEY_HAND_MODE, HandMode.RHD))
    val handMode: StateFlow<HandMode> = _handMode.asStateFlow()

    private val _lyricSize = MutableStateFlow(readEnum(KEY_LYRIC_SIZE, LyricSize.NORMAL))
    val lyricSize: StateFlow<LyricSize> = _lyricSize.asStateFlow()

    private val _lyricSourceMode = MutableStateFlow(
        readEnum(KEY_LYRIC_SOURCE_MODE, LyricSourceMode.MEDIASESSION)
    )
    val lyricSourceMode: StateFlow<LyricSourceMode> = _lyricSourceMode.asStateFlow()

    private val _weatherAnimEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_WEATHER_ANIM_ENABLED, true)
    )
    val weatherAnimEnabled: StateFlow<Boolean> = _weatherAnimEnabled.asStateFlow()

    private val _appLanguage = MutableStateFlow(
        readEnum(KEY_APP_LANGUAGE, AppLanguage.INDONESIAN)
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    fun setThemeMode(mode: ThemeMode) = writeEnum(KEY_THEME_MODE, mode, _themeMode)

    fun setDefaultNavApp(target: NavAppTarget) = writeEnum(KEY_DEFAULT_NAV_APP, target, _defaultNavApp)

    fun setUseKmh(useKmh: Boolean) = writeBoolean(KEY_USE_KMH, useKmh, _useKmh)

    fun setUseCelsius(useCelsius: Boolean) = writeBoolean(KEY_USE_CELSIUS, useCelsius, _useCelsius)

    fun setPalette(palette: PastelPalette) = writeEnum(KEY_PALETTE, palette, _palette)

    fun setNickname(nickname: String) = writeString(KEY_NICKNAME, nickname, _nickname)

    fun setGreetStyle(style: GreetStyle) = writeEnum(KEY_GREET_STYLE, style, _greetStyle)

    fun setPlate(plate: String) = writeString(KEY_PLATE, plate, _plate)

    fun setHidePlate(hide: Boolean) = writeBoolean(KEY_HIDE_PLATE, hide, _hidePlate)

    fun setWheelStyle(style: WheelStyle) = writeEnum(KEY_WHEEL_STYLE, style, _wheelStyle)

    fun setCaliperColor(color: CaliperColor) = writeEnum(KEY_CALIPER_COLOR, color, _caliperColor)

    fun setLightsMode(mode: LightsMode) = writeEnum(KEY_LIGHTS_MODE, mode, _lightsMode)

    fun setHandMode(mode: HandMode) = writeEnum(KEY_HAND_MODE, mode, _handMode)

    fun setLyricSize(size: LyricSize) = writeEnum(KEY_LYRIC_SIZE, size, _lyricSize)

    fun setLyricSourceMode(mode: LyricSourceMode) =
        writeEnum(KEY_LYRIC_SOURCE_MODE, mode, _lyricSourceMode)

    fun setWeatherAnimEnabled(enabled: Boolean) =
        writeBoolean(KEY_WEATHER_ANIM_ENABLED, enabled, _weatherAnimEnabled)

    fun setAppLanguage(language: AppLanguage) =
        writeEnum(KEY_APP_LANGUAGE, language, _appLanguage)

    /**
     * Restores all user-configurable launcher preferences to their factory defaults
     * while preserving internal GPS/pinning telemetry state.
     */
    fun resetToDefaults() {
        prefs.edit()
            .putString(KEY_THEME_MODE, ThemeMode.AUTO.name)
            .putString(KEY_DEFAULT_NAV_APP, NavAppTarget.GMAPS.name)
            .putBoolean(KEY_USE_KMH, true)
            .putBoolean(KEY_USE_CELSIUS, true)
            .putString(KEY_PALETTE, PastelPalette.SAGE_MINT.name)
            .putString(KEY_NICKNAME, DEFAULT_NICKNAME)
            .putString(KEY_GREET_STYLE, GreetStyle.WARM.name)
            .putString(KEY_PLATE, DEFAULT_PLATE)
            .putBoolean(KEY_HIDE_PLATE, false)
            .putString(KEY_WHEEL_STYLE, WheelStyle.TE37.name)
            .putString(KEY_CALIPER_COLOR, CaliperColor.RED.name)
            .putString(KEY_LIGHTS_MODE, LightsMode.AUTO.name)
            .putString(KEY_HAND_MODE, HandMode.RHD.name)
            .putString(KEY_LYRIC_SIZE, LyricSize.NORMAL.name)
            .putString(KEY_LYRIC_SOURCE_MODE, LyricSourceMode.MEDIASESSION.name)
            .putBoolean(KEY_WEATHER_ANIM_ENABLED, true)
            .putString(KEY_APP_LANGUAGE, AppLanguage.INDONESIAN.name)
            .apply()

        _themeMode.value = ThemeMode.AUTO
        _defaultNavApp.value = NavAppTarget.GMAPS
        _useKmh.value = true
        _useCelsius.value = true
        _palette.value = PastelPalette.SAGE_MINT
        _nickname.value = DEFAULT_NICKNAME
        _greetStyle.value = GreetStyle.WARM
        _plate.value = DEFAULT_PLATE
        _hidePlate.value = false
        _wheelStyle.value = WheelStyle.TE37
        _caliperColor.value = CaliperColor.RED
        _lightsMode.value = LightsMode.AUTO
        _handMode.value = HandMode.RHD
        _lyricSize.value = LyricSize.NORMAL
        _lyricSourceMode.value = LyricSourceMode.MEDIASESSION
        _weatherAnimEnabled.value = true
        _appLanguage.value = AppLanguage.INDONESIAN
    }

    var lastMuteVolume: Int
        get() = prefs.getInt(KEY_LAST_MUTE_VOLUME, DEFAULT_VOLUME_PERCENT).coerceIn(1, 100)
        set(value) {
            prefs.edit().putInt(KEY_LAST_MUTE_VOLUME, value.coerceIn(1, 100)).apply()
        }

    var pinnedAppsSeeded: Boolean
        get() = prefs.getBoolean(KEY_PINNED_SEEDED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PINNED_SEEDED, value).apply()
        }

    var tripKm: Float
        get() = prefs.getFloat(KEY_TRIP_KM, 0f).coerceAtLeast(0f)
        set(value) {
            prefs.edit().putFloat(KEY_TRIP_KM, value.coerceAtLeast(0f)).apply()
        }

    var lastKnownLat: Double?
        get() = if (prefs.contains(KEY_LAST_LAT)) {
            java.lang.Double.longBitsToDouble(prefs.getLong(KEY_LAST_LAT, 0L))
        } else {
            null
        }
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_LAST_LAT).apply()
            } else {
                prefs.edit().putLong(KEY_LAST_LAT, java.lang.Double.doubleToRawLongBits(value)).apply()
            }
        }

    var lastKnownLon: Double?
        get() = if (prefs.contains(KEY_LAST_LON)) {
            java.lang.Double.longBitsToDouble(prefs.getLong(KEY_LAST_LON, 0L))
        } else {
            null
        }
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_LAST_LON).apply()
            } else {
                prefs.edit().putLong(KEY_LAST_LON, java.lang.Double.doubleToRawLongBits(value)).apply()
            }
        }

    private inline fun <reified E : Enum<E>> readEnum(key: String, default: E): E {
        val raw = prefs.getString(key, default.name) ?: return default
        return runCatching { enumValueOf<E>(raw) }.getOrDefault(default)
    }

    private fun <E : Enum<E>> writeEnum(key: String, value: E, state: MutableStateFlow<E>) {
        prefs.edit().putString(key, value.name).apply()
        state.value = value
    }

    private fun readString(key: String, default: String): String =
        prefs.getString(key, default) ?: default

    private fun writeString(key: String, value: String, state: MutableStateFlow<String>) {
        prefs.edit().putString(key, value).apply()
        state.value = value
    }

    private fun writeBoolean(key: String, value: Boolean, state: MutableStateFlow<Boolean>) {
        prefs.edit().putBoolean(key, value).apply()
        state.value = value
    }

    companion object {
        private const val PREFS_NAME = "avante_launcher_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DEFAULT_NAV_APP = "default_nav_app"
        private const val KEY_LAST_MUTE_VOLUME = "last_mute_volume"
        private const val KEY_USE_KMH = "unit_use_kmh"
        private const val KEY_USE_CELSIUS = "unit_use_celsius"
        private const val KEY_PINNED_SEEDED = "pinned_apps_seeded"
        private const val KEY_TRIP_KM = "trip_km"
        private const val KEY_LAST_LAT = "last_known_lat"
        private const val KEY_LAST_LON = "last_known_lon"

        private const val KEY_PALETTE = "palette"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_GREET_STYLE = "greet_style"
        private const val KEY_PLATE = "plate"
        private const val KEY_HIDE_PLATE = "hide_plate"
        private const val KEY_WHEEL_STYLE = "wheel_style"
        private const val KEY_CALIPER_COLOR = "caliper_color"
        private const val KEY_LIGHTS_MODE = "lights_mode"
        private const val KEY_HAND_MODE = "hand_mode"
        private const val KEY_LYRIC_SIZE = "lyric_size"
        private const val KEY_LYRIC_SOURCE_MODE = "lyric_source_mode"
        private const val KEY_WEATHER_ANIM_ENABLED = "weather_anim_enabled"
        private const val KEY_APP_LANGUAGE = "app_language"

        const val DEFAULT_VOLUME_PERCENT = 90
        const val DEFAULT_NICKNAME = "Kizzie"
        const val DEFAULT_PLATE = "B 1235 ABC"

        /**
         * Fast static reader for `MainActivity.attachBaseContext` so the chosen locale
         * (`"id"` or `"en"`) can be applied before `super.onCreate()` without initializing
         * `LauncherContainer`.
         */
        fun readLanguageTag(context: Context): String {
            val sharedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = sharedPrefs.getString(KEY_APP_LANGUAGE, AppLanguage.INDONESIAN.name)
                ?: return AppLanguage.INDONESIAN.tag
            return if (
                raw.equals(AppLanguage.ENGLISH.name, ignoreCase = true) ||
                raw.equals(AppLanguage.ENGLISH.tag, ignoreCase = true)
            ) {
                AppLanguage.ENGLISH.tag
            } else {
                AppLanguage.INDONESIAN.tag
            }
        }
    }
}
