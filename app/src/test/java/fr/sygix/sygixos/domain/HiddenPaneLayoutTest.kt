/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HiddenPaneLayoutTest {
    @Test
    fun `layout keeps at most three rows per collapsed group`() {
        assertEquals(3, HiddenPaneLayout.shown(4, expanded = false))
        assertEquals(1, HiddenPaneLayout.more(4, expanded = false))
        assertEquals(0, HiddenPaneLayout.more(3, expanded = false))
        assertEquals(4, HiddenPaneLayout.shown(4, expanded = true))
        assertEquals(null, HiddenPaneLayout.refocus(listOf("a"), null, 0))
        assertEquals("b", HiddenPaneLayout.refocus(listOf("a", "b"), "gone", 5))
    }
}
