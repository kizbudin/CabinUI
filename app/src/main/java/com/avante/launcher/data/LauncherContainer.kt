package com.avante.launcher.data

import android.content.Context
import com.avante.launcher.data.apps.AppsRepository
import com.avante.launcher.data.db.AppDatabase
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.location.GpsSpeedRepository
import com.avante.launcher.data.lyrics.LrclibApi
import com.avante.launcher.data.lyrics.LyricsRepository
import com.avante.launcher.data.media.BitChordMediaController
import com.avante.launcher.data.weather.BmkgWeatherApi
import com.avante.launcher.data.weather.MetNoWeatherApi
import com.avante.launcher.data.weather.WeatherRepository
import com.avante.launcher.util.AudioVolumeHelper
import com.avante.launcher.util.BrightnessHelper
import com.avante.launcher.util.SystemStatusHelper
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application-scoped dependency container wiring Room, Preferences, Retrofit,
 * media/lyrics, GPS, weather, apps, and head unit hardware helpers.
 */
class LauncherContainer private constructor(context: Context) {

    private val appContext = context.applicationContext

    val prefs: LauncherPrefs = LauncherPrefs(appContext)
    val database: AppDatabase = AppDatabase.getInstance(appContext)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    val lrclibApi: LrclibApi = LrclibApi.create(okHttpClient)
    val bmkgWeatherApi: BmkgWeatherApi = BmkgWeatherApi.create(okHttpClient)
    val metNoWeatherApi: MetNoWeatherApi = MetNoWeatherApi.create(okHttpClient)

    val mediaController: BitChordMediaController = BitChordMediaController(appContext)
    val lyricsRepository: LyricsRepository = LyricsRepository(
        mediaController = mediaController,
        lyricsDao = database.lyricsDao(),
        lrclibApi = lrclibApi,
        prefs = prefs
    )

    val gpsSpeedRepository: GpsSpeedRepository = GpsSpeedRepository(
        context = appContext,
        prefs = prefs
    )

    val systemStatusHelper: SystemStatusHelper = SystemStatusHelper(
        context = appContext,
        speedState = gpsSpeedRepository.speedState
    )

    val weatherRepository: WeatherRepository = WeatherRepository(
        context = appContext,
        bmkgWeatherApi = bmkgWeatherApi,
        metNoWeatherApi = metNoWeatherApi,
        weatherCacheDao = database.weatherCacheDao(),
        speedState = gpsSpeedRepository.speedState,
        prefs = prefs,
        networkAvailable = systemStatusHelper.isNetworkAvailable
    )

    val appsRepository: AppsRepository = AppsRepository(
        context = appContext,
        pinnedAppDao = database.pinnedAppDao(),
        prefs = prefs
    )

    private val pausedMediaByMute = AtomicBoolean(false)

    val audioVolumeHelper: AudioVolumeHelper = AudioVolumeHelper(
        context = appContext,
        prefs = prefs,
        onZeroMuteTransition = { muted ->
            if (muted) {
                if (mediaController.mediaState.value.isPlaying) {
                    pausedMediaByMute.set(true)
                    mediaController.pause()
                }
            } else {
                if (pausedMediaByMute.compareAndSet(true, false) &&
                    mediaController.mediaState.value.hasActiveSession &&
                    !mediaController.mediaState.value.isPlaying
                ) {
                    mediaController.play()
                }
            }
        }
    )

    val brightnessHelper: BrightnessHelper = BrightnessHelper(appContext)

    fun release() {
        pausedMediaByMute.set(false)
        mediaController.release()
        lyricsRepository.release()
        gpsSpeedRepository.release()
        weatherRepository.release()
        appsRepository.release()
        audioVolumeHelper.release()
        brightnessHelper.release()
        systemStatusHelper.release()
    }

    companion object {
        @Volatile
        private var instance: LauncherContainer? = null

        fun getInstance(context: Context): LauncherContainer {
            return instance ?: synchronized(this) {
                instance ?: LauncherContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}
