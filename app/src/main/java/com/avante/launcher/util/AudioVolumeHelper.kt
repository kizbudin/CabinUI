package com.avante.launcher.util

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.model.VolumeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Controls the real AC8257 HCN head unit speaker amplifier volume via
 * `Settings.System "hcnhw/audio_amp_percentage"` (`0..100`, default `90`),
 * as documented in `headunit-specs.txt`.
 *
 * Uses a [ContentObserver] to stay synchronized with external MCU/SWC/system changes
 * and safely guards writes with [Settings.System.canWrite].
 */
class AudioVolumeHelper(
    context: Context,
    private val prefs: LauncherPrefs
) {

    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _volumeState = MutableStateFlow(readCurrentState())
    val volumeState: StateFlow<VolumeState> = _volumeState.asStateFlow()

    private val volumeUri: Uri? = runCatching {
        Settings.System.getUriFor(HCN_AUDIO_AMP_KEY)
    }.getOrNull()

    private val volumeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refreshState()
        }
    }

    init {
        if (volumeUri != null) {
            runCatching {
                contentResolver.registerContentObserver(volumeUri, false, volumeObserver)
            }
        }
        refreshState()
    }

    fun refreshState() {
        _volumeState.value = readCurrentState()
    }

    /**
     * Sets head unit amplifier volume percentage (`0..100`).
     * Returns `true` if `WRITE_SETTINGS` is granted and write succeeded.
     */
    fun setVolume(percentage: Int): Boolean {
        val clamped = percentage.coerceIn(0, 100)
        if (clamped > 0) {
            prefs.lastMuteVolume = clamped
        }

        val canWrite = Settings.System.canWrite(appContext)
        if (!canWrite) {
            _volumeState.value = _volumeState.value.copy(canWriteSettings = false)
            return false
        }

        val wrote = runCatching {
            Settings.System.putInt(contentResolver, HCN_AUDIO_AMP_KEY, clamped)
        }.getOrDefault(false)

        _volumeState.value = _volumeState.value.copy(
            percentage = clamped,
            isMuted = clamped == 0,
            lastNonZeroPercentage = prefs.lastMuteVolume,
            canWriteSettings = true
        )
        return wrote
    }

    /**
     * Increments or decrements volume by [delta] (useful for steering wheel keycodes).
     */
    fun adjustVolume(delta: Int): Boolean {
        val current = _volumeState.value.percentage
        return setVolume((current + delta).coerceIn(0, 100))
    }

    /**
     * Toggles mute between `0` and the previously saved non-zero percentage.
     */
    fun toggleMute(): Boolean {
        val current = _volumeState.value
        return if (current.isMuted || current.percentage == 0) {
            val restore = prefs.lastMuteVolume.coerceIn(1, 100)
            setVolume(restore)
        } else {
            prefs.lastMuteVolume = current.percentage.coerceIn(1, 100)
            setVolume(0)
        }
    }

    fun canWriteSettings(): Boolean = Settings.System.canWrite(appContext)

    fun release() {
        runCatching { contentResolver.unregisterContentObserver(volumeObserver) }
    }

    private fun readCurrentState(): VolumeState {
        val pct = runCatching {
            Settings.System.getInt(contentResolver, HCN_AUDIO_AMP_KEY, DEFAULT_AMP_PERCENT)
        }.getOrDefault(DEFAULT_AMP_PERCENT).coerceIn(0, 100)

        if (pct > 0) {
            prefs.lastMuteVolume = pct
        }

        return VolumeState(
            percentage = pct,
            isMuted = pct == 0,
            lastNonZeroPercentage = prefs.lastMuteVolume,
            canWriteSettings = Settings.System.canWrite(appContext),
            brightness = runCatching {
                Settings.System.getInt(
                    contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    DEFAULT_BRIGHTNESS
                )
            }.getOrDefault(DEFAULT_BRIGHTNESS).coerceIn(0, 255)
        )
    }

    companion object {
        const val HCN_AUDIO_AMP_KEY = "hcnhw/audio_amp_percentage"
        private const val DEFAULT_AMP_PERCENT = 90
        private const val DEFAULT_BRIGHTNESS = 128

        fun createWriteSettingsIntent(context: Context): Intent {
            return Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
