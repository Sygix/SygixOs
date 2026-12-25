/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Intent
import fr.sygix.sygixos.data.FakeTransport.Reply
import fr.sygix.sygixos.data.UpdateHarness.Companion.HOUR
import fr.sygix.sygixos.data.UpdateHarness.Companion.LIST_URL
import fr.sygix.sygixos.data.UpdateHarness.Companion.tagUrl
import fr.sygix.sygixos.domain.CheckLine
import fr.sygix.sygixos.domain.CheckResult
import fr.sygix.sygixos.domain.InstallFailure
import fr.sygix.sygixos.domain.KnownUpdates
import fr.sygix.sygixos.domain.UpdateError
import fr.sygix.sygixos.domain.UpdateStatusText
import fr.sygix.sygixos.domain.UpdateStep
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UpdateStorageFailureTest {

    private enum class Write { PRERELEASES, LAST_CHECK, RESULT, RETRY, KNOWN, RELAUNCH, CLEAR_RELAUNCH }

    private class FailingStore(val memory: MemoryUpdateStore = MemoryUpdateStore()) : UpdateStore by memory {
        var failing = emptySet<Write>()
        var unreadable = false
        var onRelaunch: () -> Unit = {}
        override val data: Flow<UpdatePersisted> = flow {
            if (unreadable) throw IOException("Input/output error")
            emitAll(memory.data)
        }
        private fun allow(write: Write) {
            if (write in failing) throw IOException("No space left on device")
        }
        override suspend fun togglePrereleases() { allow(Write.PRERELEASES); memory.togglePrereleases() }
        override suspend fun setLastCheckAt(at: Long) { allow(Write.LAST_CHECK); memory.setLastCheckAt(at) }
        override suspend fun setLastResult(result: CheckResult) { allow(Write.RESULT); memory.setLastResult(result) }
        override suspend fun setRetryAt(at: Long) { allow(Write.RETRY); memory.setRetryAt(at) }
        override suspend fun setKnown(known: KnownUpdates) { allow(Write.KNOWN); memory.setKnown(known) }
        override suspend fun setRelaunch(versionCode: Long?) {
            allow(if (versionCode == null) Write.CLEAR_RELAUNCH else Write.RELAUNCH)
            memory.setRelaunch(versionCode)
            if (versionCode != null) onRelaunch()
        }
    }

    @get:Rule
    val folder = TemporaryFolder()

    private val store = FailingStore()

    private fun TestScope.harness(): UpdateHarness {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return UpdateHarness(CoroutineScope(SupervisorJob() + dispatcher), dispatcher, folder.root.resolve("updates"), store).apply { publish("v0.0.2") }
    }

    private fun TestScope.checked(): UpdateHarness = harness().also { h ->
        h.repository.status
        h.repository.check()
        advanceUntilIdle()
    }

    private fun TestScope.installing(): UpdateHarness = checked().also { h ->
        h.repository.startUpdate("v0.0.2")
        advanceUntilIdle()
        assertTrue(h.repository.status.value.step is UpdateStep.Installing)
    }

    private fun UpdateHarness.failure() = (repository.status.value.step as? UpdateStep.Failed)?.error

    private fun assertLogged() = assertTrue(ShadowLog.getLogsForTag("SelfUpdate").any { it.throwable is IOException })

    @Test
    fun `cold start survives a relaunch request that cannot be cleared`() = runTest {
        val h = harness()
        h.gateway.openSessions = 1
        store.failing = setOf(Write.CLEAR_RELAUNCH)
        h.repository.coldStart()
        advanceUntilIdle()
        assertEquals(1, h.gateway.abandonAllCalls)
        assertLogged()
    }

    @Test
    fun `a prerelease switch that cannot be stored keeps its value`() = runTest {
        val h = checked()
        store.failing = setOf(Write.PRERELEASES)
        h.repository.togglePrereleases()
        advanceUntilIdle()
        assertFalse(h.repository.status.value.includePrereleases)
        assertLogged()
    }

    @Test
    fun `a check whose date or versions cannot be stored ends with an error and can be retried`() = runTest {
        for (write in listOf(Write.LAST_CHECK, Write.KNOWN)) {
            store.failing = setOf(write)
            val h = checked()
            assertFalse(h.repository.status.value.checking)
            assertEquals(CheckResult.Error(UpdateError.Unreadable), h.repository.status.value.lastResult)
            assertLogged()
            store.failing = emptySet()
            h.repository.check()
            advanceUntilIdle()
            assertEquals(CheckResult.Ok, h.repository.status.value.lastResult)
        }
    }

    @Test
    fun `a check whose retry time cannot be stored ends with an error`() = runTest {
        store.failing = setOf(Write.RETRY)
        val h = harness()
        h.transport.on(LIST_URL, limited(h))
        h.repository.status
        h.repository.check()
        advanceUntilIdle()
        assertFalse(h.repository.status.value.checking)
        assertEquals(CheckResult.Error(UpdateError.Unreadable), h.repository.status.value.lastResult)
        assertLogged()
    }

    @Test
    fun `a check whose result cannot be stored ends with an error`() = runTest {
        store.failing = setOf(Write.RESULT)
        val h = checked()
        assertFalse(h.repository.status.value.checking)
        assertEquals(CheckResult.Error(UpdateError.Unreadable), h.repository.status.value.lastResult)
        assertEquals("v0.0.2", h.repository.status.value.proposed?.tag)
        assertLogged()
    }

    @Test
    fun `a check that cannot store anything no longer shows the previous success`() = runTest {
        val h = harness().apply { publish("v0.0.1") }
        h.repository.status
        h.repository.check()
        advanceUntilIdle()
        assertEquals(CheckLine.UpToDate, UpdateStatusText.checkLine(h.repository.status.value))
        store.failing = Write.entries.toSet()
        h.publish("v0.0.2")
        h.repository.check()
        advanceUntilIdle()
        assertEquals(CheckLine.Failed(UpdateError.Unreadable), UpdateStatusText.checkLine(h.repository.status.value))
        assertLogged()
        store.failing = emptySet()
        h.repository.check()
        advanceUntilIdle()
        assertEquals("v0.0.2", h.repository.status.value.proposed?.tag)
        assertEquals(CheckResult.Ok, h.repository.status.value.lastResult)
    }

    @Test
    fun `an automatic check that cannot read the last date sends nothing`() = runTest {
        val h = harness()
        store.unreadable = true
        h.repository.onHomeShown()
        advanceUntilIdle()
        assertEquals(0, h.listCalls())
        assertLogged()
    }

    @Test
    fun `updates stored in a file that cannot be read at first are shown once it can`() = runTest {
        store.memory.togglePrereleases()
        store.unreadable = true
        val h = harness()
        h.repository.status
        runCurrent()
        assertFalse(h.repository.status.value.includePrereleases)
        store.unreadable = false
        advanceUntilIdle()
        assertTrue(h.repository.status.value.includePrereleases)
    }

    @Test
    fun `an installation keeps its own cause when nothing can be stored`() = runTest {
        val h = checked()
        store.failing = Write.entries.toSet()
        h.transport.on(h.apkUrl("v0.0.2"), Reply.Body(status = 404))
        h.repository.startUpdate("v0.0.2")
        advanceUntilIdle()
        assertEquals(UpdateError.AssetNotFound, h.failure())
        h.transport.on(tagUrl("v0.0.2"), limited(h))
        h.repository.startUpdate("v0.0.2")
        advanceUntilIdle()
        assertEquals(UpdateError.RateLimited(h.now + HOUR), h.failure())
        h.transport.on(tagUrl("v0.0.2"), Reply.Body(status = 404))
        h.repository.startUpdate("v0.0.2")
        advanceUntilIdle()
        assertEquals(UpdateError.Withdrawn, h.failure())
        assertLogged()
    }

    @Test
    fun `a relaunch request that cannot be stored fails the installation`() = runTest {
        val h = checked()
        store.failing = setOf(Write.RELAUNCH, Write.CLEAR_RELAUNCH)
        h.repository.startUpdate("v0.0.2")
        advanceUntilIdle()
        assertEquals(UpdateError.InstallFailed(InstallFailure.OTHER), h.failure())
        assertTrue(h.gateway.sessions.single().abandoned)
    }

    @Test
    fun `a relaunch request that cannot be stored before the system screen fails the installation`() = runTest {
        val h = installing()
        store.failing = setOf(Write.RELAUNCH, Write.CLEAR_RELAUNCH)
        h.repository.onInstallStatus(InstallStatus.PendingUserAction(1, Intent("confirm")))
        advanceUntilIdle()
        assertTrue(h.screens.launched.isEmpty())
        assertEquals(listOf(1), h.gateway.abandonedIds)
        assertEquals(UpdateError.InstallFailed(InstallFailure.OTHER), h.failure())
        assertLogged()
    }

    @Test
    fun `a relaunch request that cannot be cleared in the background fails the installation`() = runTest {
        val h = installing()
        store.failing = setOf(Write.CLEAR_RELAUNCH)
        store.onRelaunch = { h.foreground.isForeground = false }
        h.repository.onInstallStatus(InstallStatus.PendingUserAction(1, Intent("confirm")))
        advanceUntilIdle()
        assertTrue(h.screens.launched.isEmpty())
        assertEquals(listOf(1), h.gateway.abandonedIds)
        assertEquals(UpdateError.InstallFailed(InstallFailure.OTHER), h.failure())
        assertLogged()
    }

    @Test
    fun `a refused installation shows its cause when the relaunch request cannot be cleared`() = runTest {
        val h = installing()
        store.failing = setOf(Write.CLEAR_RELAUNCH)
        h.repository.onInstallStatus(InstallStatus.Aborted(1))
        advanceUntilIdle()
        assertEquals(UpdateError.InstallAborted, h.failure())
        assertLogged()
    }

    @Test
    fun `a status without any operation survives a relaunch request that cannot be cleared`() = runTest {
        val h = harness()
        store.failing = setOf(Write.CLEAR_RELAUNCH)
        h.repository.onInstallStatus(InstallStatus.Aborted(1))
        h.repository.onInstallStatus(InstallStatus.Failed(1, InstallFailure.STORAGE))
        advanceUntilIdle()
        assertNull(h.repository.status.value.step)
        assertLogged()
    }

    private fun limited(h: UpdateHarness) =
        Reply.Body(status = 403, headers = mapOf("x-ratelimit-remaining" to "0", "x-ratelimit-reset" to "${(h.now + HOUR) / 1000}"))
}
