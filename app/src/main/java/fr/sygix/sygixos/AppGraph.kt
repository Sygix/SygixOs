/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.hardware.input.InputManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import coil.disk.DiskCache
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.data.AccessibilityConnection
import fr.sygix.sygixos.data.AdbAccessGateway
import fr.sygix.sygixos.data.AndroidLauncherSystemGateway
import fr.sygix.sygixos.data.AndroidTvInputs
import fr.sygix.sygixos.data.AppArtworkSource
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.data.ArtworkDatabase
import fr.sygix.sygixos.data.ArtworkRepository
import fr.sygix.sygixos.data.ConnectivityNetworkStatus
import fr.sygix.sygixos.data.ContextSystemScreenLauncher
import fr.sygix.sygixos.data.DadbLocalTransport
import fr.sygix.sygixos.data.DefaultLauncherPrefs
import fr.sygix.sygixos.data.FirmwareKeyTable
import fr.sygix.sygixos.data.ForegroundTracker
import fr.sygix.sygixos.data.GitHubReleaseSource
import fr.sygix.sygixos.data.HeroVideoCache
import fr.sygix.sygixos.data.HomeScreenStateReader
import fr.sygix.sygixos.data.HttpsUrlTransport
import fr.sygix.sygixos.data.InstallStatusRouter
import fr.sygix.sygixos.data.InstalledAppsSource
import fr.sygix.sygixos.data.KeyThread
import fr.sygix.sygixos.data.LauncherPrefs
import fr.sygix.sygixos.data.LauncherSystemIntents
import fr.sygix.sygixos.data.OtherKeyApps
import fr.sygix.sygixos.data.PackageChanges
import fr.sygix.sygixos.data.PackageManagerApkInspector
import fr.sygix.sygixos.data.PackageStates
import fr.sygix.sygixos.data.PrivilegedShell
import fr.sygix.sygixos.data.ProgramImageReader
import fr.sygix.sygixos.data.RawMascotAnimationSource
import fr.sygix.sygixos.data.RemoteActionRunner
import fr.sygix.sygixos.data.RemoteButtonStore
import fr.sygix.sygixos.data.RemoteKeysLink
import fr.sygix.sygixos.data.ShizukuTsuyuLink
import fr.sygix.sygixos.data.SleepControl
import fr.sygix.sygixos.data.SwitchingAccess
import fr.sygix.sygixos.data.SystemPackageInstallerGateway
import fr.sygix.sygixos.data.TsuyuAccess
import fr.sygix.sygixos.data.TsuyuApkInstaller
import fr.sygix.sygixos.data.TsuyuReleasePrefs
import fr.sygix.sygixos.data.TsuyuReleaseSource
import fr.sygix.sygixos.data.TvIntents
import fr.sygix.sygixos.data.TvProviderHeroSource
import fr.sygix.sygixos.data.TvSources
import fr.sygix.sygixos.data.UpdateInstaller
import fr.sygix.sygixos.data.UpdatePrefs
import fr.sygix.sygixos.data.UpdateRelaunchReceiver
import fr.sygix.sygixos.data.UpdateRepository
import fr.sygix.sygixos.data.broadcasts
import fr.sygix.sygixos.data.gamepads
import fr.sygix.sygixos.data.localizedPackages
import fr.sygix.sygixos.domain.AccessibilityCheck
import fr.sygix.sygixos.domain.BootStartDispatcher
import fr.sygix.sygixos.domain.DefaultLauncherController
import fr.sygix.sygixos.domain.HeroSessionOrder
import fr.sygix.sygixos.domain.ImageBounds
import fr.sygix.sygixos.domain.Installation
import fr.sygix.sygixos.domain.KeyCapture
import fr.sygix.sygixos.domain.KnownKeys
import fr.sygix.sygixos.domain.RemoteButtons
import fr.sygix.sygixos.domain.RemoteKeys
import fr.sygix.sygixos.domain.StartupSession
import fr.sygix.sygixos.domain.TsuyuPackage
import fr.sygix.sygixos.domain.TsuyuSupport
import fr.sygix.sygixos.tracking.TrackingRuntime
import fr.sygix.sygixos.ui.AppUninstaller
import fr.sygix.sygixos.ui.MainActivity
import fr.sygix.sygixos.ui.RemoteMessages
import fr.sygix.sygixos.ui.sources.SourcesActivity
import java.io.IOException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient

