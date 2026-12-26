/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.os.Handler
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.TestSygixOsApp
import fr.sygix.sygixos.awaitOnMain
import fr.sygix.sygixos.data.dataStore
import fr.sygix.sygixos.domain.LauncherSystemStore
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.home.HomeViewModel
import fr.sygix.sygixos.ui.home.LauncherSystemViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainActivityLauncherTest {
    private val app: TestSygixOsApp = ApplicationProvider.getApplicationContext()
    private val context: Context = app
    private val prefs get() = app.graph.launcherPrefs
    private val intents get() = app.graph.launcherIntents
    private val homeIntent get() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    private val launched = mutableListOf<ActivityController<MainActivity>>()
    private val viewModelJobs = mutableListOf<Job>()

    @Before
    fun reset() {
        Dispatchers.setMain(Handler(Looper.getMainLooper()).asCoroutineDispatcher("activity-main"))
        app.awaitOnMain {
            context.dataStore.edit { it.clear() }
            app.graph.updatePrefs.setLastCheckAt(System.currentTimeMillis())
        }
    }

    @After
    fun drain() {
        try {
        launched.forEach { controller ->
            runCatching { controller.pause() }
            runCatching { controller.stop() }
            runCatching { controller.destroy() }
        }
        app.awaitOnMain {
            viewModelJobs.joinAll()
            context.dataStore.edit { }
        }
        } finally { Dispatchers.resetMain() }
    }

    private fun launch(grant: Boolean = true, intent: Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)): ActivityController<MainActivity> {
        if (grant) shadowOf(context as Application).grantPermissions(READ_TV_LISTINGS)
        return Robolectric.buildActivity(MainActivity::class.java, intent).setup().also {
            launched += it
            viewModelJobs += listOf(ViewModelProvider(it.get())[HomeViewModel::class.java], launcherOf(it)).map { model -> model.viewModelScope.coroutineContext.job }
        }
    }

    private fun launcherOf(controller: ActivityController<MainActivity>) =
        ViewModelProvider(controller.get())[LauncherSystemViewModel::class.java]

    private fun ActivityController<MainActivity>.deliverInFront(intent: Intent) {
        pause()
        newIntent(intent)
        resume()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun ActivityController<MainActivity>.deliverFromBackground(intent: Intent) {
        pause().stop()
        restart()
        newIntent(intent)
        resume()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `home intent delivered while in front is handled although the activity is paused first`() {
        val controller = launch()
        val launcher = launcherOf(controller)
        launcher.onStartupFinished()
        controller.deliverInFront(homeIntent)
        assertEquals(1L, launcher.state.value.homeRequest)
        controller.deliverInFront(homeIntent)
        assertEquals(2L, launcher.state.value.homeRequest)
    }

    @Test
    fun `home intent bringing the launcher back from another app keeps the existing return rules`() {
        val controller = launch()
        val launcher = launcherOf(controller)
        launcher.onStartupFinished()
        controller.deliverFromBackground(homeIntent)
        assertEquals(0L, launcher.state.value.homeRequest)
        controller.deliverInFront(homeIntent)
        assertEquals(1L, launcher.state.value.homeRequest)
    }

    @Test
    fun `home during an uninstall request only comes back, the next one goes to the hero`() {
        val controller = launch()
        val launcher = launcherOf(controller)
        launcher.onStartupFinished()
        val deliveries = listOf<(Intent) -> Unit>({ controller.deliverInFront(it) }, { controller.deliverFromBackground(it) })
        val homes = listOf(homeIntent, intents.home(wasForeground = true))
        var handled = 0L
        for (deliver in deliveries) for (home in homes) {
            app.graph.appUninstaller.request(controller.get(), TvApp("com.video", "Video"))
            deliver(home)
            assertEquals(handled, launcher.state.value.homeRequest)
            controller.deliverInFront(home)
            assertEquals(++handled, launcher.state.value.homeRequest)
        }
    }

    @Test
    fun `home intent during the splash changes nothing`() {
        val controller = launch()
        val launcher = launcherOf(controller)
        controller.deliverInFront(homeIntent)
        assertEquals(0L, launcher.state.value.homeRequest)
    }

    @Test
    fun `accessibility home trusts the foreground flag captured by the service`() {
        val controller = launch()
        val launcher = launcherOf(controller)
        launcher.onStartupFinished()
        controller.deliverFromBackground(intents.home(wasForeground = false))
        assertEquals(0L, launcher.state.value.homeRequest)
        controller.deliverFromBackground(intents.home(wasForeground = true))
        assertEquals(1L, launcher.state.value.homeRequest)
        val forged = Intent(context, MainActivity::class.java)
            .putExtra("fr.sygix.sygixos.LAUNCHER_SOURCE", "accessibility")
            .putExtra("fr.sygix.sygixos.LAUNCHER_FOREGROUND", true)
        controller.deliverFromBackground(forged)
        assertEquals(1L, launcher.state.value.homeRequest)
    }

    @Test
    fun `a boot opening received in front is never handled as the home key`() {
        val controller = launch()
        val launcher = launcherOf(controller)
        launcher.onStartupFinished()
        controller.deliverInFront(intents.boot())
        assertEquals(0L, launcher.state.value.homeRequest)
        controller.deliverInFront(intents.home(wasForeground = true))
        assertEquals(1L, launcher.state.value.homeRequest)
    }

    @Test
    fun `boot intents report the current boot at creation and on a new intent`() {
        val observed = mutableListOf<Int?>()
        app.boot = 5
        app.launcherSystemStore = object : LauncherSystemStore by prefs {
            override suspend fun recordBootStartObserved(currentBoot: Int?) {
                observed += currentBoot
            }
        }
        val controller = launch(intent = intents.boot())
        assertEquals(listOf(5), observed)
        app.boot = 6
        controller.deliverFromBackground(intents.boot())
        assertEquals(listOf(5, 6), observed)
    }

    @Test
    fun `a request is read at creation and on a new intent, never again by a recreated activity`() {
        val controller = launch(intent = intents.request(RemoteAction.OpenScreen(SygixScreen.APPS)))
        val launcher = launcherOf(controller)
        val request = checkNotNull(launcher.state.value.request)
        assertEquals(RemoteAction.OpenScreen(SygixScreen.APPS), request.action)
        controller.recreate()
        assertEquals(request, launcherOf(controller).state.value.request)
        launcherOf(controller).actions.requestHandled(request)
        controller.recreate()
        assertNull(launcherOf(controller).state.value.request)
        controller.deliverFromBackground(intents.request(RemoteAction.ResumeWatching))
        assertEquals(RemoteAction.ResumeWatching, launcherOf(controller).state.value.request?.action)
        controller.deliverInFront(intents.home(wasForeground = false))
        assertEquals(RemoteAction.ResumeWatching, launcherOf(controller).state.value.request?.action)
    }

    @Test
    fun `leaving SygixOs drops the request that still waits`() {
        val controller = launch()
        controller.deliverFromBackground(intents.request(RemoteAction.ResumeWatching))
        assertEquals(RemoteAction.ResumeWatching, launcherOf(controller).state.value.request?.action)
        controller.pause()
        assertEquals(RemoteAction.ResumeWatching, launcherOf(controller).state.value.request?.action)
        controller.stop()
        assertNull(launcherOf(controller).state.value.request)
    }

    @Test
    fun `onboarding waits for the tv programs permission answer`() {
        app.awaitOnMain { prefs.setBootStartEnabled(true, null) }
        val controller = launch(grant = false)
        val launcher = launcherOf(controller)
        launcher.onStartupFinished()
        app.awaitOnMain { launcher.state.first { it.bootEnabled } }
        assertFalse(launcher.state.value.guideShown)
        val request = shadowOf(controller.get()).lastRequestedPermission
        assertNotNull(request)
        controller.get().activityResultRegistry.dispatchResult(request.requestCode, false)
        app.awaitOnMain { launcher.state.first { it.guideShown } }
    }

    private companion object {
        const val READ_TV_LISTINGS = "android.permission.READ_TV_LISTINGS"
    }
}
