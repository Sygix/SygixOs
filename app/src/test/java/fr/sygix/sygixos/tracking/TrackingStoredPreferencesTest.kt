/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.ui.settings.SettingsHarness
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TrackingStoredPreferencesTest {
    private val harness = SettingsHarness()
    private val stored = TrackingPreferencesFixture()
    private var readable = false

    @After
    fun clear() = harness.clear()

    private fun <T> Flow<T>.whenReadable(): Flow<T> = flow {
        if (!readable) throw IOException("unavailable")
        emitAll(this@whenReadable)
    }

    private fun TestScope.runtime(dispatcher: CoroutineDispatcher) = TrackingRuntime(
        ApplicationProvider.getApplicationContext(), harness.repo, CoroutineScope(backgroundScope.coroutineContext + dispatcher), io = dispatcher,
        transport = TrackingTransport { throw IOException("offline") },
        sessionStore = object : TrackingSessionStore {
            override suspend fun read(): String? = null
            override suspend fun write(token: String?) = Unit
        },
        preferences = object : TrackingSettingsStore by stored {
            override val country = stored.country.whenReadable()
            override val players = stored.players.whenReadable()
            override val provider = stored.provider.whenReadable()
        },
        clock = { testScheduler.currentTime }, parserDispatcher = dispatcher, configurationFile = null, identityFile = null,
    )

    @Test
    fun `preferences that cannot be read at first are followed once they can`() = runTest {
        stored.selectProvider("trakt")
        val runtime = runtime(UnconfinedTestDispatcher(testScheduler))
        runCurrent()
        val shared = listOf(stored.provider, stored.country, stored.players)
        assertEquals(listOf(0, 0, 0), shared.map { it.subscriptionCount.value })
        assertEquals("betaseries", runtime.selectedProvider.value)
        readable = true
        advanceTimeBy(1_001)
        assertEquals(listOf(1, 1, 2), shared.map { it.subscriptionCount.value })
        assertEquals("trakt", runtime.selectedProvider.value)
    }

    @Test
    fun `a screen opened while the country cannot be read shows it once it can`() = runTest {
        stored.confirmCountry("BE")
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val viewModel = TrackingViewModel(runtime(dispatcher)) {}
        try {
            runCurrent()
            assertNull(viewModel.state.value.country)
            readable = true
            advanceTimeBy(1_001)
            assertEquals("BE", viewModel.state.value.country)
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
