/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import android.view.KeyEvent.KEYCODE_SEARCH
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteKeysTest {
    private class Helper : KeyHelper {
        override val state = MutableStateFlow(RemoteKeysState.DISCONNECTED)
        val calls = mutableListOf<String>()
        override fun start() { calls += "start" }
        override fun stop() { calls += "stop" }
        override fun setFiltering(active: Boolean) { calls += if (active) "filtering" else "paused" }
    }

    private val settings = RemoteAction.UseTv(TvFunction.SETTINGS)
    private val run = RemoteDecision.Run(settings)
    private val helper = Helper()
    private val buttons = MutableStateFlow<RemoteButtonsState?>(null)
    private val gamepads = MutableStateFlow(emptySet<Int>())
    private val foreground = MutableStateFlow(false)
    private val connected = MutableStateFlow(true)
    private val homeChanges = MutableSharedFlow<Unit>()
    private val screenOff = MutableSharedFlow<Unit>()
    private var home: Boolean? = true
    private var homeReads = 0
    private val filtering = mutableListOf<Boolean>()
    private val opened = mutableListOf<Boolean>()
    private val performed = mutableListOf<RemoteAction>()
    private var signals = 0
    private lateinit var capture: KeyCapture

    private fun TestScope.keys(scope: CoroutineScope = backgroundScope, readHome: suspend () -> Boolean? = { homeReads++; home }): RemoteKeys {
        capture = KeyCapture(backgroundScope, { currentTime }, MutableStateFlow(true), connected, emptyFlow())
        return RemoteKeys(
            scope = scope,
            now = { currentTime },
            buttons = buttons,
            helper = helper,
            gamepads = gamepads,
            foreground = foreground,
            capture = capture,
            homeChanges = homeChanges,
            screenOff = screenOff,
            effectiveHome = readHome,
            openHome = { opened += it },
            perform = { performed += it },
            signalNoEffect = { signals++ },
        )
    }

    private fun TestScope.connected(decision: RemoteDecision? = run, scope: CoroutineScope = backgroundScope, readHome: suspend () -> Boolean? = { homeReads++; home }): RemoteKeys {
        decide(decision)
        helper.state.value = RemoteKeysState.CONNECTED
        return keys(scope, readHome).also { it.connect(filtering::add); runCurrent() }
    }

    private fun decide(decision: RemoteDecision?, keyCode: Int = 83) {
        val button = decision?.let { RemoteButton(null, KeyOrigin.Original(null), it, targetMissing = false, removable = false) }
        buttons.value = RemoteButtonsState(listOfNotNull(button).associateBy { checkNotNull(RemoteKey.of(keyCode)) }, known = emptySet(), choicesRead = true)
    }

    private fun TestScope.press(keys: RemoteKeys, keyCode: Int = 83, device: Int = 1) =
        keys.onKey(RemoteKeyEvent(keyCode, 0, device, true, currentTime, currentTime))

    private fun TestScope.release(keys: RemoteKeys, keyCode: Int = 83, device: Int = 1) =
        keys.onKey(RemoteKeyEvent(keyCode, 0, device, false, currentTime, currentTime - 1)).also { runCurrent() }

    @Test
    fun `a chosen key is filtered and runs its action`() = runTest {
        val keys = connected()
        assertEquals(listOf(true), filtering)
        assertTrue(press(keys))
        assertTrue(release(keys))
        assertEquals(listOf<RemoteAction>(settings), performed)
        assertEquals(listOf("filtering", "start"), helper.calls)
    }

    @Test
    fun `the search key goes to the app only without an action chosen for it`() = runTest {
        val keys = connected()
        assertFalse(press(keys, KEYCODE_SEARCH))
        assertFalse(release(keys, KEYCODE_SEARCH))
        assertEquals(emptyList<RemoteAction>(), performed)
        decide(run, KEYCODE_SEARCH)
        runCurrent()
        assertTrue(press(keys, KEYCODE_SEARCH))
        assertTrue(release(keys, KEYCODE_SEARCH))
        assertEquals(listOf<RemoteAction>(settings), performed)
    }

    @Test
    fun `filtering pauses once nothing needs it, after the home was read again`() = runTest {
        val keys = connected(decision = null)
        assertEquals(listOf(true, false), filtering)
        assertTrue(homeReads >= 2)
        decide(run)
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
        decide(RemoteDecision.LeaveToTv)
        runCurrent()
        assertEquals(listOf(true, false, true, false), filtering)
        assertFalse(press(keys))
        assertFalse(release(keys))
    }

    @Test
    fun `filtering does not pause when the home changed since the last read`() = runTest {
        connected()
        home = false
        decide(null)
        runCurrent()
        assertEquals(listOf(true), filtering)
        home = true
        homeChanges.emit(Unit)
        runCurrent()
        assertEquals(listOf(true, false), filtering)
        home = null
        homeChanges.emit(Unit)
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
    }

    @Test
    fun `filtering can still pause after a home read that ended at once`() = runTest {
        val keys = connected(scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        assertTrue(press(keys))
        decide(null)
        runCurrent()
        home = false
        assertTrue(release(keys))
        assertEquals(listOf(true), filtering)
        home = true
        homeChanges.emit(Unit)
        runCurrent()
        assertEquals(listOf(true, false), filtering)
    }

    @Test
    fun `a helper lost during a press waits for the release before pausing`() = runTest {
        val keys = connected()
        assertTrue(press(keys))
        helper.state.value = RemoteKeysState.DISCONNECTED
        runCurrent()
        assertEquals(listOf(true), filtering)
        assertTrue(release(keys))
        assertEquals(listOf<RemoteAction>(settings), performed)
        assertEquals(listOf(true, false), filtering)
        helper.state.value = RemoteKeysState.CONNECTED
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
    }

    @Test
    fun `a press that starts while the home is read again keeps filtering until its release`() = runTest {
        var reading = false
        val released = MutableSharedFlow<Unit>()
        val keys = connected {
            if (reading) released.collectOnce()
            home
        }
        reading = true
        gamepads.value = setOf(7)
        runCurrent()
        assertEquals(listOf(true), filtering)
        gamepads.value = emptySet()
        runCurrent()
        gamepads.value = setOf(7)
        runCurrent()
        assertTrue(press(keys))
        released.emit(Unit)
        runCurrent()
        assertEquals(listOf(true), filtering)
        reading = false
        assertTrue(release(keys))
        assertEquals(listOf(true, false), filtering)
    }

    @Test
    fun `a press that was waiting when filtering stopped is left to the TV and the keys work again`() = runTest {
        val keys = connected()
        gamepads.value = setOf(7)
        runCurrent()
        assertEquals(listOf(true, false), filtering)
        assertFalse(press(keys))
        assertFalse(press(keys, KeyCodes.HOME))
        gamepads.value = emptySet()
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
        assertTrue(press(keys))
        assertTrue(release(keys))
        assertEquals(listOf<RemoteAction>(settings), performed)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `a press cut by the screen turning off is forgotten`() = runTest {
        val keys = connected()
        assertTrue(press(keys))
        gamepads.value = setOf(7)
        runCurrent()
        assertEquals(listOf(true), filtering)
        screenOff.emit(Unit)
        runCurrent()
        assertEquals(listOf(true, false), filtering)

        capture.start()
        runCurrent()
        assertTrue(press(keys))
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
        screenOff.emit(Unit)
        runCurrent()
        assertEquals(listOf(true, false, true, false), filtering)
        assertTrue(performed.isEmpty())
    }

    private suspend fun MutableSharedFlow<Unit>.collectOnce() {
        try { collect { throw Received() } } catch (_: Received) { }
    }

    private class Received : Exception()

    @Test
    fun `a gamepad pauses the keys, its own buttons are never remote keys and Home still works`() = runTest {
        home = false
        val keys = connected()
        gamepads.value = setOf(7)
        runCurrent()
        assertEquals(listOf(true), filtering)
        assertFalse(press(keys, device = 7))
        assertFalse(release(keys, device = 7))
        assertTrue(press(keys, KeyCodes.HOME, device = 7))
        assertTrue(release(keys, KeyCodes.HOME, device = 7))
        assertEquals(listOf(false), opened)
    }

    @Test
    fun `without the helper only Home is handled, and it is started for it`() = runTest {
        home = false
        val keys = connected()
        helper.state.value = RemoteKeysState.DISCONNECTED
        runCurrent()
        assertFalse(press(keys))
        assertFalse(release(keys))
        assertTrue(press(keys, KeyCodes.HOME))
        assertTrue(release(keys, KeyCodes.HOME))
        assertEquals(listOf(false), opened)
        assertEquals(1, helper.calls.count { it == "start" })
    }

    @Test
    fun `a key without effect is signaled only inside SygixOs`() = runTest {
        val keys = connected(RemoteDecision.NoEffect)
        assertEquals(listOf(true, false), filtering)
        foreground.value = true
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
        assertFalse(press(keys))
        assertFalse(release(keys))
        assertEquals(1, signals)
    }

    @Test
    fun `the helper survives the last key removed then put back, and stops when nothing needs it anymore`() = runTest {
        connected()
        decide(null)
        runCurrent()
        advanceTimeBy(9_000)
        decide(run)
        runCurrent()
        advanceTimeBy(60_000)
        assertEquals(listOf("filtering", "start", "paused", "filtering"), helper.calls)
        decide(null)
        runCurrent()
        advanceTimeBy(10_001)
        assertEquals(listOf("paused", "stop"), helper.calls.takeLast(2))
        decide(run)
        runCurrent()
        assertEquals(listOf("start", "filtering"), helper.calls.takeLast(2))
    }

    @Test
    fun `a disconnected service handles nothing and stops the helper`() = runTest {
        val keys = connected()
        assertTrue(press(keys))
        keys.disconnect()
        assertFalse(release(keys))
        assertTrue(performed.isEmpty())
        advanceTimeBy(10_001)
        assertEquals(listOf("paused", "stop"), helper.calls.takeLast(2))
        decide(null)
        runCurrent()
        assertEquals(listOf(true), filtering)

        filtering.clear()
        decide(run)
        keys.connect(filtering::add)
        runCurrent()
        assertEquals(listOf(true), filtering)
        assertTrue(press(keys))
        assertTrue(release(keys))
        assertEquals(1, performed.size)
    }

    @Test
    fun `a press cut by the end of the service runs nothing once it is back`() = runTest {
        val keys = connected()
        assertTrue(press(keys))
        keys.disconnect()
        keys.connect(filtering::add)
        runCurrent()
        assertFalse(release(keys))
        assertTrue(performed.isEmpty())
    }

    @Test
    fun `pressing keys reads nothing again, neither the home, nor the helper, nor the service`() = runTest {
        val keys = connected()
        val reads = homeReads
        filtering.clear()
        helper.calls.clear()
        repeat(20) {
            for (keyCode in listOf(83, KeyCodes.HOME, KeyCodes.DPAD_UP, KeyCodes.VOLUME_UP, 84)) {
                press(keys, keyCode)
                release(keys, keyCode)
            }
        }
        assertEquals(20, performed.size)
        assertEquals(20, opened.size)
        assertEquals(reads, homeReads)
        assertEquals(emptyList<Boolean>(), filtering)
        assertEquals(emptyList<String>(), helper.calls)
    }

    @Test
    fun `adding a key filters even when nothing else needs it, and its press runs nothing`() = runTest {
        gamepads.value = setOf(7)
        val keys = connected()
        assertEquals(listOf(true, false), filtering)
        capture.start()
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
        assertTrue(press(keys))
        runCurrent()
        assertEquals(listOf(true, false, true), filtering)
        assertTrue(release(keys))
        assertEquals(listOf(true, false, true, false), filtering)
        assertTrue(performed.isEmpty())
        assertEquals(KeyCaptureState.Captured(checkNotNull(RemoteKey.of(83))), capture.state.value)
    }
}
