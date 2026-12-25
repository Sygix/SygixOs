/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class StoredReadsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a stored file that cannot be read at first is read again`() = runTest {
        val file = folder.newFolder("settings.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        assertTrue(runCatching { store.data.first() }.exceptionOrNull() is IOException)
        val shared = store.data.retryingReads().stateIn<Preferences?>(backgroundScope, SharingStarted.Eagerly, null)
        runCurrent()
        assertNull(shared.value)
        assertTrue(file.delete())
        advanceTimeBy(1_001)
        assertNotNull(shared.value)
    }

    @Test
    fun `reads that keep failing are spaced out up to a minute`() = runTest {
        val reads = mutableListOf<Long>()
        flow {
            reads += currentTime
            if (reads.size < 9) throw IOException("unavailable")
            emit(Unit)
        }.retryingReads().first()
        assertEquals(listOf(1L, 2, 4, 8, 16, 32, 60, 60), reads.zipWithNext { from, to -> (to - from) / 1_000 })
    }

    @Test
    fun `a damaged file and a programming error are not read again`() = runTest {
        for (error in listOf(CorruptionException("damaged"), IllegalStateException("bug"))) {
            var reads = 0
            val outcome = runCatching { flow<Unit> { reads++; throw error }.retryingReads().first() }
            assertSame(error, outcome.exceptionOrNull())
            assertEquals(1, reads)
        }
    }
}
