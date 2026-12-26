/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaneFocusTest {
    private val focus = PaneFocus()

    private fun follow(vararg order: String, visit: Long = 1, returned: Long = 0, free: Boolean = true) =
        focus.follow(order.toList(), visit, returned, free)?.key

    @Test
    fun `a new visit asks for nothing`() {
        assertNull(follow("add", "a"))
        assertNull(follow("add", "a", "b"))
        focus.onFocused("b")
        assertNull(follow("add", "a", "b"))
        focus.clear()
        assertNull(follow("add", visit = 2))
    }

    @Test
    fun `a line that leaves gives its place to the nearest one`() {
        follow("add", "a", "b")
        focus.onFocused("b")
        assertEquals("a", follow("add", "a"))
    }

    @Test
    fun `an asked line is kept when the list changes again before it has the focus`() {
        follow("retry", "add", "a")
        focus.onFocused("retry")
        focus.ask("a")
        assertEquals("a", follow("add", "a"))
        assertEquals("a", follow("add", "a", "reset"))
    }

    @Test
    fun `an asked line waits for the panel to close and for its line`() {
        follow("add")
        focus.onFocused("add")
        focus.ask("a")
        assertNull(follow("add", free = false))
        assertNull(follow("add"))
        assertEquals("a", follow("add", "a"))
    }

    @Test
    fun `a closed setup gives the focus to the first line`() {
        follow("setup")
        focus.onFocused("setup")
        assertEquals("add", follow("add", "a", returned = 1))
    }

    @Test
    fun `a line outside the followed ones keeps the focus when they change`() {
        follow("add", "a", "b")
        focus.onFocused("a")
        focus.onFocused("elsewhere")
        assertNull(follow("add", "b"))
    }
}
