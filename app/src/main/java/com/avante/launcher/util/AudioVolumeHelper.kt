package com.avante.launcher.util

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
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
 * Implements a 3-layer zero-leak mute on AC8257 (where AK7604 DSP at `amp=0`
 * still has a quiet gain floor while `STREAM_MUSIC` streams):
 * 1. `Settings.System "hcnhw/audio_amp_percentage" = 0`
 * 2. `AudioManager` `STREAM_MUSIC` mute (`ADJUST_MUTE` on API 23+, `setStreamMute` on API 22)
 * 3. Optional [onZeroMuteTransition] callback so the container can pause/resume active media.
 *
 * Uses a [ContentObserver] to stay synchronized with external MCU/SWC/system changes
 * and safely guards writes with [canWriteSettings].
 */
class AudioVolumeHelper(
    context: Context,
    private val prefs: LauncherPrefs,
    private val onZeroMuteTransition: ((muted: Boolean) -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _volumeState = MutableStateFlow(readCurrentState())
    val volumeState: StateFlow<VolumeState> = _volumeState.asStateFlow()

    private val volumeUri: Uri? = runCatching {
        Settings.System.getUriFor(HCN_AUDIO_AMP_KEY)
    }.getOrNull()

    @Volatile
    private var lastLocalWriteAtMs: Long = -LOCAL_WRITE_ECHO_WINDOW_MS

    private val pendingObserverRefresh = Runnable {
        refreshState()
    }

    private val volumeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            val elapsedSinceLocalWrite = SystemClock.elapsedRealtime() - lastLocalWriteAtMs
            if (elapsedSinceLocalWrite in 0L until LOCAL_WRITE_ECHO_WINDOW_MS) {
                // Coalesce/skip stale echo reads while finger-dragging to prevent UI flicker
                mainHandler.removeCallbacks(pendingObserverRefresh)
                mainHandler.postDelayed(
                    pendingObserverRefresh,
                    LOCAL_WRITE_ECHO_WINDOW_MS - elapsedSinceLocalWrite
                )
                return
            }
            mainHandler.removeCallbacks(pendingObserverRefresh)
            refreshState()
        }
    }

    init {
        volumeUri?.let { uri ->
            runCatching {
                contentResolver.registerContentObserver(uri, false, volumeObserver)
            }
        }
        refreshState()
    }

    fun refreshState() {
        val previous = _volumeState.value
        val next = readCurrentState()
        _volumeState.value = next
        handleMuteTransition(wasMuted = previous.isMuted, isNowMuted = next.isMuted)
    }

    /**
     * Sets head unit amplifier volume percentage (`0..100`).
     * Returns `true` if `WRITE_SETTINGS` is granted and write succeeded.
     */
    fun setVolume(percentage: Int): Boolean {
        val clamped = clampPercentage(percentage)
        val canWrite = canWriteSettings()
        if (!canWrite) {
            _volumeState.value = _volumeState.value.copy(canWriteSettings = false)
            return false
        }

        val previousWriteAtMs = lastLocalWriteAtMs
        lastLocalWriteAtMs = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(pendingObserverRefresh)

        val wrote = try {
            val ok = Settings.System.putInt(contentResolver, HCN_AUDIO_AMP_KEY, clamped)
            if (!ok) {
                Log.w(TAG, "Settings.System.putInt returned false for $HCN_AUDIO_AMP_KEY=$clamped")
            }
            ok
        } catch (e: Exception) {
            Log.e(TAG, "Failed writing $HCN_AUDIO_AMP_KEY=$clamped", e)
            false
        }

        if (!wrote) {
            lastLocalWriteAtMs = previousWriteAtMs
            return false
        }

        if (clamped > 0) {
            prefs.lastMuteVolume = clamped
        }

        val previousState = _volumeState.value
        val nextState = resolveStateAfterWrite(
            current = previousState,
            targetPct = clamped,
            lastNonZeroPct = prefs.lastMuteVolume,
            writeSucceeded = true
        )
        _volumeState.value = nextState
        handleMuteTransition(wasMuted = previousState.isMuted, isNowMuted = nextState.isMuted)
        return true
    }

    /**
     * Increments or decrements volume by [delta] (useful for steering wheel keycodes).
     */
    fun adjustVolume(delta: Int): Boolean {
        val current = _volumeState.value.percentage
        return setVolume(clampPercentage(current + delta))
    }

    /**
     * Toggles mute between `0` and the previously saved non-zero percentage.
     */
    fun toggleMute(): Boolean {
        val current = _volumeState.value
        val (targetPct, savedNonZero) = computeMuteToggle(
            currentPct = current.percentage,
            isMuted = current.isMuted,
            lastNonZeroPct = prefs.lastMuteVolume
        )
        if (!canWriteSettings()) {
            _volumeState.value = current.copy(canWriteSettings = false)
            return false
        }
        val previousSaved = prefs.lastMuteVolume
        prefs.lastMuteVolume = savedNonZero
        val ok = setVolume(targetPct)
        if (!ok) {
            prefs.lastMuteVolume = previousSaved
        }
        return ok
    }

    /**
     * Opens the Android SystemUI native volume slider (`uid=1000`) as a graceful
     * escape hatch if a head unit firmware ever blocks direct amplifier writes.
     */
    fun showSystemVolumeUi() {
        try {
            audioManager?.adjustSuggestedStreamVolume(
                AudioManager.ADJUST_SAME,
                AudioManager.STREAM_MUSIC,
                AudioManager.FLAG_SHOW_UI
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed showing system volume UI", e)
        }
    }

    fun canWriteSettings(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(appContext)
    }

    fun release() {
        mainHandler.removeCallbacks(pendingObserverRefresh)
        runCatching { contentResolver.unregisterContentObserver(volumeObserver) }
    }

    private fun handleMuteTransition(wasMuted: Boolean, isNowMuted: Boolean) {
        val transition = shouldTriggerMuteTransition(wasMuted = wasMuted, isNowMuted = isNowMuted)
            ?: return
        applyStreamMute(transition)
        runCatching {
            onZeroMuteTransition?.invoke(transition)
        }.onFailure { e ->
            Log.w(TAG, "onZeroMuteTransition($transition) callback failed", e)
        }
    }

    private fun applyStreamMute(muted: Boolean) {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val direction = if (muted) {
                    AudioManager.ADJUST_MUTE
                } else {
                    AudioManager.ADJUST_UNMUTE
                }
                manager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
            } else {
                @Suppress("DEPRECATION")
                manager.setStreamMute(AudioManager.STREAM_MUSIC, muted)
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed applying STREAM_MUSIC mute=$muted", e)
        }
    }

    private fun readCurrentState(): VolumeState {
        val pct = clampPercentage(
            runCatching {
                Settings.System.getInt(contentResolver, HCN_AUDIO_AMP_KEY, DEFAULT_AMP_PERCENT)
            }.getOrDefault(DEFAULT_AMP_PERCENT)
        )

        if (pct > 0) {
            prefs.lastMuteVolume = pct
        }

        return VolumeState(
            percentage = pct,
            isMuted = pct == 0,
            lastNonZeroPercentage = prefs.lastMuteVolume,
            canWriteSettings = canWriteSettings(),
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
        private const val TAG = "AudioVolumeHelper"
        const val HCN_AUDIO_AMP_KEY = "hcnhw/audio_amp_percentage"
        const val LOCAL_WRITE_ECHO_WINDOW_MS = 150L
        private const val DEFAULT_AMP_PERCENT = 90
        private const val DEFAULT_BRIGHTNESS = 128

        fun clampPercentage(percentage: Int): Int = percentage.coerceIn(0, 100)

        /**
         * Computes `(targetPercentage, updatedLastNonZeroPercentage)` for a mute toggle.
         */
        fun computeMuteToggle(
            currentPct: Int,
            isMuted: Boolean,
            lastNonZeroPct: Int
        ): Pair<Int, Int> {
            val clampedCurrent = clampPercentage(currentPct)
            val clampedSaved = lastNonZeroPct.coerceIn(1, 100)
            return if (isMuted || clampedCurrent == 0) {
                clampedSaved to clampedSaved
            } else {
                0 to clampedCurrent
            }
        }

        /**
         * Resolves the next [VolumeState] after a `Settings.System.putInt` attempt.
         * Never optimistically mutates volume when [writeSucceeded] is `false`.
         */
        fun resolveStateAfterWrite(
            current: VolumeState,
            targetPct: Int,
            lastNonZeroPct: Int,
            writeSucceeded: Boolean
        ): VolumeState {
            if (!writeSucceeded) return current
            val clamped = clampPercentage(targetPct)
            val savedNonZero = if (clamped > 0) clamped else lastNonZeroPct.coerceIn(1, 100)
            return current.copy(
                percentage = clamped,
                isMuted = clamped == 0,
                lastNonZeroPercentage = savedNonZero,
                canWriteSettings = true
            )
        }

        /**
         * Determines whether a volume update crossed the mute boundary:
         * - `true` when transitioning from unmuted -> muted
         * - `false` when transitioning from muted -> unmuted
         * - `null` when mute state is unchanged
         */
        fun shouldTriggerMuteTransition(wasMuted: Boolean, isNowMuted: Boolean): Boolean? {
            return when {
                !wasMuted && isNowMuted -> true
                wasMuted && !isNowMuted -> false
                else -> null
            }
        }

        fun createWriteSettingsIntent(context: Context): Intent {
            val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.ACTION_MANAGE_WRITE_SETTINGS
            } else {
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            }
            return Intent(action).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
