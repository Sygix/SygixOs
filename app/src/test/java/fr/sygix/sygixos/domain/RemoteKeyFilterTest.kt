/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteKeyFilterTest {
    private var now = 10_000L
    private var foreground = false
    private var connected = true
    private var keyHelper = true
    private var decisions = emptyMap<RemoteKey, RemoteDecision>()
    private val homes = mutableListOf<Boolean>()
    private val performed = mutableListOf<RemoteAction>()
    private var signals = 0
    private val filter = RemoteKeyFilter(
        now = { now },
        foreground = { foreground },
        keyHelperConnected = { keyHelper },
        decisions = { decisions },
        openHome = { homes += it },
        perform = { performed += it },
        signalNoEffect = { signals++ },
    )

    private val netflix = RemoteAction.OpenApp("com.netflix.ninja")
    private val settings = RemoteAction.UseTv(TvFunction.SETTINGS)

    private fun key(keyCode: Int, scanCode: Int = 0) = checkNotNull(RemoteKey.of(keyCode, scanCode))

    private fun run(action: RemoteAction) = RemoteDecision.Run(action)

    private fun event(
        keyCode: Int,
        scanCode: Int = 0,
        device: Int = 1,
        down: Boolean,
        heldMs: Int = 0,
        canceled: Boolean = false,
        age: Long = 0,
        gamepad: Boolean = false,
    ) = RemoteKeyEvent(keyCode, scanCode, device, down, now - age, now - age - heldMs, canceled, gamepad)

    private fun down(keyCode: Int, scanCode: Int = 0, device: Int = 1, repeat: Int = 0, age: Long = 0) =
        filter.filter(event(keyCode, scanCode, device, down = true, heldMs = 50 * repeat, age = age), connected)

    private fun up(keyCode: Int, scanCode: Int = 0, device: Int = 1, canceled: Boolean = false, age: Long = 0) =
        filter.filter(event(keyCode, scanCode, device, down = false, heldMs = 80, canceled = canceled, age = age), connected)

    private fun assertLeftToTheTv(keyCode: Int, scanCode: Int = 0) {
        assertFalse(down(keyCode, scanCode))
        assertFalse(down(keyCode, scanCode, repeat = 1))
        assertFalse(filter.pressing)
        assertFalse(up(keyCode, scanCode))
        assertTrue(performed.isEmpty())
    }

    @Test
    fun `a chosen or remapped key is taken entirely and acts once on release`() {
        decisions = mapOf(key(4062) to run(netflix))
        assertTrue(down(4062, scanCode = 242))
        repeat(20) { assertTrue(down(4062, scanCode = 242, repeat = it + 1)) }
        assertTrue(filter.pressing)
        assertTrue(performed.isEmpty())
        assertTrue(up(4062, scanCode = 242))
        assertFalse(filter.pressing)
        assertEquals(listOf(netflix), performed)
        assertFalse(up(4062, scanCode = 242))
        assertEquals(listOf(netflix), performed)
    }

    @Test
    fun `a key without decision stays with the TV`() {
        decisions = mapOf(key(4062) to run(netflix))
        assertLeftToTheTv(KeyEvent.KEYCODE_PROG_RED, 398)
        assertLeftToTheTv(KeyEvent.KEYCODE_VOLUME_UP, 115)
        assertLeftToTheTv(KeyEvent.KEYCODE_BUTTON_A, 304)
        assertLeftToTheTv(KeyEvent.KEYCODE_UNKNOWN, 377)
    }

    @Test
    fun `navigation keys and keys without a distinctive code stay with the TV`() {
        decisions = listOf(196, 4062, 83).associate { key(it) to run(netflix) }
        listOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
        ).forEach { assertLeftToTheTv(it, 353) }
        assertLeftToTheTv(KeyEvent.KEYCODE_UNKNOWN, 0)
        assertLeftToTheTv(KeyEvent.KEYCODE_UNKNOWN, 240)
    }

    @Test
    fun `two buttons sharing an Android code follow their own choice even when held together`() {
        decisions = mapOf(key(196, 485) to run(netflix), key(196, 490) to run(settings))
        assertTrue(down(196, 485))
        assertTrue(down(196, 490))
        assertTrue(up(196, 485))
        assertTrue(filter.pressing)
        assertTrue(up(196, 490))
        assertEquals(listOf(netflix, settings), performed)
        performed.clear()
        assertLeftToTheTv(196, 491)
    }

    @Test
    fun `an exact button choice wins over the one of its Android code`() {
        decisions = mapOf(key(190) to run(settings), key(190, 569) to run(netflix))
        down(190, 569)
        up(190, 569)
        down(190, 240)
        up(190, 240)
        assertEquals(listOf(netflix, settings), performed)
    }

    @Test
    fun `the same key held on two remotes gives one action each`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83, device = 1))
        assertTrue(down(83, device = 2))
        assertTrue(up(83, device = 1))
        assertTrue(up(83, device = 2))
        assertEquals(listOf(settings, settings), performed)
    }

    @Test
    fun `a canceled press is taken without any action`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        assertTrue(up(83, canceled = true))
        assertFalse(filter.pressing)
        assertTrue(performed.isEmpty())
    }

    @Test
    fun `a decision changed during a press only applies to the next one`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        decisions = mapOf(key(83) to run(netflix))
        assertTrue(up(83))
        assertTrue(down(83))
        decisions = emptyMap()
        assertTrue(down(83, repeat = 1))
        assertTrue(up(83))
        assertEquals(listOf(settings, netflix), performed)

        assertFalse(down(83))
        decisions = mapOf(key(83) to run(settings))
        assertFalse(down(83, repeat = 1))
        assertFalse(up(83))
        assertEquals(listOf(settings, netflix), performed)
    }

    @Test
    fun `a press received too late belongs to the TV until its release`() {
        decisions = mapOf(key(83) to run(settings))
        assertFalse(down(83, age = 401))
        assertFalse(down(83, repeat = 1))
        assertFalse(up(83))
        assertTrue(performed.isEmpty())
        assertTrue(down(83, age = 400))
        assertTrue(up(83, age = 400))
        assertEquals(listOf(settings), performed)
    }

    @Test
    fun `a release received too late is taken but no longer acts`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        assertTrue(up(83, age = 401))
        assertTrue(performed.isEmpty())
        assertFalse(filter.pressing)
    }

    @Test
    fun `Home opens SygixOs however late its events are`() {
        assertTrue(down(KeyCodes.HOME, 172, age = 5_000))
        assertTrue(up(KeyCodes.HOME, 172, age = 5_000))
        assertEquals(listOf(false), homes)
    }

    @Test
    fun `a service stopped during a press forgets it and treats the next one normally`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        filter.reset()
        assertFalse(filter.pressing)
        assertFalse(up(83))
        assertTrue(performed.isEmpty())

        assertTrue(down(83))
        connected = false
        assertFalse(down(83, repeat = 1))
        connected = true
        assertFalse(up(83))
        assertTrue(performed.isEmpty())

        assertTrue(down(83))
        assertTrue(up(83))
        assertEquals(listOf(settings), performed)
    }

    @Test
    fun `a press whose release was lost does not block or double the next one`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        assertTrue(down(83))
        assertTrue(up(83))
        assertFalse(filter.pressing)
        assertEquals(listOf(settings), performed)

        assertTrue(down(83))
        decisions = emptyMap()
        assertFalse(down(83))
        assertFalse(filter.pressing)
        assertFalse(up(83))
        assertEquals(listOf(settings), performed)
    }

    @Test
    fun `a disconnected service leaves chosen keys to the TV`() {
        decisions = mapOf(key(83) to run(settings))
        connected = false
        assertLeftToTheTv(83)
    }

    @Test
    fun `a new press after a lost release is told apart from a repeat`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        decisions = mapOf(key(83) to run(netflix))
        assertTrue(down(83, repeat = 1))
        assertTrue(up(83))
        assertEquals(listOf(settings), performed)

        assertTrue(down(83))
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        assertTrue(up(83))
        assertEquals(listOf(settings, settings), performed)
        assertFalse(filter.pressing)
    }

    @Test
    fun `a repeat that carries the time of its press is not a new press`() {
        decisions = mapOf(key(83) to run(settings))
        val repeat = event(83, down = true).copy(repeatCount = 1)
        assertFalse(filter.filter(repeat, connected))
        assertFalse(filter.pressing)
        assertTrue(down(83))
        decisions = mapOf(key(83) to run(netflix))
        assertTrue(filter.filter(repeat, connected))
        assertTrue(up(83))
        assertEquals(listOf(settings), performed)
    }

    @Test
    fun `a key held on a remote that repeats by itself stays one press`() {
        decisions = mapOf(key(83) to run(settings), key(KeyCodes.GUIDE) to RemoteDecision.NoEffect)
        assertFalse(down(83, age = 401))
        repeat(3) { assertFalse(down(83, repeat = it + 1)) }
        assertFalse(up(83))
        assertTrue(performed.isEmpty())

        assertTrue(down(83))
        decisions = mapOf(key(KeyCodes.GUIDE) to RemoteDecision.NoEffect)
        assertTrue(down(83, repeat = 1))
        assertTrue(up(83))
        assertEquals(listOf(settings), performed)

        foreground = true
        assertFalse(down(KeyCodes.GUIDE))
        repeat(3) { assertFalse(down(KeyCodes.GUIDE, repeat = it + 1)) }
        assertFalse(up(KeyCodes.GUIDE))
        assertEquals(1, signals)
    }

    @Test
    fun `a key without effect stays with the TV and is signaled once, only inside SygixOs`() {
        decisions = mapOf(key(KeyCodes.GUIDE) to RemoteDecision.NoEffect)
        assertLeftToTheTv(KeyCodes.GUIDE)
        assertEquals(0, signals)
        foreground = true
        assertLeftToTheTv(KeyCodes.GUIDE)
        assertEquals(1, signals)
    }

    @Test
    fun `only Home is handled while the key helper is not connected`() {
        foreground = true
        keyHelper = false
        decisions = mapOf(key(83) to run(settings), key(KeyCodes.GUIDE) to RemoteDecision.NoEffect)
        assertLeftToTheTv(83)
        assertLeftToTheTv(KeyCodes.GUIDE)
        assertEquals(0, signals)
        assertTrue(down(KeyCodes.HOME))
        assertTrue(up(KeyCodes.HOME))
        assertEquals(listOf(true), homes)
    }

    @Test
    fun `a press taken before the key helper stops still ends with its action`() {
        decisions = mapOf(key(83) to run(settings))
        assertTrue(down(83))
        keyHelper = false
        assertTrue(down(83, repeat = 1))
        assertTrue(up(83))
        assertEquals(listOf(settings), performed)
        assertFalse(down(83))
        assertFalse(up(83))
        assertEquals(listOf(settings), performed)
    }

    @Test
    fun `a gamepad keeps its buttons, except Home, even when the remote uses the same code`() {
        foreground = true
        decisions = mapOf(key(190) to run(netflix), key(191) to RemoteDecision.NoEffect)
        fun gamepad(keyCode: Int, down: Boolean) =
            filter.filter(event(keyCode, device = 7, down = down, gamepad = true), connected)
        listOf(190, 191).forEach {
            assertFalse(gamepad(it, down = true))
            assertFalse(gamepad(it, down = false))
        }
        assertEquals(0, signals)
        assertTrue(gamepad(KeyCodes.HOME, down = true))
        assertTrue(gamepad(KeyCodes.HOME, down = false))
        assertEquals(listOf(true), homes)
        assertTrue(performed.isEmpty())

        assertTrue(down(190))
        assertFalse(gamepad(190, down = true))
        assertFalse(gamepad(190, down = false))
        assertTrue(up(190))
        assertEquals(listOf(netflix), performed)
    }

    @Test
    fun `a failing action never escapes nor breaks the next press`() {
        var attempts = 0
        val failing = RemoteKeyFilter(
            now = { now },
            foreground = { throw IllegalStateException() },
            keyHelperConnected = { true },
            decisions = { mapOf(key(83) to run(settings), key(172) to RemoteDecision.NoEffect) },
            openHome = {},
            perform = {
                attempts++
                throw SecurityException()
            },
            signalNoEffect = {},
        )
        repeat(2) {
            assertTrue(failing.filter(event(83, down = true), true))
            assertTrue(failing.filter(event(83, down = false), true))
        }
        assertFalse(failing.filter(event(172, down = true), true))
        assertEquals(2, attempts)
    }
}
