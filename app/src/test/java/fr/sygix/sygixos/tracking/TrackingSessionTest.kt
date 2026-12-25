/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.*
import org.junit.Test

class TrackingSessionTest {
    @Test fun cancelledAssociationValidatesWithoutReplacingExistingSessionAndRevokesUnusedToken() = runTest {
        val validation = CompletableDeferred<Unit>()
        val revoked = mutableListOf<String>()
        val session = MemorySession("current")
        var visible = true
        val controller = TrackingController(FakeTrackingProvider(account = { token -> if (token == "candidate") validation.await(); TrackingAccount(token, "Fixture") }, revoke = { token -> revoked += token }), session, backgroundScope, { testScheduler.currentTime })
        controller.restore(); runCurrent()
        val caller = backgroundScope.launch { controller.connect("candidate") { visible } }
        runCurrent()
        assertEquals("current", controller.state.value.account?.id)
        visible = false; caller.cancel(); validation.complete(Unit); runCurrent()
        assertEquals("current", session.value)
        assertEquals("current", controller.state.value.account?.id)
        assertFalse(controller.state.value.loading)
        assertEquals(listOf("candidate"), revoked)
    }

    @Test fun offlineRevocationIsNotAnAccountFailure() = runTest {
        val session = MemorySession()
        val controller = TrackingController(FakeTrackingProvider(revoke = { throw TrackingException(TrackingFailure.NETWORK) }), session, backgroundScope, { testScheduler.currentTime })
        controller.restore(); runCurrent(); controller.disconnect(); runCurrent()
        assertNull(session.value)
        assertNull(controller.state.value.account)
        assertNull(controller.state.value.failure)
        assertTrue(controller.state.value.revocationUnconfirmed)
    }

    @Test fun disconnectedAccountCannotPublishLateData() = runTest {
        val pending = CompletableDeferred<TrackingSnapshot>()
        val provider = FakeTrackingProvider(account = { token -> TrackingAccount(token, "Test") }) { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { pending.await() } }
        val store = MemorySession("first")
        val controller = TrackingController(provider, store, backgroundScope)
        controller.restore()
        runCurrent()
        controller.disconnect()
        runCurrent()
        pending.complete(TrackingSnapshot(emptyList()))
        runCurrent()
        assertNull(controller.state.value.account)
        assertTrue(controller.state.value.contents.isEmpty())
        assertNull(store.value)
    }

    @Test fun identitiesKeepProviderAndContentTypesSeparate() {
        assertNotEquals(TrackingIdentity("one", TrackingType.MOVIE, "42"), TrackingIdentity("two", TrackingType.MOVIE, "42"))
        assertNotEquals(TrackingIdentity("one", TrackingType.MOVIE, "42"), TrackingIdentity("one", TrackingType.SHOW, "42"))
    }

    @Test fun secondAccountCannotBeReplacedByNonCancellableFirstAccountResponse() = runTest {
        val first = CompletableDeferred<TrackingSnapshot>()
        val secondContent = TrackingContent(TrackingIdentity("fixture", TrackingType.MOVIE, "2"), title = "Second fixture")
        val provider = FakeTrackingProvider(account = { token -> TrackingAccount(token, "Fixture") }) { token -> if (token == "first") kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { first.await() } else TrackingSnapshot(listOf(secondContent)) }
        val session = MemorySession("first")
        val controller = TrackingController(provider, session, backgroundScope, { testScheduler.currentTime })
        controller.restore(); runCurrent()
        controller.connect("second"); runCurrent()
        assertEquals("second", controller.state.value.account?.id)
        first.complete(TrackingSnapshot(emptyList())); runCurrent()
        assertEquals("second", session.value)
        assertEquals("second", controller.state.value.account?.id)
        assertEquals(listOf(secondContent.copy(sessionGeneration = controller.state.value.generation)), controller.state.value.contents)
    }

    @Test fun knownAccessRefusalWithdrawsSnapshotAndStopsFurtherCallsUntilReassociation() = runTest {
        var snapshots = 0
        val content = TrackingContent(TrackingIdentity("fixture", TrackingType.MOVIE, "1"), title = "Fixture")
        val controller = TrackingController(FakeTrackingProvider { ++snapshots; TrackingSnapshot(listOf(content)) }, MemorySession(), backgroundScope)
        controller.restore(); runCurrent()
        try { controller.authenticated<Unit> { throw TrackingException(TrackingFailure.ACCESS) }; fail() }
        catch (error: TrackingException) { assertEquals(TrackingFailure.ACCESS, error.failure) }
        assertEquals(TrackingFailure.ACCESS, controller.state.value.failure)
        assertTrue(controller.state.value.contents.isEmpty())
        val before = snapshots
        controller.refresh(); runCurrent()
        assertEquals(before, snapshots)
        controller.connect("fixture-new-token"); runCurrent()
        assertNull(controller.state.value.failure)
        assertFalse(controller.state.value.contents.isEmpty())
    }
}
