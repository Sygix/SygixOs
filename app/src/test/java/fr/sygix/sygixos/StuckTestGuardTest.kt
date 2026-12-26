/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StuckTestGuardTest {
    private val alarms = mutableListOf<Runnable>()
    private val alarm = CompletableFuture<Unit>()
    private val guard = StuckTestGuard { alarms += it; alarm }

    private fun waitForEver(wait: () -> Unit) {
        guard.watch()
        thread { alarms.last().run() }
        wait()
    }

    @Test
    fun `a test waiting for ever fails with the line where it waits`() {
        for (wait in listOf({ CountDownLatch(1).await() }, { runBlocking { awaitCancellation() } })) {
            val failure = assertThrows(InterruptedException::class.java) { waitForEver(wait) }
            assertTrue(failure.stackTrace.any { it.methodName == "waitForEver" })
        }
    }

    @Test
    fun `a finished test is left alone`() {
        guard.watch()
        guard.release()
        assertTrue(alarm.isCancelled)
        alarms.single().run()
        assertFalse(Thread.interrupted())
    }

    @Test
    fun `every test with the application is watched`() {
        val app = ApplicationProvider.getApplicationContext<TestSygixOsApp>()
        assertTrue(app.guard.watching)
        app.onTerminate()
        assertFalse(app.guard.watching)
    }
}
