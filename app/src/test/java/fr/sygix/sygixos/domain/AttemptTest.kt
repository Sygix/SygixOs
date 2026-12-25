/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AttemptTest {
    @Test
    fun `a value is a success`() = runTest {
        assertEquals(Result.success(3), attempt { 3 })
    }

    @Test
    fun `an error is a failure`() = runTest {
        val error = IOException("unavailable")
        assertSame(error, attempt { throw error }.exceptionOrNull())
    }

    @Test
    fun `a deadline set inside the block is a failure`() = runTest {
        assertTrue(attempt { withTimeout(10) { awaitCancellation() } }.exceptionOrNull() is TimeoutCancellationException)
    }

    @Test
    fun `a deadline set around the call stops the caller`() = runTest {
        var outcome: Result<Unit>? = null
        val error = runCatching { withTimeout(10) { outcome = attempt { awaitCancellation() } } }.exceptionOrNull()
        assertTrue(error is TimeoutCancellationException)
        assertNull(outcome)
    }

    @Test
    fun `a cancelled caller stops even when the block fails with another error`() = runTest {
        for (disguise in listOf<(CancellationException) -> Exception>({ it }, { IOException(it) })) {
            var outcome: Result<Unit>? = null
            val caller = launch {
                outcome = attempt { try { awaitCancellation() } catch (cancelled: CancellationException) { throw disguise(cancelled) } }
            }
            runCurrent()
            caller.cancel()
            caller.join()
            assertTrue(caller.isCancelled)
            assertNull(outcome)
        }
    }

    @Test
    fun `a cancellation thrown by the block is not an error`() = runTest {
        var outcome: Result<Unit>? = null
        val caller = launch { outcome = attempt { throw CancellationException("stopped") } }
        caller.join()
        assertTrue(caller.isCancelled)
        assertNull(outcome)
    }
}
