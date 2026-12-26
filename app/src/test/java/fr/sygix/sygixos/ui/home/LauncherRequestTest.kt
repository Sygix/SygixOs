/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.Coil
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.core.designsystem.Motion
import fr.sygix.sygixos.core.designsystem.SygixOsTheme
import fr.sygix.sygixos.data.AppArtworkSource
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.data.ClockSource
import fr.sygix.sygixos.data.FakeInstalledApps
import fr.sygix.sygixos.data.FakeUpdateController
import fr.sygix.sygixos.data.HeroRepository
import fr.sygix.sygixos.data.LauncherPrefs
import fr.sygix.sygixos.data.VisualValidator
import fr.sygix.sygixos.domain.HeroContentProvider
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.StartupSession
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.UpNextOpener
import fr.sygix.sygixos.domain.UpNextSource
import fr.sygix.sygixos.inlineDataStore
import fr.sygix.sygixos.model.HeroItem
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.model.UpNextItem
import fr.sygix.sygixos.model.UpNextSourceEntry
import fr.sygix.sygixos.ui.settings.AppsViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class LauncherRequestTest : RemoteKeys {
    private val scheduler = TestCoroutineScheduler()

    @get:Rule(order = 0)
    val mainDispatcher = MainDispatcherRule(UnconfinedTestDispatcher(scheduler))

    @get:Rule(order = 1)
    override val compose = createAndroidComposeRule<ComponentActivity>(StandardTestDispatcher(scheduler))

    @get:Rule(order = 2)
    val viewModels = LauncherViewModelRule()

    @Before
    fun offlineImages() = Coil.setImageLoader(UnreachableImageLoader())

    @After
    fun resetImageLoader() = Coil.reset()

    private val restoration by lazy { StateRestorationTester(compose) }
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val opened = mutableListOf<String>()
    private lateinit var launcher: LauncherSystemViewModel

    private class Row(var titles: List<String> = listOf("Film", "Série"), val failure: Exception? = null, loading: Boolean = false) : UpNextSource {
        var loaded = CompletableDeferred<Unit>().apply { if (!loading) complete(Unit) }

        override suspend fun load(): Result<List<UpNextItem>> {
            val found = titles
            loaded.await()
            return failure?.let { Result.failure(it) } ?: Result.success(found.mapIndexed { index, title ->
                UpNextItem(index + 1L, UpNextSourceEntry("com.source$index", "Source"), UpNextContentType.MOVIE, title)
            })
        }

        override fun changes() = emptyFlow<Unit>()
    }

    private fun launch(row: Row = Row(), enabled: Boolean = true, coldStart: Boolean = false, appCount: Int = 30, toAdd: List<TvApp> = emptyList()) {
        val nothing = object : HeroContentProvider {
            override suspend fun load() = emptyList<HeroItem>()
        }
        val home = runBlocking {
            val prefs = LauncherPrefs(inlineDataStore())
            prefs.setUpNextVisible(enabled)
            val installed = FakeInstalledApps(*Array(appCount) { app("com.app$it", "App %02d".format(it)) }, *toAdd.toTypedArray())
            val apps = AppCatalogRepository(installed, prefs, mainDispatcher.dispatcher)
            apps.refreshApps()
            mainDispatcher.track(HomeViewModel(
                apps = apps,
                hero = HeroRepository(nothing, nothing),
                artwork = AppArtworkSource(context.packageManager, mainDispatcher.dispatcher),
                validator = VisualValidator(context, dispatcher = mainDispatcher.dispatcher),
                clockSource = object : ClockSource {
                    override fun current() = ""
                    override fun time() = emptyFlow<String>()
                },
                updates = FakeUpdateController(),
                session = StartupSession().apply { if (!coldStart) claimColdStart() },
                motion = FakeMotionSource(),
                mascot = FakeMascotSource(),
                startupClock = { scheduler.currentTime },
                startupDispatcher = mainDispatcher.dispatcher,
                upNextSource = row,
                upNextOpener = UpNextOpener { item, _ -> opened += item.title; true },
                io = mainDispatcher.dispatcher,
            ))
        }
        home.refreshUpNext()
        launcher = viewModels.create(started = false)
        restoration.setContent {
            CompositionLocalProvider(fr.sygix.sygixos.ui.LocalBackgroundDispatcher provides mainDispatcher.dispatcher) {
                SygixOsTheme { HomeScreen(home, glassBlur = false, launcher = launcher) }
            }
        }
        compose.waitForIdle()
    }

    private fun request(action: RemoteAction) {
        compose.runOnIdle { launcher.onRequest(action) }
        compose.waitForIdle()
    }

    private fun request(screen: SygixScreen) = request(RemoteAction.OpenScreen(screen))

    private fun requestWhileLoading(action: RemoteAction, millis: Long = 1_000) {
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { launcher.onRequest(action) }
        compose.mainClock.advanceTimeBy(millis)
        assertEquals(action, launcher.state.value.request?.action)
        compose.mainClock.autoAdvance = true
    }

    private fun assertFocused(tag: String) {
        compose.onNodeWithTag(tag).assertIsFocused()
        assertNull(launcher.state.value.request)
    }

    private fun assertShown(screen: SygixScreen) {
        assertFocused(when (screen) {
            SygixScreen.HOME -> HERO
            SygixScreen.UP_NEXT -> FIRST_CARD
            SygixScreen.APPS -> FIRST_APP
            SygixScreen.SETTINGS -> "settings-category-SOURCES"
        })
        (listOf("app-menu", "add-app-panel", "upnext-menu", "move-banner", "setting-upnext-position-list") + listOfNotNull("settings-screen".takeIf { screen != SygixScreen.SETTINGS }))
            .forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
    }

    private fun openHomeScreenSettings() {
        request(SygixScreen.SETTINGS)
        repeat(2) { press(Key.DirectionDown) }
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        compose.onNodeWithTag("setting-upnext-position-list").assertExists()
    }

    private fun openCardMenu() {
        request(SygixScreen.UP_NEXT)
        press(Key.DirectionRight)
        press(Key.Menu)
        compose.onNodeWithTag("upnext-menu").assertExists()
    }

    private fun goToLastApp() {
        request(SygixScreen.APPS)
        repeat(8) { press(Key.DirectionDown) }
        compose.onNodeWithTag(FIRST_APP).assertIsNotDisplayed()
    }

    private fun openAddPanel() {
        goToLastApp()
        assertFocused("add-app-tile")
        press(Key.DirectionCenter)
        compose.onNodeWithTag("add-app-panel").assertExists()
    }

    @Test
    fun `each screen opens from anywhere with settings and overlays closed`() {
        launch(toAdd = listOf(phoneApp("Phone")))
        val places = listOf({ request(SygixScreen.HOME) }, ::goToLastApp, ::openHomeScreenSettings, ::openCardMenu, ::openAddPanel)
        for (screen in SygixScreen.entries) for (place in places) {
            place()
            request(screen)
            assertShown(screen)
        }
    }

    @Test
    fun `the apps of the settings are read only once the settings are open`() {
        val missing = viewModelFactory { initializer<AppsViewModel> { error("not created") } }
        fun created() = compose.runOnIdle { runCatching { ViewModelProvider(compose.activity, missing)[AppsViewModel::class.java] }.isSuccess }
        launch()
        request(SygixScreen.APPS)
        assertFalse(created())
        request(SygixScreen.SETTINGS)
        assertTrue(created())
    }

    @Test
    fun `without any app the apps open on the tile that adds one`() {
        launch(appCount = 0, toAdd = listOf(phoneApp("Phone")))
        request(SygixScreen.APPS)
        assertFocused("add-app-tile")
    }

    @Test
    fun `a request made before or during the splash runs once after it`() {
        launch(coldStart = true)
        request(SygixScreen.APPS)
        compose.onNodeWithTag("startup-splash").assertExists()
        assertEquals(RemoteAction.OpenScreen(SygixScreen.APPS), launcher.state.value.request?.action)
        compose.mainClock.advanceTimeBy(Motion.SPLASH_CAP_MS + Motion.SPLASH_FADE_MS)
        compose.waitForIdle()
        compose.onNodeWithTag("startup-splash").assertDoesNotExist()
        assertShown(SygixScreen.APPS)
    }

    @Test
    fun `a recreated screen never runs a request again`() {
        launch()
        request(RemoteAction.ResumeWatching)
        request(SygixScreen.UP_NEXT)
        assertShown(SygixScreen.UP_NEXT)
        compose.runOnIdle { launcher.onHome() }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertFocused(HERO)
        assertEquals(listOf("Film"), opened)
    }

    @Test
    fun `a request waiting for the row runs once when the screen is recreated meanwhile`() {
        val row = Row(loading = true)
        launch(row)
        requestWhileLoading(RemoteAction.ResumeWatching)
        assertEquals(emptyList<String>(), opened)
        val first = row.loaded
        row.loaded = CompletableDeferred(Unit)
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        first.complete(Unit)
        compose.waitForIdle()
        assertEquals(listOf("Film"), opened)
        assertNull(launcher.state.value.request)
    }

    @Test
    fun `up next opens the home when the row is empty`() {
        launch(Row(titles = emptyList()))
        assertHomeInstead()
    }

    @Test
    fun `up next opens the home when the row is disabled`() {
        launch(enabled = false)
        assertHomeInstead()
    }

    @Test
    fun `up next opens the home when the row is in error`() {
        launch(Row(failure = IOException()))
        assertHomeInstead()
    }

    private fun assertHomeInstead() {
        for (action in listOf(RemoteAction.OpenScreen(SygixScreen.UP_NEXT), RemoteAction.ResumeWatching)) {
            openSettingsPage()
            request(action)
            assertShown(SygixScreen.HOME)
        }
        assertEquals(emptyList<String>(), opened)
    }

    private fun openSettingsPage() {
        request(SygixScreen.SETTINGS)
        compose.onNodeWithTag("settings-screen").assertExists()
    }

    @Test
    fun `up next opens the home when the row is still loading after three seconds`() {
        val row = Row(loading = true)
        launch(row)
        for (action in listOf(RemoteAction.OpenScreen(SygixScreen.UP_NEXT), RemoteAction.ResumeWatching)) {
            openSettingsPage()
            requestWhileLoading(action, millis = 2_900)
            compose.mainClock.advanceTimeBy(200)
            compose.waitForIdle()
            assertShown(SygixScreen.HOME)
        }
        row.loaded.complete(Unit)
        compose.waitForIdle()
        assertFocused(HERO)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun `a slow row is shown as soon as it is loaded`() {
        val row = Row(loading = true)
        launch(row)
        requestWhileLoading(RemoteAction.OpenScreen(SygixScreen.UP_NEXT))
        row.loaded.complete(Unit)
        compose.waitForIdle()
        assertShown(SygixScreen.UP_NEXT)
    }

    @Test
    fun `resuming closes the overlays and opens the first program the row has now`() {
        val row = Row()
        launch(row)
        openCardMenu()
        row.titles = listOf("Épisode suivant", "Film")
        request(RemoteAction.ResumeWatching)
        compose.onNodeWithTag("upnext-menu").assertDoesNotExist()
        assertEquals(listOf("Épisode suivant"), opened)
        assertNull(launcher.state.value.request)
    }

    @Test
    fun `home pressed while the row loads drops the request`() {
        val row = Row(loading = true)
        launch(row)
        requestWhileLoading(RemoteAction.ResumeWatching)
        compose.runOnIdle { launcher.onHome() }
        compose.waitForIdle()
        row.loaded.complete(Unit)
        compose.waitForIdle()
        assertFocused(HERO)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun `leaving SygixOs while the row loads opens nothing over the next app`() {
        val row = Row(loading = true)
        launch(row)
        requestWhileLoading(RemoteAction.ResumeWatching)
        compose.runOnIdle {
            launcher.onLeft()
            row.loaded.complete(Unit)
        }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), opened)
        request(RemoteAction.ResumeWatching)
        assertEquals(listOf("Film"), opened)
    }

    @Test
    fun `the same button pressed again starts its own wait and opens once`() {
        val row = Row(loading = true)
        launch(row)
        requestWhileLoading(RemoteAction.ResumeWatching, millis = 2_000)
        requestWhileLoading(RemoteAction.ResumeWatching, millis = 2_000)
        row.loaded.complete(Unit)
        compose.waitForIdle()
        assertEquals(listOf("Film"), opened)
        assertNull(launcher.state.value.request)
    }

    @Test
    fun `applications opens the home when the grid is empty`() {
        launch(appCount = 0)
        request(SygixScreen.APPS)
        assertShown(SygixScreen.HOME)
    }

    private companion object {
        const val HERO = "zone-hero"
        const val FIRST_CARD = "upnext-card-com.source0:1"
        const val FIRST_APP = "app-tile-com.app0"
    }
}
