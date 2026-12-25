/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil.disk.DiskCache
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.domain.ArtworkAge
import fr.sygix.sygixos.domain.ArtworkPolicy
import fr.sygix.sygixos.model.ProgramArtwork
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ArtworkBackgroundFailureTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()
    private val source = ProgramArtwork("app", listOf("content://fixture/poster"), "film", "preview-1", "film")
    private val pixels by lazy { artworkBytes() }

    private fun ArtworkDatabase.breakIndex() = openHelper.writableDatabase.execSQL("DROP TABLE program_images")

    private fun assertLogged(cause: String) =
        assertTrue(ShadowLog.getLogsForTag("ProgramArtwork").any { it.msg == "cause=$cause" && it.throwable is android.database.SQLException })

    @Test fun aBackgroundRefreshSurvivesADatabaseError() = runTest(main.dispatcher) {
        val reads = AtomicInteger()
        ArtworkFixture(folder.newFolder(), ImageBytesReader { _, _ -> reads.incrementAndGet(); pixels }, dispatcher = StandardTestDispatcher(testScheduler)).use { f ->
            f.repository.imageLoader = null
            assertNotNull(f.repository.resolve(source, ArtworkPolicy.Hero).first)
            f.now.addAndGet(ArtworkAge.FRESH_MS)
            assertNotNull(f.repository.resolve(source, ArtworkPolicy.Hero).first)
            f.db.breakIndex()
            runCurrent()
            assertEquals(2, reads.get())
            assertLogged("refresh-failed")
        }
    }

    @Test fun theExpiryTimerSurvivesADatabaseError() = runTest(main.dispatcher) {
        ArtworkFixture(folder.newFolder(), ImageBytesReader { _, _ -> pixels }, dispatcher = StandardTestDispatcher(testScheduler)).use { f ->
            f.repository.watch(source, ArtworkPolicy.Hero).use {
                assertNotNull(f.repository.resolve(source, ArtworkPolicy.Hero).first)
                advanceTimeBy(ArtworkRepository.SCHEDULE_DEBOUNCE_MS)
                runCurrent()
                f.db.breakIndex()
                f.now.addAndGet(ArtworkAge.FRESH_MS)
                advanceTimeBy(ArtworkAge.FRESH_MS)
                runCurrent()
                assertLogged("expiry-failed")
            }
        }
    }

    @Test fun theReturnToTheForegroundSurvivesADatabaseError() = runTest(main.dispatcher) {
        ArtworkFixture(folder.newFolder(), ImageBytesReader { _, _ -> pixels }, dispatcher = StandardTestDispatcher(testScheduler)).use { f ->
            f.repository.watch(source, ArtworkPolicy.Hero).use {
                assertNotNull(f.repository.resolve(source, ArtworkPolicy.Hero).first)
                f.db.breakIndex()
                f.repository.onForeground()
                runCurrent()
                assertLogged("foreground-failed")
            }
        }
    }

    @Test fun anIndexThatCannotBeOpenedDoesNotStopTheLauncher() = runTest(main.dispatcher) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, ArtworkDatabase::class.java).setQueryCoroutineContext(dispatcher).allowMainThreadQueries().build()
        db.breakIndex()
        ArtworkRepository(context, db, DiskCache.Builder().directory(folder.newFolder()).build(), ImageBytesReader { _, _ -> pixels },
            scheduler = ArtworkScheduler(executors = virtualExecutors(dispatcher)), io = dispatcher, decode = Dispatchers.Unconfined,
            scope = CoroutineScope(SupervisorJob() + dispatcher)).use {
            runCurrent()
            assertLogged("schedule-failed")
        }
    }
}