class AppGraph internal constructor(private val app: SygixOsApp) {
    val context: Context get() = app

    val scope = CoroutineScope(SupervisorJob() + app.applicationDispatcher + CoroutineExceptionHandler { _, failure ->
        if (failure !is IOException && failure !is SQLException) throw failure
        Log.w("SygixOs", "cause=storage-failed", failure)
    })
    val foregroundTracker = ForegroundTracker(ignored = { it is SourcesActivity })
    val packageChanges = PackageChanges()
    val launcherIntents by lazy { LauncherSystemIntents { Intent(app, MainActivity::class.java) } }

    val sleepControl = SleepControl()
    val tvIntents by lazy { TvIntents(app) }
    val tvSources by lazy { TvSources(AndroidTvInputs(app), { tvIntents.liveTv() != null }, app.sourceQueries) }
    val remoteActions by lazy {
        RemoteActionRunner(app, launcherIntents, tvIntents, tvSources.state, sleepControl, scope,
            showMessage = { remoteMessages.showMessage(it) }, sourcePanel = { Intent(app, SourcesActivity::class.java) })
    }

    val launcherPrefs by lazy { LauncherPrefs(app) }
    val appCatalogRepository by lazy { AppCatalogRepository(InstalledAppsSource(app), launcherPrefs, changes = packageChanges.events) }
    val appUninstaller by lazy { AppUninstaller(scope, appCatalogRepository::refreshApp) }
    val appArtwork by lazy {
        val tile = Dimens.gridTileWidthPx(app.resources.configuration.screenWidthDp, app.resources.displayMetrics.density)
        AppArtworkSource(app.packageManager, bounds = ImageBounds.tile(tile), packages = app::localizedPackages)
    }

    val startupSession = StartupSession()
    val mascotAnimation by lazy { RawMascotAnimationSource(app.resources) }

    val heroOrder = HeroSessionOrder()
    val tvProviderHeroSource by lazy {
        TvProviderHeroSource(app, onSnapshot = { table, items -> programArtwork.submit(table, items.map { it.artwork to it.fullFingerprint }) },
            store = programArtwork)
    }
    internal val imageDisk by lazy { DiskCache.Builder().directory(app.cacheDir.resolve("images")).maxSizeBytes(256L * 1024 * 1024).build() }
    internal val imageHttp by lazy { OkHttpClient.Builder().followRedirects(true).followSslRedirects(true).build() }
    private val programArtworkInstance = lazy {
        ArtworkRepository(app, ArtworkDatabase.create(app), imageDisk, ProgramImageReader(app.contentResolver, imageHttp),
            cardWidth = (((app.resources.configuration.screenWidthDp - 2 * Dimens.ScreenMarginH.value - 3 * Dimens.GridSpacing.value) / 4) * app.resources.displayMetrics.density).toInt())
    }
    internal val programArtwork by programArtworkInstance
    internal val videoCache by lazy { HeroVideoCache(app) }

    val tracking by lazy {
        TrackingRuntime(app, appCatalogRepository, scope, Dispatchers.IO,
            onArtwork = { items -> programArtwork.confirm("tracking", items) }, onIdentities = launcherPrefs::enrich)
    }

    private val userAgentValue by lazy {
        "SygixOs/${runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()}"
    }
    private val userAgent: () -> String = { userAgentValue }
    private val transport by lazy { HttpsUrlTransport() }
    private val apkInspector by lazy { PackageManagerApkInspector(app.packageManager, app.packageName) }

