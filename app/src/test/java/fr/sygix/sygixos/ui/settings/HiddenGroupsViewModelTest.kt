/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.await
import fr.sygix.sygixos.domain.HiddenPaneLayout
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HiddenGroupsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val harness = SettingsHarness(track = mainDispatcher::track)

    @After
    fun clear() = harness.clear()

    private fun HiddenAppsState.keys() = entries.map { it.key }

    @Test
    fun `the group shows three lines then the count of the others and expansion resets on entry`() = runTest(mainDispatcher.dispatcher) {
        val labels = listOf("A", "B", "C", "D", "E")
        harness.install(*labels.toTypedArray())
        harness.hideInOrder(*labels.toTypedArray())
        val vm = harness.hidden
        vm.enter()
        val state = vm.state.await { it.rows.size == 5 }
        assertEquals(listOf("unhide-all", "app:com.e", "app:com.d", "app:com.c", "more"), state.keys())
        assertEquals("app:com.e", state.initialFocus)
        assertEquals(2, (state.entries.last() as HiddenEntry.More).count)
        vm.expand()
        val expanded = vm.state.await { it.expanded }
        assertEquals("app:com.b", expanded.keys()[4])
        assertFalse(expanded.keys().contains("more"))
        vm.enter()
        assertTrue(vm.state.await { !it.expanded }.keys().contains("more"))
    }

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
