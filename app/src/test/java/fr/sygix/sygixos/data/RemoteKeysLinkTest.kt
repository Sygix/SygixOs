/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.RemoteKeysState
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteKeysLinkTest {
    private val api = FakeShizukuApi()

    private fun TestScope.link() = RemoteKeysLink(api, StandardTestDispatcher(testScheduler), now = { testScheduler.currentTime })

    private fun TestScope.started() = link().also { it.start(); runCurrent() }

    @Test fun nothingIsBoundBeforeStart() = runTest {
        val link = link()
        link.setFiltering(true)
        runCurrent()
        assertTrue(api.remoteKeys.isEmpty())
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
    }

    @Test fun connectionSendsTheCurrentFilter() = runTest {
        api.connectOnBind = false
        val link = started()
        link.setFiltering(true)
        runCurrent()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        api.remoteKeys.single().connect()
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        link.setFiltering(false)
        runCurrent()
        assertEquals(listOf(true, false), api.remoteKeys.single().filtering)
    }

    @Test fun startTwiceBindsOnce() = runTest {
        val link = started()
        link.start()
        runCurrent()
        assertEquals(1, api.remoteKeys.size)
    }

    @Test fun missingOrOutdatedOrUnauthorizedTsuyuIsNotBound() = runTest {
        api.binder = false
        val link = started()
        api.permission = false
        api.receive()
        runCurrent()
        api.permission = true
        api.apiVersion = 12
        api.answer(1, true)
        runCurrent()
        assertTrue(api.remoteKeys.isEmpty())
        api.apiVersion = 13
        api.answer(1, true)
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
    }

    @Test fun lostServiceIsReportedThenBoundAgainMoreAndMoreSlowly() = runTest {
        val link = started()
        link.setFiltering(true)
        runCurrent()
        api.remoteKeys.last().lose()
        runCurrent()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        assertTrue(api.remoteKeys.last().closed)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        assertEquals(listOf(true), api.remoteKeys.last().filtering)
        api.remoteKeys.last().lose()
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(2, api.remoteKeys.size)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(3, api.remoteKeys.size)
    }

    @Test fun stableConnectionForgetsEarlierLosses() = runTest {
        started()
        repeat(6) {
            api.remoteKeys.last().lose()
            advanceTimeBy(300_000)
        }
        assertEquals(7, api.remoteKeys.size)
        api.remoteKeys.last().lose()
        advanceTimeBy(1_001)
        assertEquals(8, api.remoteKeys.size)
        api.remoteKeys.last().lose()
        advanceTimeBy(1_999)
        assertEquals(8, api.remoteKeys.size)
        advanceTimeBy(2)
        assertEquals(9, api.remoteKeys.size)
    }

    @Test fun staleLossDoesNotCloseTheNewConnection() = runTest {
        val link = started()
        val first = api.remoteKeys.single()
        first.lose()
        advanceTimeBy(1_001)
        runCurrent()
        first.lose()
        first.refuse()
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        assertEquals(2, api.remoteKeys.size)
    }

    @Test fun stoppedTsuyuIsWaitedForThenBoundAtOnce() = runTest {
        val link = started()
        api.die()
        runCurrent()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        advanceTimeBy(600_000)
        assertEquals(1, api.remoteKeys.size)
        api.receive()
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
    }

    @Test fun unavailableServiceIsClosedAndNotTriedAgain() = runTest {
        api.remoteKeysStarts = { false }
        val link = started()
        assertEquals(RemoteKeysState.UNAVAILABLE, link.state.value)
        assertTrue(api.remoteKeys.single().closed)
        api.receive()
        link.start()
        advanceTimeBy(600_000)
        assertEquals(1, api.remoteKeys.size)
    }

    @Test fun aServiceThatEndsOnceIsNotUnavailableYet() = runTest {
        val link = started()
        api.remoteKeys.single().refuse()
        runCurrent()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        assertTrue(api.remoteKeys.single().closed)
    }

    @Test fun aServiceThatEndsOnceIsBoundAgain() = runTest {
        val link = started()
        link.setFiltering(true)
        api.remoteKeys.single().refuse()
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        assertEquals(2, api.remoteKeys.size)
        assertEquals(listOf(true), api.remoteKeys.last().filtering)
    }

    @Test fun aServiceThatEndsAgainWaitsForTheNextStart() = runTest {
        val link = started()
        api.remoteKeys.last().refuse()
        advanceTimeBy(1_001)
        api.remoteKeys.last().refuse()
        advanceTimeBy(600_000)
        api.receive()
        runCurrent()
        assertEquals(RemoteKeysState.UNAVAILABLE, link.state.value)
        assertEquals(2, api.remoteKeys.size)
        link.stop()
        link.start()
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        api.remoteKeys.last().refuse()
        advanceTimeBy(1_001)
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        assertEquals(4, api.remoteKeys.size)
    }

    @Test fun aTvThatRefusesIsAskedOncePerStart() = runTest {
        api.remoteKeysStarts = { false }
        val link = started()
        repeat(2) {
            assertEquals(RemoteKeysState.UNAVAILABLE, link.state.value)
            advanceTimeBy(600_000)
            assertEquals(it + 1, api.remoteKeys.size)
            link.stop()
            link.start()
            runCurrent()
        }
        assertEquals(RemoteKeysState.UNAVAILABLE, link.state.value)
        assertEquals(3, api.remoteKeys.size)
    }

    @Test fun stoppedTsuyuDuringTheNewAttemptIsWaitedFor() = runTest {
        val link = started()
        api.remoteKeys.single().refuse()
        runCurrent()
        api.die()
        advanceTimeBy(600_000)
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        assertEquals(1, api.remoteKeys.size)
        api.receive()
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
    }

    @Test fun failedStartIsALoss() = runTest {
        api.remoteKeysStarts = { error("dead") }
        val link = started()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        api.remoteKeysStarts = { true }
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
    }

    @Test fun refusedBindingIsTriedAgain() = runTest {
        api.remoteKeysRefused = true
        val link = started()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        api.remoteKeysRefused = false
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
    }

    @Test fun stopClosesTheServiceAndForgetsTsuyu() = runTest {
        val link = started()
        link.stop()
        runCurrent()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        assertTrue(api.remoteKeys.single().closed)
        assertTrue(api.received.isEmpty() && api.dead.isEmpty() && api.results.isEmpty())
        link.start()
        runCurrent()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        assertFalse(api.remoteKeys.last().closed)
    }

    @Test fun connectionReceivedAfterStopIsIgnored() = runTest {
        api.connectOnBind = false
        val link = started()
        link.stop()
        api.remoteKeys.single().connect()
        runCurrent()
        assertEquals(RemoteKeysState.DISCONNECTED, link.state.value)
        assertTrue(api.remoteKeys.single().filtering.isEmpty())
    }
}