    val updatePrefs by lazy { UpdatePrefs(app) }
    val updateRepository by lazy {
        val gateway = SystemPackageInstallerGateway(app)
        val source = GitHubReleaseSource(transport, userAgent)
        UpdateRepository(
            store = updatePrefs,
            source = source,
            installer = UpdateInstaller(
                source = source,
                transport = transport,
                inspector = apkInspector,
                gateway = gateway,
                store = updatePrefs,
                foreground = foregroundTracker,
                updatesDir = app.cacheDir.resolve("updates"),
                freeSpace = { app.cacheDir.usableSpace },
                selfPackage = app.packageName,
                userAgent = userAgent,
            ),
            gateway = gateway,
            network = ConnectivityNetworkStatus(app),
            foreground = foregroundTracker,
            screens = ContextSystemScreenLauncher(app),
            installedVersionCode = { UpdateRelaunchReceiver.installedVersionCode(app) ?: 0L },
            scope = scope,
        )
    }

    private val tsuyuReleases by lazy {
        TsuyuReleaseSource(GitHubReleaseSource(transport, userAgent, apiBase = TsuyuReleaseSource.API_BASE), TsuyuReleasePrefs(app))
    }
    private val tsuyuInstaller by lazy {
        TsuyuApkInstaller(
            releases = tsuyuReleases,
            includePrereleases = { updatePrefs.data.first().includePrereleases },
            transport = transport,
            inspector = apkInspector,
            gateway = SystemPackageInstallerGateway(app, TsuyuPackage),
            downloadDir = app.cacheDir.resolve("tsuyu"),
            userAgent = userAgent,
            showUserAction = { intent -> if (!launchFromForeground(intent)) throw ActivityNotFoundException() },
        )
    }
    val installStatusRouter by lazy { InstallStatusRouter(listOf(tsuyuInstaller), updateRepository::onInstallStatus) }

    val accessibilityConnection = AccessibilityConnection()
    val accessibilityCheck by lazy {
        AccessibilityCheck(
            enabled = { AndroidLauncherSystemGateway.serviceEnabledIn(app) },
            connected = accessibilityConnection.connected,
            scope = scope,
        )
    }
    val bootStartDispatcher by lazy {
        BootStartDispatcher(
            store = launcherPrefs,
            bootCount = ::bootCount,
            sinceBootMs = SystemClock::elapsedRealtime,
            foreground = { foregroundTracker.isForeground },
            openHome = { runCatching { app.startActivity(launcherIntents.boot()) }.isSuccess },
        )
    }

    val launcherSystemStore get() = app.createLauncherSystemStore()
    fun bootCount(): Int? = app.bootCount()

    private val shizukuApi by lazy { app.createShizukuApi() }
    internal val tsuyuBindings = Dispatchers.IO.limitedParallelism(1)
    private val tsuyuLink by lazy { ShizukuTsuyuLink(shizukuApi, app.packageManager, ::launchFromForeground) }
    private val privilegedAccess by lazy { SwitchingAccess(tsuyuLink, TsuyuAccess(shizukuApi, tsuyuBindings), AdbAccessGateway.create(app)) }
    val knownKeys by lazy { KnownKeys.forBrand(Build.BRAND, Build.MANUFACTURER) }
    val remoteButtonStore by lazy { RemoteButtonStore.open(app) }
    val otherKeyApps by lazy { OtherKeyApps(app).apps.stateIn(keyThread.scope, SharingStarted.Eagerly, null) }
    val remoteButtons by lazy {
        RemoteButtons(
            firmware = FirmwareKeyTable(app.resources)::read,
            knownKeys = knownKeys,
            choices = remoteButtonStore.readable,
            otherKeyApp = otherKeyApps.filterNotNull().map { it.isNotEmpty() },
            packageChanges = packageChanges.events,
            packageState = PackageStates(app.packageManager)::read,
            actions = remoteActions,
        ).also { it.start(scope, Dispatchers.IO.limitedParallelism(1)) }
    }
    private val remoteKeysLinkInstance = lazy { RemoteKeysLink(shizukuApi, tsuyuBindings) }
    val remoteKeysLink by remoteKeysLinkInstance
    private val keyThreadInstance = lazy { KeyThread(scope) }
    val keyThread by keyThreadInstance
    val keyCapture by lazy {
        KeyCapture(
            scope = keyThread.scope,
            now = SystemClock::uptimeMillis,
            active = foregroundTracker.active,
            connected = accessibilityConnection.connected,
            volumeChanges = app.broadcasts("android.media.VOLUME_CHANGED_ACTION"),
        )
    }
    val remoteMessages by lazy { RemoteMessages(app, scope) }
    val gamepads by lazy { app.getSystemService(InputManager::class.java).gamepads().stateIn(scope, SharingStarted.Eagerly, emptySet()) }
    val remoteKeys by lazy {
        RemoteKeys(
            scope = keyThread.scope,
            now = SystemClock::uptimeMillis,
            buttons = remoteButtons.state,
            helper = remoteKeysLink,
            gamepads = gamepads,
            foreground = foregroundTracker.foreground,
            capture = keyCapture,
            homeChanges = merge(
                packageChanges.events.map { },
                app.broadcasts(Intent.ACTION_SCREEN_ON),
                foregroundTracker.foreground.filter { it }.map { },
            ),
            screenOff = app.broadcasts(Intent.ACTION_SCREEN_OFF),
            effectiveHome = { homeStateReader.read().getOrNull()?.effective },
            openHome = { wasForeground -> afterAnswer { app.startActivity(launcherIntents.home(wasForeground)) } },
            perform = { action -> scope.launch(Dispatchers.Default) { remoteActions.run(action) } },
            signalNoEffect = { scope.launch(Dispatchers.Default) { remoteActions.signalNoEffect() } },
        )
    }

