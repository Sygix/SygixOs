/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import android.view.InputDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyFilteringTest {
    private var filtering = true
    private val performed = mutableListOf<RemoteAction>()
    private val action = RemoteAction.UseTv(TvFunction.SETTINGS)
    private val chosen = listOf(RemoteDecision.Run(action))
    private val idle = FilteringFacts(
        pressing = false,
        effectiveHome = true,
        addingKey = false,
        keyHelperConnected = true,
        gamepad = false,
        foreground = false,
        decisions = emptyList(),
    )
    private val keys = RemoteKeyFilter(
        now = { 0L },
        foreground = { false },
        keyHelperConnected = { true },
        decisions = { mapOf(checkNotNull(RemoteKey.of(KeyCodes.NOTIFICATION)) to chosen.single()) },
        openHome = {},
        perform = { performed += it },
        signalNoEffect = {},
    )

    private fun shouldFilter(facts: FilteringFacts) = KeyFiltering.shouldFilter(filtering, facts).also { filtering = it }

    private fun key(down: Boolean) =
        keys.filter(RemoteKeyEvent(KeyCodes.NOTIFICATION, down = down, timeMs = 0, downTimeMs = 0), connected = true)

    @Test
    fun `nothing to handle means no filtering`() {
        assertFalse(shouldFilter(idle))
        assertFalse(shouldFilter(idle.copy(foreground = true)))
        assertFalse(shouldFilter(idle.copy(foreground = true, decisions = listOf(RemoteDecision.LeaveToTv))))
    }

    @Test
    fun `a chosen or remapped key needs filtering everywhere, a key without effect only inside SygixOs`() {
        assertTrue(shouldFilter(idle.copy(decisions = chosen)))
        val dead = idle.copy(decisions = listOf(RemoteDecision.NoEffect))
        assertFalse(shouldFilter(dead))
        assertTrue(shouldFilter(dead.copy(foreground = true)))
        assertFalse(shouldFilter(dead))
    }

    @Test
    fun `keys are left to the TV until the key helper is connected`() {
        val withoutHelper = idle.copy(keyHelperConnected = false, foreground = true)
        listOf(chosen, listOf(RemoteDecision.NoEffect)).forEach { decisions ->
            assertFalse(shouldFilter(withoutHelper.copy(decisions = decisions)))
            assertTrue(shouldFilter(idle.copy(foreground = true, decisions = decisions)))
            assertFalse(shouldFilter(withoutHelper.copy(decisions = decisions)))
        }
    }

    @Test
    fun `a gamepad pauses filtering until it is gone`() {
        val facts = idle.copy(decisions = chosen, foreground = true)
        assertFalse(shouldFilter(facts.copy(gamepad = true)))
        assertTrue(shouldFilter(facts))
    }

    @Test
    fun `filtering never stops while Home depends on the service or its state is unknown`() {
        listOf(false, null).forEach { home ->
            assertTrue(shouldFilter(idle.copy(effectiveHome = home, keyHelperConnected = false)))
            assertTrue(shouldFilter(idle.copy(effectiveHome = home, gamepad = true)))
        }
        assertFalse(shouldFilter(idle.copy(gamepad = true)))
    }

    @Test
    fun `adding a key filters even without the key helper or with a gamepad`() {
        assertTrue(shouldFilter(idle.copy(addingKey = true, keyHelperConnected = false)))
        assertTrue(shouldFilter(idle.copy(addingKey = true, gamepad = true)))
        assertFalse(shouldFilter(idle.copy(gamepad = true)))
    }

    @Test
    fun `a pause asked during a press waits for its release and the action runs once`() {
        val facts = idle.copy(decisions = chosen)
        assertTrue(shouldFilter(facts))
        assertTrue(key(down = true))
        val paused = facts.copy(keyHelperConnected = false)
        assertTrue(shouldFilter(paused.copy(pressing = keys.pressing)))
        assertTrue(shouldFilter(facts.copy(pressing = keys.pressing, gamepad = true)))
        assertTrue(shouldFilter(idle.copy(pressing = keys.pressing)))
        assertTrue(key(down = false))
        assertFalse(shouldFilter(paused.copy(pressing = keys.pressing)))
        assertEquals(listOf(action), performed)
    }

    @Test
    fun `a press never keeps a paused filter paused`() {
        val pressing = idle.copy(pressing = true, gamepad = true)
        assertTrue(KeyFiltering.shouldFilter(current = true, pressing))
        assertFalse(KeyFiltering.shouldFilter(current = false, pressing))
        assertTrue(KeyFiltering.shouldFilter(current = false, pressing.copy(gamepad = false, decisions = chosen)))
        assertTrue(KeyFiltering.shouldFilter(current = false, pressing.copy(addingKey = true)))
        assertTrue(KeyFiltering.shouldFilter(current = false, pressing.copy(effectiveHome = false)))
    }

    @Test
    fun `a gamepad declares both gamepad and joystick and is not virtual`() {
        val pad = InputDevice.SOURCE_KEYBOARD or InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK
        assertTrue(KeyFiltering.isGamepad(pad, virtual = false))
        assertFalse(KeyFiltering.isGamepad(pad, virtual = true))
    }

    @Test
    fun `a remote that declares a joystick is still a remote`() {
        val keyboard = InputDevice.SOURCE_KEYBOARD or InputDevice.SOURCE_DPAD
        assertFalse(KeyFiltering.isGamepad(keyboard or InputDevice.SOURCE_JOYSTICK, virtual = false))
        assertFalse(KeyFiltering.isGamepad(keyboard or InputDevice.SOURCE_GAMEPAD, virtual = false))
        assertFalse(KeyFiltering.isGamepad(keyboard, virtual = false))
    }
}
