/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.await
import fr.sygix.sygixos.domain.HiddenGroup
import fr.sygix.sygixos.domain.HiddenPaneLayout
import fr.sygix.sygixos.model.UpNextContentType
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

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
    fun `groups show three lines then the count of the others and expansion resets on entry`() = runTest(mainDispatcher.dispatcher) {
        val labels = listOf("A", "B", "C", "D", "E")
        harness.install(*labels.toTypedArray())
        harness.hideInOrder(*labels.toTypedArray())
        val series = (1..4).map { harness.removeContent("S$it") }
        val vm = harness.hidden
        vm.enter()
        val state = vm.state.await { it.rows.size == 5 && it.contents.size == 4 }
        assertEquals(
            listOf("unhide-all", "app:com.e", "app:com.d", "app:com.c", "more:APPS", "contents-title") +
                series.reversed().take(3).map { "content:${it.serialized}" } + "more:UPNEXT",
            state.keys(),
        )
        assertEquals(2, (state.entries[4] as HiddenEntry.More).count)
        assertEquals(1, (state.entries.last() as HiddenEntry.More).count)
        vm.expand(HiddenGroup.APPS)
        val expanded = vm.state.await { HiddenGroup.APPS in it.expanded }
        assertEquals("app:com.b", expanded.keys()[4])
        assertFalse(expanded.keys().contains("more:APPS"))
        vm.enter()
        assertTrue(vm.state.await { it.expanded.isEmpty() }.keys().contains("more:APPS"))
    }

    @Test
    fun `restoring a content updates the groups and the focus goes to the entry now in its place`() = runTest(mainDispatcher.dispatcher) {
        harness.install("A")
        harness.hideInOrder("A")
        val first = harness.removeContent("Premier", UpNextContentType.MOVIE)
        val second = harness.removeContent("Second")
        val vm = harness.hidden
        vm.enter()
        val before = vm.state.await { it.contents.size == 2 && it.rows.size == 1 }
        assertEquals(before.keys().filter { it != "contents-title" }, before.focusOrder)
        assertEquals("app:com.a", before.initialFocus)
        assertNull(before.refocus)
        vm.actions.onFocused("content:${second.serialized}")
        vm.restore(second)
        val after = vm.state.await { it.contents.size == 1 && it.rows.size == 1 }
        assertEquals("content:${first.serialized}", after.refocus?.key)
        vm.enter()
        assertNull(vm.state.await { it.refocus == null }.refocus)
        vm.restore(first)
        val emptied = vm.state.await { it.contents.isEmpty() }
        assertFalse(emptied.keys().contains("contents-title"))
        assertTrue(hiddenSection(emptied, vm.actions).available)
        vm.unhideAll()
        vm.state.await { it.rows.none { row -> row.hidden } }
        vm.enter()
        val empty = vm.state.await { it.rows.isEmpty() }
        assertTrue(empty.entries.isEmpty())
        assertFalse(hiddenSection(empty, vm.actions).available)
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

    @Test
    fun `the names of the apps of a removed title are read away from the main thread`() = runTest(mainDispatcher.dispatcher) {
        val background = HeldDispatcher()
        val harness = SettingsHarness(track = mainDispatcher::track, io = background)
        val films = harness.packageOf("Films")
        shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager).installPackage(
            PackageInfo().apply {
                packageName = films
                applicationInfo = ApplicationInfo().apply { packageName = films; nonLocalizedLabel = "Films" }
            },
        )
        harness.removeContent("Premier", UpNextContentType.MOVIE, films)
        val vm = harness.hidden
        runCurrent()
        assertTrue(vm.state.value.contents.isEmpty())
        background.release()
        runCurrent()
        assertEquals(listOf("Films"), vm.state.value.contents.single().apps)
        harness.clear()
    }

    private class HeldDispatcher : CoroutineDispatcher() {
        private val held = ArrayDeque<Runnable>()
        private var holding = true

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (holding) held.addLast(block) else block.run()
        }

        fun release() {
            holding = false
            while (held.isNotEmpty()) held.removeFirst().run()
        }
    }
}
