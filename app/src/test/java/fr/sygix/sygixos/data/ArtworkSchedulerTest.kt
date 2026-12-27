/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.StuckTestGuard
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ArtworkSchedulerTest {
    @get:Rule val guard = StuckTestGuard()
    private val timer = ManualArtworkTimer()

    private fun scheduler(parallelism: Int = 3) = ArtworkScheduler(parallelism, executors = timer.executors(parallelism))

    @Test fun `provider queries and the image index share one pool whose idle threads stop and which survives a closed scheduler`() {
        assertSame(ArtworkExecutors.Shared, ProviderQueries.Shared.workers.executors)
        assertSame(ArtworkExecutors.Shared, ArtworkScheduler().executors)
        val workers = ArtworkExecutors.Shared.workers as java.util.concurrent.ThreadPoolExecutor
        assertEquals(6, workers.maximumPoolSize)
        assertTrue(workers.allowsCoreThreadTimeOut())
        ArtworkScheduler().close()
        assertFalse(workers.isShutdown)
    }

    @Test fun `thirty queued images do not consume their request timeout before starting`() = runBlocking {
        scheduler().use { scheduler ->
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            val first = async(start = CoroutineStart.UNDISPATCHED) {
                scheduler.run("app", 5_000) { entered.countDown(); release.await(); 0 }
            }
            entered.await()
            val queued = (1..30).map { n -> async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app", 50) { n } } }
            try {
                timer.awaitScheduled(1)
                timer.advance(1_000)
                assertTrue(queued.none { it.isCompleted })
                release.countDown()
                assertEquals((1..30).toList(), queued.map { it.await().getOrThrow() })
            } finally { release.countDown() }
            assertEquals(0, first.await().getOrThrow())
        }
    }

    @Test fun `visible work precedes prevalidation and an abandoned queued request is never read`() = runBlocking {
        scheduler().use { scheduler ->
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            val order = java.util.concurrent.CopyOnWriteArrayList<String>()
            try {
                val first = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app", 5_000) { entered.countDown(); release.await() } }
                entered.await()
                val ahead = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app", 1_000, priority = false) { order += "prevalidation" } }
                val cancelled = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app", 1_000) { error("Abandoned work started") } }
                val visible = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app", 1_000) { order += "visible" } }
                cancelled.cancel()
                cancelled.join()
                release.countDown()
                first.await()
                ahead.await().getOrThrow()
                visible.await().getOrThrow()
                assertEquals(listOf("visible", "prevalidation"), order)
            } finally { release.countDown() }
        }
    }

    @Test fun `four apps respect the global bound and a queued app precedes another image from the released app`() = runBlocking {
        scheduler(3).use { scheduler ->
            val entered = CountDownLatch(3)
            val releaseA = CountDownLatch(1)
            val releaseOthers = CountDownLatch(1)
            val order = java.util.concurrent.CopyOnWriteArrayList<String>()
            val started = (1..3).map { index -> async(start = CoroutineStart.UNDISPATCHED) {
                scheduler.run("app$index", 3_000) {
                    entered.countDown()
                    if (index == 1) releaseA.await() else releaseOthers.await()
                    index
                }
            } }
            val sameApp = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app1", 3_000) { order += "app1"; 1 } }
            val fourth = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app4", 3_000) { order += "app4"; 4 } }
            try {
                entered.await()
                assertTrue(order.isEmpty())
                releaseA.countDown()
                assertEquals(4, fourth.await().getOrThrow())
                assertEquals(1, sameApp.await().getOrThrow())
                assertEquals(listOf("app4", "app1"), order)
            } finally { releaseA.countDown(); releaseOthers.countDown() }
            started.forEach { assertTrue(it.await().isSuccess) }
        }
    }

    @Test fun `a full queue refuses new work without reading it`() = runBlocking {
        ArtworkScheduler(parallelism = 1, capacity = 2, executors = timer.executors(1)).use { scheduler ->
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            try {
                val running = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app", 5_000) { entered.countDown(); release.await(); 0 } }
                entered.await()
                val queued = (1..2).map { n -> async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("app", 5_000) { n } } }
                var read = false
                assertTrue(scheduler.run("app", 5_000) { read = true }.exceptionOrNull() is ArtworkBusyException)
                assertFalse(read)
                release.countDown()
                assertEquals(listOf(1, 2), queued.map { it.await().getOrThrow() })
                assertEquals(0, running.await().getOrThrow())
            } finally { release.countDown() }
        }
    }

    @Test fun `an abandoned running read is cancelled and keeps its app out until it returns`() = runBlocking {
        scheduler(2).use { scheduler ->
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            val cancelled = CountDownLatch(1)
            try {
                val running = async(start = CoroutineStart.UNDISPATCHED) {
                    scheduler.run("stuck", 5_000, cancel = { cancelled.countDown() }) { entered.countDown(); release.await(); "late" }
                }
                entered.await()
                running.cancelAndJoin()
                cancelled.await()
                var reopened = false
                assertTrue(scheduler.run("stuck", 1_000) { reopened = true }.exceptionOrNull() is ArtworkBusyException)
                assertFalse(reopened)
            } finally { release.countDown() }
        }
    }

    @Test fun `blocked app times out without releasing its physical slot`() = runBlocking {
        scheduler(2).use { scheduler ->
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            try {
                val blocked = async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("blocked", 100) { entered.countDown(); release.await(); "late" } }
                entered.await()
                assertEquals("ready", scheduler.run("healthy", 1_000) { "ready" }.getOrThrow())
                timer.awaitScheduled(1)
                timer.advance(100)
                assertTrue(blocked.await().exceptionOrNull() is TimeoutException)
                var reopened = false
                val again = scheduler.run("blocked", 100) { reopened = true; "bad" }
                assertTrue(again.exceptionOrNull() is ArtworkBusyException)
                assertFalse(reopened)
            } finally { release.countDown() }
        }
    }

    @Test fun `blocking cancellation cannot stop later deadlines`() = runBlocking {
        scheduler(3).use { scheduler ->
            val entered = CountDownLatch(3)
            val release = CountDownLatch(1)
            try {
                val jobs = (1..3).map { app -> async(start = CoroutineStart.UNDISPATCHED) { scheduler.run("$app", 100, cancel = { release.await() }) { entered.countDown(); release.await() } } }
                entered.await()
                timer.awaitScheduled(3)
                timer.advance(100)
                jobs.forEach { assertTrue(it.await().exceptionOrNull() is TimeoutException) }
                assertTrue(scheduler.run("fourth", 100) { error("must not start") }.exceptionOrNull() is ArtworkBusyException)
            } finally { release.countDown() }
        }
    }
}
