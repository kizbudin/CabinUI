package com.avante.launcher.data.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.core.content.ContextCompat
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.db.PinnedAppDao
import com.avante.launcher.data.db.PinnedAppEntity
import com.avante.launcher.data.model.AppInfo
import com.avante.launcher.data.model.NavAppTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Manages installed launcher apps via [PackageManager], seeds default head unit shortcuts,
 * and syncs home pinned shortcuts with Room [PinnedAppDao].
 */
class AppsRepository(
    context: Context,
    private val pinnedAppDao: PinnedAppDao,
    private val prefs: LauncherPrefs
) {

    private val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _installedApps = MutableStateFlow<List<AppInfo>>(emptyList())

    val allApps: StateFlow<List<AppInfo>> = combine(
        _installedApps,
        pinnedAppDao.observeAll()
    ) { installed, pinned ->
        val pinnedMap = pinned.associateBy { it.packageName }
        installed.map { app ->
            val pinEntry = pinnedMap[app.packageName]
            app.copy(
                isPinned = pinEntry != null,
                sortOrder = pinEntry?.sortOrder ?: Int.MAX_VALUE
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val pinnedApps: StateFlow<List<AppInfo>> = combine(
        _installedApps,
        pinnedAppDao.observeAll()
    ) { installed, pinned ->
        val installedByPkg = installed.associateBy { it.packageName }
        pinned.mapNotNull { pin ->
            installedByPkg[pin.packageName]?.copy(
                isPinned = true,
                sortOrder = pin.sortOrder
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private var packageReceiver: BroadcastReceiver? = null

    init {
        registerPackageReceiver()
        scope.launch {
            refreshApps()
        }
    }

    suspend fun refreshApps() {
        val queried = withContext(Dispatchers.IO) {
            queryLauncherActivities()
        }
        _installedApps.value = queried
        seedDefaultsIfNeeded(queried)
    }

    suspend fun togglePin(packageName: String) {
        withContext(Dispatchers.IO) {
            val existing = pinnedAppDao.getAll().firstOrNull { it.packageName == packageName }
            if (existing != null) {
                pinnedAppDao.deleteByPackage(packageName)
            } else {
                val app = _installedApps.value.firstOrNull { it.packageName == packageName }
                    ?: return@withContext
                val nextOrder = (pinnedAppDao.maxSortOrder() ?: -1) + 1
                pinnedAppDao.upsert(
                    PinnedAppEntity(
                        packageName = app.packageName,
                        label = app.label,
                        sortOrder = nextOrder
                    )
                )
            }
        }
    }

    fun getAppIcon(packageName: String): Drawable? {
        return runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    fun launchApp(packageName: String): Boolean {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Launches the preferred navigation app ([NavAppTarget]), falling back to Maps Lite
     * or a `geo:0,0?q=` Intent if the primary package is unavailable.
     */
    fun launchNavigation(target: NavAppTarget? = null): Boolean {
        val chosen = target ?: prefs.defaultNavApp.value
        if (launchApp(chosen.packageName)) return true

        if (chosen == NavAppTarget.GMAPS && launchApp(MAPS_LITE_PACKAGE)) {
            return true
        }

        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(geoIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Launches the AC8257 head unit rear/AV camera activity (`com.auto.hcamera/.VideoInActivity`).
     */
    fun launchRearCamera(): Boolean {
        if (launchApp(HCN_CAMERA_PACKAGE)) return true

        val explicit = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(HCN_CAMERA_PACKAGE, HCN_CAMERA_ACTIVITY)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { appContext.startActivity(explicit); true }.getOrDefault(false)) {
            return true
        }

        return launchApp(ALT_CAMERA_PACKAGE)
    }

    fun release() {
        packageReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        packageReceiver = null
        scope.cancel()
    }

    private fun queryLauncherActivities(): List<AppInfo> {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos: List<ResolveInfo> = runCatching {
            packageManager.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList())

        val seenPackages = HashSet<String>()
        return resolveInfos
            .asSequence()
            .filter { info ->
                val pkg = info.activityInfo?.packageName
                !pkg.isNullOrBlank() && pkg != appContext.packageName && seenPackages.add(pkg)
            }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val activity = info.activityInfo.name.orEmpty()
                val label = info.loadLabel(packageManager)?.toString()?.trim()
                    .takeUnless { it.isNullOrBlank() } ?: pkg
                AppInfo(
                    packageName = pkg,
                    activityName = activity,
                    label = label
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private suspend fun seedDefaultsIfNeeded(installed: List<AppInfo>) {
        if (prefs.pinnedAppsSeeded) return
        if (pinnedAppDao.count() > 0) {
            prefs.pinnedAppsSeeded = true
            return
        }

        val installedMap = installed.associateBy { it.packageName }
        val resolvedSeeds = mutableListOf<PinnedAppEntity>()

        DEFAULT_PIN_GROUPS.forEach { candidates ->
            val match = candidates.firstNotNullOfOrNull { pkg -> installedMap[pkg] }
            if (match != null && resolvedSeeds.none { it.packageName == match.packageName }) {
                resolvedSeeds.add(
                    PinnedAppEntity(
                        packageName = match.packageName,
                        label = match.label,
                        sortOrder = resolvedSeeds.size
                    )
                )
            }
        }

        if (resolvedSeeds.isNotEmpty()) {
            pinnedAppDao.upsertAll(resolvedSeeds)
        }
        prefs.pinnedAppsSeeded = true
    }

    private fun registerPackageReceiver() {
        if (packageReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                scope.launch { refreshApps() }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        packageReceiver = receiver
    }

    companion object {
        private const val MAPS_LITE_PACKAGE = "com.google.android.apps.mapslite"
        private const val HCN_CAMERA_PACKAGE = "com.auto.hcamera"
        private const val HCN_CAMERA_ACTIVITY = "com.auto.hcamera.VideoInActivity"
        private const val ALT_CAMERA_PACKAGE = "com.autochips.camera"

        private val DEFAULT_PIN_GROUPS = listOf(
            listOf("com.google.android.apps.maps", MAPS_LITE_PACKAGE),
            listOf("com.music.bitchord", "com.bitchord.player"),
            listOf("com.waze"),
            listOf("com.google.android.youtube"),
            listOf(HCN_CAMERA_PACKAGE, ALT_CAMERA_PACKAGE),
            listOf("com.hcn.autosetting", "com.android.settings")
        )
    }
}