    private val homeStateReader by lazy { app.createHomeStateReader() }
    private val installation by lazy { app.packageManager.getPackageInfo(app.packageName, 0).let { Installation(first = it.firstInstallTime, last = it.lastUpdateTime) } }
    val defaultLauncherController by lazy {
        val reader = homeStateReader
        val access = privilegedAccess
        val store = DefaultLauncherPrefs(app)
        val operations = PrivilegedShell(
            access, reader, HomeScreenStateReader.currentUser(),
            { Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) },
            { Settings.Secure.getInt(app.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1 },
            { store.loadMemory().previousHome },
        )
        DefaultLauncherController(
            access, operations, reader, store, scope,
            enableBoot = {
                launcherPrefs.setBootStartEnabled(true, bootCount())
                withTimeout(10_000) { launcherPrefs.launcherSystem.first { it.bootStart.enabled } }
            },
            openDebug = { openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Settings.ACTION_DEVICE_INFO_SETTINGS) },
            openAbout = { openSettings(Settings.ACTION_DEVICE_INFO_SETTINGS, Settings.ACTION_SETTINGS) },
            devOptions = { Settings.Global.getInt(app.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0 },
            tsuyu = TsuyuSupport(
                link = tsuyuLink,
                releases = tsuyuReleases,
                installer = tsuyuInstaller,
                includePrereleases = { updatePrefs.data.first().includePrereleases },
                portReachable = { DadbLocalTransport(app.noBackupFilesDir).reachable() },
                usingTsuyu = { privilegedAccess.usingTsuyu },
                onForegroundReturn = { tsuyuInstaller.onForegroundReturn() },
                canInstallPackages = { app.packageManager.canRequestPackageInstalls() },
            ),
            bootCount = ::bootCount,
            installation = { installation },
            buttonsNeedService = { remoteButtonStore.needsService() },
        )
    }

    fun close() {
        scope.cancel()
        if (keyThreadInstance.isInitialized()) keyThread.close()
        if (remoteKeysLinkInstance.isInitialized()) remoteKeysLink.close()
        runBlocking(tsuyuBindings) { }
        if (programArtworkInstance.isInitialized()) programArtwork.close()
    }

    private fun afterAnswer(block: () -> Unit) {
        scope.launch(Dispatchers.Main) { runCatching(block) }
    }

    private fun launchFromForeground(intent: Intent): Boolean {
        val activity = foregroundTracker.resumed?.get() ?: return false
        return runCatching {
            if (intent.resolveActivity(app.packageManager) == null) false else { activity.startActivity(intent); true }
        }.getOrDefault(false)
    }

    private fun openSettings(vararg actions: String): Boolean = actions.any { action ->
        runCatching {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (app.packageManager.resolveActivity(intent, 0) == null) false else { app.startActivity(intent); true }
        }.getOrDefault(false)
    }
}
