/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.Coil
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.RemoteKeys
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
import fr.sygix.sygixos.domain.PackageChange
import fr.sygix.sygixos.domain.StartupSession
import fr.sygix.sygixos.inlineDataStore
import fr.sygix.sygixos.model.HeroItem
import fr.sygix.sygixos.ui.AppUninstaller
import fr.sygix.sygixos.ui.LocalBackgroundDispatcher
import fr.sygix.sygixos.ui.hero.FakeVideo
import fr.sygix.sygixos.ui.hero.HeroVideoFactory
import fr.sygix.sygixos.ui.hero.LocalHeroVideoFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class UninstallFromHomeTest : RemoteKeys {
    private val scheduler = TestCoroutineScheduler()

    @get:Rule(order = 0)
    val mainDispatcher = MainDispatcherRule(UnconfinedTestDispatcher(scheduler))

    @get:Rule(order = 1)
    override val compose = createAndroidComposeRule<ComponentActivity>(StandardTestDispatcher(scheduler))

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val installed = FakeInstalledApps(*Array(33) { app(packageOf(it), "App %02d".format(it)) })
    private val changes = MutableSharedFlow<PackageChange>()
    private val video = FakeVideo()
    private lateinit var uninstaller: AppUninstaller

    @Before
    fun offlineImages() = Coil.setImageLoader(UnreachableImageLoader())

    @After
    fun resetImageLoader() = Coil.reset()

    @Before
    fun launch() {
        val clip = HeroItem(id = PROGRAM, title = "Programme", videoUrl = "https://example.invalid/v1.mp4", sourcePackage = packageOf(0))
        val home = runBlocking {
            val prefs = LauncherPrefs(inlineDataStore())
            val apps = AppCatalogRepository(installed, prefs, mainDispatcher.dispatcher, changes)
            uninstaller = AppUninstaller(CoroutineScope(mainDispatcher.dispatcher), apps::refreshApp)
            apps.refreshApps()
            repeat(3) { apps.togglePin(packageOf(it)) }
            mainDispatcher.track(HomeViewModel(
                apps = apps,
                hero = HeroRepository(programs(clip), programs()),
                artwork = AppArtworkSource(context.packageManager, mainDispatcher.dispatcher),
                validator = VisualValidator(context, dispatcher = mainDispatcher.dispatcher),
                clockSource = object : ClockSource {
                    override fun current() = ""
                    override fun time() = emptyFlow<String>()
                },
                updates = FakeUpdateController(),
                session = StartupSession().apply { claimColdStart() },
                motion = FakeMotionSource(),
                mascot = FakeMascotSource(),
                startupClock = { scheduler.currentTime },
                startupDispatcher = mainDispatcher.dispatcher,
                io = mainDispatcher.dispatcher,
            ))
        }
        home.refreshHero()
        compose.setContent {
            CompositionLocalProvider(
                LocalBackgroundDispatcher provides mainDispatcher.dispatcher,
                LocalHeroVideoFactory provides HeroVideoFactory { _, _, _ -> video },
            ) {
                SygixOsTheme { HomeScreen(home, glassBlur = false, onUninstall = { uninstaller.request(compose.activity, it) }) }
            }
        }
        compose.runOnIdle { video.render(PROGRAM) }
        compose.waitForIdle()
        assertTrue(video.playing)
    }

    private fun programs(vararg items: HeroItem) = object : HeroContentProvider {
        override suspend fun load() = items.toList()
    }

    private fun goToDock() {
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        assertFocused(1, DOCK)
    }

    private fun goToDeepRow() {
        repeat(6) { press(Key.DirectionDown) }
        press(Key.DirectionRight)
    }

    private fun tile(app: Int, zone: String) = compose.onNode(hasTestTag("app-tile-${packageOf(app)}") and hasAnyAncestor(hasTestTag(zone)))

    private fun assertFocused(app: Int, zone: String = GRID) = tile(app, zone).assertIsFocused()

    private fun chooseUninstall(zone: String = GRID) {
        compose.hold(zone)
        repeat(4) { press(Key.DirectionDown) }
        compose.onNodeWithTag("menu-action-uninstall").assertIsFocused()
        press(Key.DirectionCenter)
        compose.onNodeWithTag("app-menu").assertDoesNotExist()
    }

    private fun assertOnlyRequestIsFor(app: Int) {
        val request = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_DELETE, request.action)
        assertEquals("package:${packageOf(app)}", request.dataString)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    private fun leaveAndComeBack(during: Lifecycle.State, meanwhile: () -> Unit = {}) {
        compose.activityRule.scenario.moveToState(during)
        meanwhile()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.runOnIdle { uninstaller.onReturn() }
        compose.waitForIdle()
    }

    private fun announceChangeOf(app: Int) {
        runBlocking { changes.emit(PackageChange.One(packageOf(app))) }
        scheduler.runCurrent()
    }

    private fun assertGone(app: Int) = compose.onAllNodesWithTag("app-tile-${packageOf(app)}").assertCountEquals(0)

    @Test
    fun `cancelling from a deep row comes back to the same tile, at the same height, without any video`() {
        goToDeepRow()
        assertFocused(DEEP)
        val before = tile(DEEP, GRID).fetchSemanticsNode().positionInRoot
        val prepared = video.prepared.toList()
        for (during in PausedThenStopped) {
            chooseUninstall()
            assertOnlyRequestIsFor(DEEP)
            leaveAndComeBack(during)
            assertFocused(DEEP)
            assertEquals(before, tile(DEEP, GRID).fetchSemanticsNode().positionInRoot)
            assertFalse(video.playing)
            assertEquals(prepared, video.prepared)
            compose.onNodeWithTag("startup-splash").assertDoesNotExist()
        }
        assertNull(ShadowToast.getLatestToast())
    }

    @Test
    fun `cancelling from the dock comes back to the same tile and the same program`() {
        goToDock()
        for (during in PausedThenStopped) {
            chooseUninstall(DOCK)
            assertOnlyRequestIsFor(1)
            leaveAndComeBack(during)
            assertFocused(1, DOCK)
            assertTrue(video.playing)
            assertEquals(setOf(PROGRAM), video.prepared.toSet())
            compose.onNodeWithTag("startup-splash").assertDoesNotExist()
        }
        assertNull(ShadowToast.getLatestToast())
    }

    @Test
    fun `accepting from the grid gives the focus to the neighbour, whichever signal comes first`() {
        goToDeepRow()
        chooseUninstall()
        leaveAndComeBack(Lifecycle.State.CREATED) { installed.uninstall(packageOf(DEEP)) }
        assertGone(DEEP)
        assertFocused(DEEP + 1)
        chooseUninstall()
        leaveAndComeBack(Lifecycle.State.STARTED) {
            installed.uninstall(packageOf(DEEP + 1))
            announceChangeOf(DEEP + 1)
        }
        assertGone(DEEP + 1)
        assertFocused(DEEP + 2)
    }

    @Test
    fun `accepting from the dock gives the focus to the neighbour`() {
        goToDock()
        chooseUninstall(DOCK)
        leaveAndComeBack(Lifecycle.State.CREATED) { installed.uninstall(packageOf(1)) }
        assertGone(1)
        assertFocused(2, DOCK)
    }

    @Test
    fun `an app removed after the return keeps its tile until then and never moves a focus that is elsewhere`() {
        goToDeepRow()
        chooseUninstall()
        leaveAndComeBack(Lifecycle.State.CREATED)
        assertFocused(DEEP)
        installed.uninstall(packageOf(DEEP))
        announceChangeOf(DEEP)
        assertGone(DEEP)
        assertFocused(DEEP + 1)
        chooseUninstall()
        leaveAndComeBack(Lifecycle.State.CREATED)
        press(Key.DirectionRight)
        assertFocused(DEEP + 2)
        installed.uninstall(packageOf(DEEP + 1))
        announceChangeOf(DEEP + 1)
        assertGone(DEEP + 1)
        assertFocused(DEEP + 2)
    }

    @Test
    fun `a request that cannot be opened shows the message and keeps the focus, from the dock and the grid`() {
        shadowOf(context as Application).checkActivities(true)
        goToDock()
        chooseUninstall(DOCK)
        assertEquals("Impossible de désinstaller App 01", ShadowToast.getTextOfLatestToast())
        assertFocused(1, DOCK)
        press(Key.DirectionLeft)
        repeat(5) { press(Key.DirectionDown) }
        press(Key.DirectionRight)
        chooseUninstall()
        assertEquals("Impossible de désinstaller App $DEEP", ShadowToast.getTextOfLatestToast())
        assertFocused(DEEP)
    }

    private companion object {
        const val PROGRAM = "v1"
        const val DEEP = 21
        const val DOCK = "zone-dock"
        const val GRID = "zone-grid"
        val PausedThenStopped = listOf(Lifecycle.State.STARTED, Lifecycle.State.CREATED)

        fun packageOf(app: Int) = "com.app$app"
    }
}
