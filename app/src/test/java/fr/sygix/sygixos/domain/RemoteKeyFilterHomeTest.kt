/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteKeyFilterHomeTest {
    private val opened = mutableListOf<Boolean>()
    private var foreground = true
    private var connected = true
    private val filter = homeFilter { opened += it }

    private fun homeFilter(openHome: (Boolean) -> Unit) = RemoteKeyFilter(
        now = { 60_000 },
        foreground = { foreground },
        keyHelperConnected = { false },
        decisions = { emptyMap() },
        openHome = openHome,
        perform = { error("Home never runs a chosen action") },
        signalNoEffect = { error("Home always has an effect") },
    )

    private fun home(down: Boolean, repeatCount: Int = 0, canceled: Boolean = false) =
        RemoteKeyEvent(keyCode = KeyCodes.HOME, down = down, timeMs = repeatCount.toLong(), downTimeMs = 0, canceled = canceled)

    private fun other(down: Boolean) = RemoteKeyEvent(keyCode = KeyCodes.BUTTON_4, down = down, timeMs = 0, downTimeMs = 0)

    private fun down(repeat: Int = 0) = filter.filter(home(down = true, repeatCount = repeat), connected)

    private fun up(canceled: Boolean = false) = filter.filter(home(down = false, canceled = canceled), connected)

    @Test
    fun `a short press is consumed and opens the home once on release without delay`() {
        assertTrue(down())
        assertTrue(opened.isEmpty())
        assertTrue(up())
        assertEquals(listOf(true), opened)
    }

    @Test
    fun `a long press with repeats is consumed entirely and opens the home once on release`() {
        assertTrue(down())
        repeat(5) { assertTrue(down(repeat = it + 1)) }
        assertTrue(opened.isEmpty())
        assertTrue(up())
        assertEquals(listOf(true), opened)
    }

    @Test
    fun `the foreground state is captured when the key goes down`() {
        down()
        foreground = false
        up()
        down()
        foreground = true
        up()
        assertEquals(listOf(true, false), opened)
    }

    @Test
    fun `a canceled release is consumed without opening anything`() {
        assertTrue(down())
        assertTrue(up(canceled = true))
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `other keys and a disconnected service are never consumed`() {
        assertFalse(filter.filter(other(down = true), true))
        assertFalse(filter.filter(other(down = false), true))
        connected = false
        assertFalse(down())
        assertFalse(down(repeat = 1))
        assertFalse(up())
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `a release whose press reached the system stays with the system and a failing opening never escapes`() {
        assertFalse(up())
        filter.reset()
        val failing = homeFilter { throw SecurityException() }
        assertTrue(failing.filter(home(down = true), true))
        assertTrue(failing.filter(home(down = false), true))
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `every sequence of five events gets the answers of the current home filter`() {
        val steps = listOf<Pair<HomeKeyEvent, Boolean>>(
            HomeKeyEvent(down = true) to true,
            HomeKeyEvent(down = true, repeatCount = 1) to true,
            HomeKeyEvent(down = false) to true,
            HomeKeyEvent(down = false, canceled = true) to true,
            HomeKeyEvent(down = false) to false,
            HomeKeyEvent(home = false, down = true) to true,
        )
        var sequences = listOf(emptyList<Int>())
        repeat(5) { sequences = sequences.flatMap { sequence -> steps.indices.map { sequence + it } } }

        sequences.forEach { sequence ->
            val currentOpened = mutableListOf<Boolean>()
            val newOpened = mutableListOf<Boolean>()
            val current = HomeKeyFilter({ foreground }) { currentOpened += it }
            val new = homeFilter { newOpened += it }
            sequence.forEachIndexed { index, step ->
                foreground = index % 2 == 0
                val (event, connected) = steps[step]
                val translated = if (event.home) home(event.down, event.repeatCount, event.canceled) else other(event.down)
                assertEquals("$sequence", current.filter(event, connected), new.filter(translated, connected))
                assertEquals("$sequence", currentOpened, newOpened)
            }
        }
    }
}
