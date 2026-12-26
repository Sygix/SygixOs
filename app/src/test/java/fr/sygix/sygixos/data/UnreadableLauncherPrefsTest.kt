/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.domain.LauncherSystemController
import fr.sygix.sygixos.domain.LauncherSystemGateway
import fr.sygix.sygixos.domain.RemovedUpNextContent
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.domain.UpNextController
import fr.sygix.sygixos.domain.UpNextSource
import fr.sygix.sygixos.domain.items
import fr.sygix.sygixos.model.SystemControlState
import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.model.UpNextItem
import fr.sygix.sygixos.model.UpNextSourceEntry
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UnreadableLauncherPrefsTest {
    private class Store : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private object Gateway : LauncherSystemGateway {
        override fun accessibilityState() = SystemControlState.INACTIVE
        override fun overlayState() = SystemControlState.INACTIVE
        override fun bootCount() = 7
        override fun openAccessibility() = true
        override fun openOverlay() = true
    }

    private val stored = Store()
    private var readable = false
    private val prefs = LauncherPrefs(object : DataStore<Preferences> by stored {
        override val data = flow {
            if (!readable) throw IOException("unavailable")
            emitAll(stored.data)
        }
    })

    private fun TestScope.controller() =
        LauncherSystemController(prefs.followedSystem(), Gateway, backgroundScope, UnconfinedTestDispatcher(testScheduler)).apply {
            onStartupFinished()
            onPermissionFinished()
        }

    private fun TestScope.becomeReadable() {
        readable = true
        advanceTimeBy(1_001)
        runCurrent()
    }

    @Test fun aRemovedTitleNeverComesBackAfterAFailedFirstRead() = runTest {
        val removed = UpNextItem(1, UpNextSourceEntry("com.films"), UpNextContentType.MOVIE, "Removed")
        val kept = UpNextItem(2, UpNextSourceEntry("com.films"), UpNextContentType.MOVIE, "Kept")
        val content = RemovedUpNextContent(UpNextContentKey.of(removed), "Removed", listOf("com.films"), null, 5L)
        LauncherPrefs(stored).addRemoved(content)
        val source = object : UpNextSource {
            override suspend fun load() = Result.success(listOf(removed, kept))
            override fun changes(): Flow<Unit> = emptyFlow()
        }
        val apps = AppCatalogRepository(InstalledAppsSource(ApplicationProvider.getApplicationContext()), prefs)
        val controller = UpNextController(source, apps.upNextVisible, apps.upNextPosition, apps.disabledSources, backgroundScope, prefs)
        val shown = mutableListOf<List<Long>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { controller.state.collect { state -> shown += state.items.map { it.id } } }
        controller.refresh()
        runCurrent()
        assertEquals(setOf(emptyList<Long>()), shown.toSet())
        becomeReadable()
        assertEquals(setOf(emptyList(), listOf(2L)), shown.toSet())
        prefs.restoreRemoved(content.key)
        runCurrent()
        assertEquals(setOf(1L, 2L), controller.state.value.items.map { it.id }.toSet())
    }

    @Test fun aSetupAlreadySeenIsNotShownAgainAndTheStoredChoicesAreFollowed() = runTest {
        LauncherPrefs(stored).apply {
            markLauncherGuideSeen()
            setBootStartEnabled(true, 7)
        }
        val controller = controller()
        runCurrent()
        assertFalse(controller.state.value.guideShown)
        assertFalse(controller.state.value.bootEnabled)
        becomeReadable()
        assertFalse(controller.state.value.guideShown)
        assertTrue(controller.state.value.bootEnabled)
        LauncherPrefs(stored).setBootStartEnabled(false, 7)
        runCurrent()
        assertFalse(controller.state.value.bootEnabled)
    }

    @Test fun aSetupNeverSeenIsShownOnceTheStoredChoicesAreRead() = runTest {
        val controller = controller()
        runCurrent()
        assertFalse(controller.state.value.guideShown)
        controller.openGuide()
        assertTrue(controller.state.value.guideShown)
        controller.closeGuide()
        assertFalse(controller.state.value.guideShown)
        becomeReadable()
        assertTrue(controller.state.value.guideShown)
    }
}
