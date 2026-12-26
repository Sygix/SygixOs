/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import fr.sygix.sygixos.data.AndroidShizukuApi
import fr.sygix.sygixos.data.ArtworkDecodeDispatcher
import fr.sygix.sygixos.data.HomeScreenStateReader
import fr.sygix.sygixos.data.InstallStatusRouting
import fr.sygix.sygixos.data.ProgramArtworkInterceptor
import fr.sygix.sygixos.data.ProgramImageFetcher
import fr.sygix.sygixos.data.ProviderQueries
import fr.sygix.sygixos.data.ShizukuApi
import fr.sygix.sygixos.data.TvSources
import fr.sygix.sygixos.data.followedSystem
import fr.sygix.sygixos.domain.HomeStateReader
import fr.sygix.sygixos.domain.LauncherSystemStore
import fr.sygix.sygixos.domain.PackageChange
import fr.sygix.sygixos.ui.hero.HeroPlayer
import fr.sygix.sygixos.ui.hero.HeroVideo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class SygixOsApp : Application(), ImageLoaderFactory, InstallStatusRouting {
    val graph = AppGraph(this)
    override val installStatusRouter get() = graph.installStatusRouter

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(graph.foregroundTracker)
        watchPackageChanges()
        if (checksAccessibility && Application.getProcessName() == packageName) graph.accessibilityCheck.check()
    }

    private var uiStarted = false

    fun onUiStarted() {
        if (uiStarted) return
        uiStarted = true
        if (prefetchesMascot) graph.mascotAnimation.prefetch(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        graph.updateRepository.coldStart()
    }

    private fun watchPackageChanges() {
        graph.scope.launch { graph.packageChanges.events.collect { graph.appArtwork.invalidate(it) } }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                graph.packageChanges.publish(intent.data?.schemeSpecificPart?.let(PackageChange::One) ?: PackageChange.All)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_LOCALE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun onAccessibilityConnected() {
        graph.scope.launch(Dispatchers.IO) { graph.bootStartDispatcher.onServiceConnected() }
    }

    protected open val prefetchesMascot: Boolean get() = true

    protected open val checksAccessibility: Boolean get() = true

    internal open val applicationDispatcher: CoroutineDispatcher get() = Dispatchers.Main.immediate

    internal open fun bootCount(): Int? = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }

    internal open fun createHomeStateReader(): HomeStateReader = HomeScreenStateReader(this, graph.accessibilityConnection.connected)

    internal open fun createShizukuApi(): ShizukuApi = AndroidShizukuApi(this)

    internal open val sourceQueries: ProviderQueries get() = TvSources.shared

    internal open fun createLauncherSystemStore(): LauncherSystemStore = graph.launcherPrefs.followedSystem()

    internal open fun createHeroVideo(onEnded: () -> Unit, onError: (String) -> Unit): HeroVideo = HeroPlayer(this, onEnded, onError)

    override fun onTerminate() {
        graph.close()
        super.onTerminate()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        graph.mascotAnimation.trimMemory()
    }

    override fun newImageLoader(): ImageLoader {
        val memory = MemoryCache.Builder(this).maxSizePercent(0.15).build()
        return ImageLoader.Builder(this)
            .allowRgb565(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .memoryCache(memory)
            .diskCache(graph.imageDisk)
            .okHttpClient(graph.imageHttp)
            .components {
                add(ProgramArtworkInterceptor(graph.programArtwork))
                add(ProgramImageFetcher.Factory(graph.imageDisk, graph.programArtwork))
            }
            .decoderDispatcher(ArtworkDecodeDispatcher)
            .fetcherDispatcher(Dispatchers.IO.limitedParallelism(4))
            .build().also { loader -> graph.programArtwork.imageLoader = { loader } }
    }
}
