package com.avante.launcher.util

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.avante.launcher.data.model.SpeedState
import com.avante.launcher.data.model.SystemStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Observes system status indicators for the top bar and permission helpers:
 * - Wi-Fi SSID & cellular/offline network type
 * - Bluetooth adapter power & connection state
 * - GPS permission & fix state
 * - NotificationListener & WRITE_SETTINGS permission state
 */
class SystemStatusHelper(
    context: Context,
    private val speedState: StateFlow<SpeedState>? = null
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _isNetworkAvailable = MutableStateFlow(false)
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    private val _systemStatus = MutableStateFlow(SystemStatus())
    val systemStatus: StateFlow<SystemStatus> = _systemStatus.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var bluetoothReceiver: BroadcastReceiver? = null
    private var speedObserverJob: Job? = null
    private var lastConnectedBtDeviceName: String = ""

    init {
        registerConnectivityCallback()
        registerBluetoothReceiver()
        observeSpeedFix()
        refreshStatus()
    }

    fun refreshStatus() {
        val (wifiConnected, wifiSsid, networkType, online) = queryConnectivity()
        _isNetworkAvailable.value = online

        val (btEnabled, btConnected, btDevice) = queryBluetooth()
        val hasGpsPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasGpsFix = speedState?.value?.hasGpsFix ?: runCatching {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        }.getOrDefault(false)

        val hasNotifListener = NotificationManagerCompat
            .getEnabledListenerPackages(appContext)
            .contains(appContext.packageName)
        val hasWriteSettings = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            Settings.System.canWrite(appContext)

        _systemStatus.value = SystemStatus(
            isWifiConnected = wifiConnected,
            wifiSsid = wifiSsid,
            networkType = networkType,
            isBluetoothEnabled = btEnabled,
            isBluetoothConnected = btConnected,
            bluetoothDeviceName = btDevice,
            hasGpsPermission = hasGpsPerm,
            hasGpsFix = hasGpsFix,
            hasNotificationListenerPermission = hasNotifListener,
            hasWriteSettingsPermission = hasWriteSettings
        )
    }

    fun openNotificationListenerSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
    }

    fun openWriteSettings() {
        runCatching {
            appContext.startActivity(AudioVolumeHelper.createWriteSettingsIntent(appContext))
        }
    }

    fun release() {
        speedObserverJob?.cancel()
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        bluetoothReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        bluetoothReceiver = null
        scope.cancel()
    }

    private fun observeSpeedFix() {
        val flow = speedState ?: return
        speedObserverJob = scope.launch {
            flow.collect { speed ->
                val current = _systemStatus.value
                if (current.hasGpsFix != speed.hasGpsFix || current.hasGpsPermission != speed.hasPermission) {
                    _systemStatus.value = current.copy(
                        hasGpsFix = speed.hasGpsFix,
                        hasGpsPermission = speed.hasPermission
                    )
                }
            }
        }
    }

    private fun registerConnectivityCallback() {
        val cm = connectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshStatus()
            }

            override fun onLost(network: Network) {
                refreshStatus()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                refreshStatus()
            }
        }
        networkCallback = callback
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
        }
    }

    private fun registerBluetoothReceiver() {
        if (bluetoothReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                intent ?: return
                if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                    val device = runCatching {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    }.getOrNull()
                    @SuppressLint("MissingPermission")
                    val name = runCatching { device?.name }.getOrNull().orEmpty()
                    if (name.isNotBlank()) {
                        lastConnectedBtDeviceName = name
                    }
                } else if (intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
                    lastConnectedBtDeviceName = ""
                }
                refreshStatus()
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        bluetoothReceiver = receiver
    }

    @Suppress("DEPRECATION")
    private fun queryConnectivity(): ConnectivitySnapshot {
        val cm = connectivityManager ?: return ConnectivitySnapshot(false, "", "Offline", false)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            val info = cm.activeNetworkInfo
            val isOnline = info?.isConnected == true
            if (!isOnline || info == null) {
                return ConnectivitySnapshot(false, "", "Offline", false)
            }
            val hasWifi = info.type == ConnectivityManager.TYPE_WIFI
            val hasCellular = info.type == ConnectivityManager.TYPE_MOBILE
            val hasEthernet = info.type == ConnectivityManager.TYPE_ETHERNET
            val ssid = if (hasWifi) readWifiSsid() else ""
            val networkType = when {
                hasWifi -> if (ssid.isNotBlank()) ssid else "Wi-Fi"
                hasCellular -> "4G / Seluler"
                hasEthernet -> "Ethernet"
                else -> "Online"
            }
            return ConnectivitySnapshot(
                isWifiConnected = hasWifi,
                wifiSsid = ssid,
                networkType = networkType,
                isOnline = true
            )
        }

        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isOnline = caps != null && (
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            )

        if (caps == null) {
            return ConnectivitySnapshot(false, "", "Offline", false)
        }

        val hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val hasCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val ssid = if (hasWifi) readWifiSsid() else ""

        val networkType = when {
            hasWifi -> if (ssid.isNotBlank()) ssid else "Wi-Fi"
            hasCellular -> "4G / Seluler"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> if (isOnline) "Online" else "Offline"
        }

        return ConnectivitySnapshot(
            isWifiConnected = hasWifi,
            wifiSsid = ssid,
            networkType = networkType,
            isOnline = isOnline
        )
    }

    @Suppress("DEPRECATION")
    private fun readWifiSsid(): String {
        return runCatching {
            wifiManager?.connectionInfo?.ssid
                ?.trim()
                ?.removeSurrounding("\"")
                ?.takeUnless { it.isBlank() || it.equals("<unknown ssid>", ignoreCase = true) }
        }.getOrNull().orEmpty()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun queryBluetooth(): Triple<Boolean, Boolean, String> {
        val adapter = runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()
            ?: return Triple(false, false, "")
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!enabled) return Triple(false, false, "")

        val connected = runCatching {
            adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED ||
                adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED ||
                adapter.getProfileConnectionState(PROFILE_A2DP_SINK) == BluetoothProfile.STATE_CONNECTED ||
                adapter.getProfileConnectionState(PROFILE_HEADSET_CLIENT) == BluetoothProfile.STATE_CONNECTED
        }.getOrDefault(false)

        val deviceName = if (connected) lastConnectedBtDeviceName else ""
        return Triple(true, connected, deviceName)
    }

    private data class ConnectivitySnapshot(
        val isWifiConnected: Boolean,
        val wifiSsid: String,
        val networkType: String,
        val isOnline: Boolean
    )

    companion object {
        private const val PROFILE_A2DP_SINK = 11
        private const val PROFILE_HEADSET_CLIENT = 16
    }
}
