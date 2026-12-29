/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.content.res.Resources
import androidx.compose.ui.test.AndroidComposeUiTestFlags
import androidx.compose.ui.test.ExperimentalTestApi
import coil.Coil
import coil.ImageLoader
import fr.sygix.sygixos.data.ArtworkExecutors
import fr.sygix.sygixos.data.ArtworkScheduler
import fr.sygix.sygixos.data.ProviderQueries
import fr.sygix.sygixos.data.ShizukuApi
import fr.sygix.sygixos.domain.HomeStateReader
import fr.sygix.sygixos.domain.LauncherSystemStore
import fr.sygix.sygixos.model.HomeScreenSnapshot
import kotlinx.coroutines.Dispatchers

class TestSygixOsApp : SygixOsApp() {
    val guard = StuckTestGuard()
    var boot: Int? = null
    var launcherSystemStore: LauncherSystemStore? = null
    var shizukuApi: ShizukuApi? = null
    var home = HomeScreenSnapshot()
    var resourcesAtStart: Resources? = null
    override fun getResources(): Resources = resourcesAtStart ?: super.getResources()
    override val prefetchesMascot: Boolean get() = false
    override val checksAccessibility: Boolean get() = false
    val sourceQueriesOnTv get() = super.sourceQueries
    override val sourceQueries = ProviderQueries(ArtworkScheduler(executors = ArtworkExecutors(Runnable::run, Runnable::run, { _, _ -> { } }, { })))
    override val applicationDispatcher get() = Dispatchers.Unconfined

    @OptIn(ExperimentalTestApi::class)
    override fun onCreate() {
        AndroidComposeUiTestFlags.isInputModeSetForDeviceTests = false
        guard.watch()
        super.onCreate()
    }

    override fun onTerminate() = try {
        super.onTerminate()
    } finally {
        Coil.reset()
        guard.release()
    }

    override fun newImageLoader(): ImageLoader = super.newImageLoader().newBuilder().interceptorDispatcher(Dispatchers.Main.immediate).build()
        .also { loader -> graph.programArtwork.imageLoader = { loader } }

    override fun bootCount() = boot
    override fun createHomeStateReader(): HomeStateReader = HomeStateReader { Result.success(home) }
    override fun createShizukuApi() = shizukuApi ?: super.createShizukuApi()
    override fun createLauncherSystemStore() = launcherSystemStore ?: super.createLauncherSystemStore()
    override fun createHeroVideo(onEnded: () -> Unit, onError: (String) -> Unit) = fr.sygix.sygixos.ui.hero.FakeVideo()
}
