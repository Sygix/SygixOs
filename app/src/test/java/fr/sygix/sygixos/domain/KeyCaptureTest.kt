/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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

class KeyCaptureTest {
    private val active = MutableStateFlow(true)
    private val connected = MutableStateFlow(true)
    private val volume = MutableSharedFlow<Unit>()

    private suspend fun TestScope.capture() = KeyCapture(backgroundScope, { currentTime }, active, connected, volume)
        .also { it.start(); runCurrent() }

    private fun TestScope.event(keyCode: Int, down: Boolean, scanCode: Int = 0, heldMs: Int = 0, age: Int = 0, gamepad: Boolean = false) =
        RemoteKeyEvent(keyCode, scanCode, 1, down, currentTime - age, currentTime - age - heldMs, gamepad = gamepad)

    private fun waiting(capture: KeyCapture) = capture.state.value as KeyCaptureState.Waiting

    @Test
    fun `a pressed key is recognized and taken entirely`() = runTest {
        val capture = capture()
        assertEquals(KeyCaptureState.Waiting(endsAtMs = currentTime + 10_000), capture.state.value)
        assertTrue(capture.filter(event(191, down = true, scanCode = 569)))
        assertEquals(KeyCaptureState.Captured(checkNotNull(RemoteKey.of(191, 569))), capture.state.value)
        assertTrue(capture.pressing)
        assertTrue(capture.filter(event(191, down = true, scanCode = 569, heldMs = 50)))
        assertTrue(capture.filter(event(191, down = false, scanCode = 569, heldMs = 90)))
        assertFalse(capture.pressing)
        assertFalse(capture.filter(event(191, down = true, scanCode = 569)))
        assertFalse(capture.filter(event(191, down = false, scanCode = 569)))
        advanceTimeBy(20_000)
        active.value = false
        runCurrent()
        assertEquals(KeyCaptureState.Captured(checkNotNull(RemoteKey.of(191, 569))), capture.state.value)
    }

    @Test
    fun `navigation keys go through with their message and restart the wait`() = runTest {
        val capture = capture()
        listOf(KeyCodes.DPAD_LEFT, KeyCodes.DPAD_CENTER, KeyCodes.ENTER).forEach { keyCode ->
            advanceTimeBy(9_000)
            assertFalse(capture.filter(event(keyCode, down = true)))
            assertFalse(capture.filter(event(keyCode, down = false, heldMs = 40)))
            assertEquals(KeyCaptureState.Waiting(currentTime + 10_000, CaptureNotice.NAVIGATION), capture.state.value)
        }
    }

    @Test
    fun `Back and Home go through without a message`() = runTest {
        val capture = capture()
        listOf(KeyCodes.BACK, KeyCodes.HOME).forEach { assertFalse(capture.filter(event(it, down = true))) }
        assertEquals(null, waiting(capture).notice)
        capture.stop()
        runCurrent()
        assertEquals(KeyCaptureState.Off, capture.state.value)
        advanceTimeBy(20_000)
        assertEquals(KeyCaptureState.Off, capture.state.value)
    }

    @Test
    fun `volume keeps working, seen by its change or by its key`() = runTest {
        val capture = capture()
        advanceTimeBy(9_000)
        volume.emit(Unit)
        runCurrent()
        assertEquals(KeyCaptureState.Waiting(currentTime + 10_000, CaptureNotice.VOLUME), capture.state.value)
        advanceTimeBy(9_000)
        assertFalse(capture.filter(event(KeyCodes.VOLUME_UP, down = true)))
        assertEquals(KeyCaptureState.Waiting(currentTime + 10_000, CaptureNotice.VOLUME), capture.state.value)
    }

    @Test
    fun `a key without any distinctive code is taken and reported`() = runTest {
        val capture = capture()
        assertTrue(capture.filter(event(KeyCodes.UNKNOWN, down = true)))
        assertTrue(capture.filter(event(KeyCodes.UNKNOWN, down = false, heldMs = 40)))
        assertEquals(CaptureNotice.INDISTINCT, waiting(capture).notice)
        assertTrue(capture.filter(event(KeyCodes.UNKNOWN, down = true, scanCode = 571)))
        assertEquals(KeyCaptureState.Captured(checkNotNull(RemoteKey.of(0, 571))), capture.state.value)
    }

    @Test
    fun `the wait lasts ten seconds after the last message`() = runTest {
        val capture = capture()
        advanceTimeBy(9_000)
        capture.filter(event(KeyCodes.DPAD_UP, down = true))
        advanceTimeBy(9_999)
        assertTrue(capture.state.value is KeyCaptureState.Waiting)
        advanceTimeBy(2)
        assertEquals(KeyCaptureState.TimedOut, capture.state.value)
        val shown = mutableListOf<KeyCaptureState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { capture.state.collect(shown::add) }
        capture.start()
        assertEquals(listOf(KeyCaptureState.TimedOut, KeyCaptureState.Waiting(currentTime + 10_000)), shown)
    }

    @Test
    fun `nothing starts once SygixOs left the screen`() = runTest {
        active.value = false
        val capture = capture()
        assertEquals(KeyCaptureState.Off, capture.state.value)
        assertEquals(0, volume.subscriptionCount.value)
        active.value = true
        capture.start()
        runCurrent()
        assertTrue(capture.state.value is KeyCaptureState.Waiting)
        assertEquals(1, volume.subscriptionCount.value)
    }

    @Test
    fun `a key the TV keeps is reported when SygixOs loses the screen`() = runTest {
        val capture = capture()
        active.value = false
        runCurrent()
        assertEquals(KeyCaptureState.KeptByTv, capture.state.value)
        assertFalse(capture.filter(event(191, down = true)))
    }

    @Test
    fun `a lost service ends the wait, and nothing starts without it`() = runTest {
        val capture = capture()
        connected.value = false
        runCurrent()
        assertEquals(KeyCaptureState.Off, capture.state.value)
        capture.start()
        assertEquals(KeyCaptureState.Off, capture.state.value)
    }

    @Test
    fun `gamepad buttons, late presses and earlier presses are not recognized`() = runTest {
        val capture = capture()
        assertFalse(capture.filter(event(96, down = true, gamepad = true)))
        assertFalse(capture.filter(event(191, down = true, age = 401)))
        assertFalse(capture.filter(event(191, down = true, heldMs = 200)))
        assertFalse(capture.filter(event(191, down = false, heldMs = 250)))
        assertEquals(KeyCaptureState.Waiting(currentTime + 10_000), capture.state.value)
        assertFalse(capture.pressing)
    }
}
