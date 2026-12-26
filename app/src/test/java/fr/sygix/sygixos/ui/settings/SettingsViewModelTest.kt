/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Intent
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.await
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val harnesses = mutableListOf<SettingsHarness>()

    @After
    fun clearViewModels() = harnesses.forEach { it.clear() }

    private fun harness(counts: Flow<Map<String, Int>> = flowOf(emptyMap())) =
        SettingsHarness(counts, track = mainDispatcher::track).also { harnesses += it }

    private fun CoroutineScope.counting(vm: SettingsViewModel): Job =
        launch(Dispatchers.Unconfined) { vm.counts.collect { } }

    private fun HiddenAppsState.labels() = rows.map { it.app.label }

    private fun SettingsState.sourceLabels() = sources.map { it.app.label }

    @Test
    fun `state exposes sources sorted by label, all enabled by default`() = runTest(mainDispatcher.dispatcher) {
        val h = harness()
        h.install("B", "A")
        val state = h.viewModel.state.await { it.sources.size == 2 }
        assertEquals(listOf("A", "B"), state.sourceLabels())
        assertTrue(state.sources.all { it.enabled })
        assertTrue(h.hidden.state.value.rows.isEmpty())
    }

    @Test
    fun `toggleSource flips the enabled flag in state and persists`() = runTest(mainDispatcher.dispatcher) {
        val h = harness()
        h.install("A")
        val vm = h.viewModel
        vm.state.await { it.sources.size == 1 }
        vm.toggleSource("com.a")
        assertFalse(vm.state.await { !it.sources.single().enabled }.sources.single().enabled)
        assertEquals(setOf("com.a"), h.repo.disabledSources.first())
        vm.toggleSource("com.a")
        assertTrue(vm.state.await { it.sources.single().enabled }.sources.single().enabled)
        assertEquals(emptySet<String>(), h.repo.disabledSources.first())
    }

    @Test
    fun `an app that is not made for TV is a source only while it is in the grid and keeps its choice`() = runTest(mainDispatcher.dispatcher) {
        val h = harness()
        h.install("A")
        h.install("Phone", category = Intent.CATEGORY_LAUNCHER)
        val vm = h.viewModel
        assertEquals(listOf("A"), vm.state.await { it.sources.isNotEmpty() }.sourceLabels())
        h.repo.addToGrid("com.phone")
        assertTrue(vm.state.await { it.sources.size == 2 }.sources.last().enabled)
        vm.toggleSource("com.phone")
        vm.state.await { !it.sources.last().enabled }
        h.repo.removeFromGrid("com.phone")
        vm.state.await { it.sourceLabels() == listOf("A") }
        assertEquals(setOf("com.phone"), h.repo.disabledSources.first())
        h.repo.addToGrid("com.phone")
        assertFalse(vm.state.await { it.sources.size == 2 }.sources.last().enabled)
    }

    @Test
    fun `hidden rows are ordered by hiding date, most recent first`() = runTest(mainDispatcher.dispatcher) {
        val h = harness()
        h.install("Alpha", "Beta", "Gamma")
        h.hideInOrder("Beta", "Alpha", "Gamma")
        h.hidden.enter()
        assertEquals(listOf("Gamma", "Alpha", "Beta"), h.hidden.state.await { it.rows.size == 3 }.labels())
    }

    @Test
    fun `toggling a hidden row unhides it in place, hides it again with a new date, and it leaves on refresh`() = runTest(mainDispatcher.dispatcher) {
        val h = harness()
        h.install("A", "B")
        h.hideInOrder("A", "B")
        val vm = h.hidden
        vm.enter()
        vm.state.await { it.rows.size == 2 }

        vm.toggle("com.a")
        val unhidden = vm.state.await { s -> s.rows.any { it.app.packageName == "com.a" && !it.hidden } }
        assertEquals(listOf("B", "A"), unhidden.labels())
        assertFalse("com.a" in h.hiddenNow())

        h.now = 9_000L
        vm.toggle("com.a")
        val hiddenAgain = vm.state.await { s -> s.rows.all { it.hidden } }
        assertEquals(listOf("B", "A"), hiddenAgain.labels())
        assertEquals(9_000L, h.prefs.hiddenWithDates.first()["com.a"])

        vm.toggle("com.a")
        vm.state.await { s -> s.rows.any { !it.hidden } }
        vm.refreshRows()
        assertEquals(listOf("B"), vm.state.await { it.rows.size == 1 }.labels())
    }

    @Test
    fun `unhideAll keeps every row listed as visible until the list is recomputed`() = runTest(mainDispatcher.dispatcher) {
        val h = harness()
        h.install("A", "B")
        h.hideInOrder("A", "B")
        val vm = h.hidden
        vm.enter()
        vm.state.await { it.rows.size == 2 }

        vm.unhideAll()
        val state = vm.state.await { s -> s.rows.none { it.hidden } }
        assertEquals(listOf("B", "A"), state.labels())
        assertEquals(emptySet<String>(), h.hiddenNow())

        vm.enter()
        assertTrue(vm.state.await { it.rows.isEmpty() }.rows.isEmpty())
    }

    @Test
    fun `unhideAll only unhides the listed apps, an uninstalled hidden app stays hidden after reinstall`() = runTest(mainDispatcher.dispatcher) {
        val h = harness()
        h.install("Alpha", "Beta", "Keep")
        h.hideInOrder("Alpha", "Beta")
        h.uninstall("Beta")
        val vm = h.hidden
        vm.enter()
        assertEquals(listOf("Alpha"), vm.state.await { it.rows.size == 1 }.labels())

        vm.unhideAll()
        vm.state.await { s -> s.rows.none { it.hidden } }
        assertEquals(setOf("com.beta"), h.hiddenNow())

        h.install("Beta")
        val grid = h.repo.catalog.first { it.grid.size == 2 }.grid.map { it.packageName }
        assertEquals(listOf("com.alpha", "com.keep"), grid.sorted())
        vm.enter()
        assertEquals(listOf("Beta"), vm.state.await { it.rows.size == 1 && it.rows.single().app.label == "Beta" }.labels())
    }

    @Test
    fun `sources are ordered by the counts known when the category is entered`() = runTest(mainDispatcher.dispatcher) {
        val counts = MutableSharedFlow<Map<String, Int>>(replay = 1)
        counts.emit(mapOf("com.b" to 12, "com.d" to 3))
        val h = harness(counts)
        h.install("A", "B", "C", "D")
        val vm = h.viewModel
        val counting = counting(vm)
        vm.counts.await { it != null }
        h.enterCategory(SettingsCategory.SOURCES)
        assertEquals(listOf("B", "D", "A", "C"), vm.state.await { it.sources.size == 4 }.sourceLabels())

        counts.emit(mapOf("com.b" to 12, "com.d" to 20))
        vm.counts.await { it?.get("com.d") == 20 }
        assertEquals(listOf("B", "D", "A", "C"), vm.state.value.sourceLabels())

        h.enterCategory(SettingsCategory.HIDDEN)
        h.enterCategory(SettingsCategory.SOURCES)
        assertEquals(listOf("D", "B", "A", "C"), vm.state.await { it.sources.first().app.label == "D" }.sourceLabels())
        counting.cancel()
    }

    @Test
    fun `toggling a source does not move its row`() = runTest(mainDispatcher.dispatcher) {
        val h = harness(flowOf(mapOf("com.b" to 2)))
        h.install("A", "B")
        val vm = h.viewModel
        val counting = counting(vm)
        vm.counts.await { it != null }
        h.enterCategory(SettingsCategory.SOURCES)
        assertEquals(listOf("B", "A"), vm.state.await { it.sources.size == 2 }.sourceLabels())
        vm.toggleSource("com.b")
        assertEquals(listOf("B", "A"), vm.state.await { !it.sources.first().enabled }.sourceLabels())
        counting.cancel()
    }

    @Test
    fun `counts arriving after the entry resort the sources once, later counts do not`() = runTest(mainDispatcher.dispatcher) {
        val counts = MutableSharedFlow<Map<String, Int>>()
        val h = harness(counts)
        h.install("Alpha", "Beta", "Zeta")
        val vm = h.viewModel
        val counting = counting(vm)
        h.enterCategory(SettingsCategory.SOURCES)
        assertEquals(listOf("Alpha", "Beta", "Zeta"), vm.state.await { it.sources.size == 3 }.sourceLabels())

        counts.emit(mapOf("com.zeta" to 9))
        assertEquals(listOf("Zeta", "Alpha", "Beta"), vm.state.await { it.sources.first().app.label == "Zeta" }.sourceLabels())

        counts.emit(mapOf("com.zeta" to 9, "com.alpha" to 20))
        vm.counts.await { it?.get("com.alpha") == 20 }
        assertEquals(listOf("Zeta", "Alpha", "Beta"), vm.state.value.sourceLabels())
        counting.cancel()
    }

    @Test
    fun `an empty count keeps the sources alphabetical`() = runTest(mainDispatcher.dispatcher) {
        val h = harness(flowOf(emptyMap()))
        h.install("B", "A")
        val vm = h.viewModel
        val counting = counting(vm)
        h.enterCategory(SettingsCategory.SOURCES)
        vm.counts.await { it != null }
        assertEquals(listOf("A", "B"), vm.state.await { it.sources.size == 2 }.sourceLabels())
        counting.cancel()
    }

    @Test
    fun `counting runs only while collected and counts afresh when collected again`() = runTest(mainDispatcher.dispatcher) {
        var starts = 0
        var stops = 0
        val counts = flow {
            starts++
            emit(mapOf("com.a" to starts))
            awaitCancellation()
        }.onCompletion { stops++ }
        val h = harness(counts)
        h.install("A")
        val vm = h.viewModel
        vm.state.await { it.sources.size == 1 }
        assertEquals(0, starts)

        val foreground = counting(vm)
        assertEquals(mapOf("com.a" to 1), vm.counts.await { it != null })
        foreground.cancel()
        withTimeout(5_000) { while (stops == 0) delay(10) }
        assertEquals(1, starts)

        val back = counting(vm)
        assertEquals(mapOf("com.a" to 2), vm.counts.await { it?.get("com.a") == 2 })
        assertEquals(2, starts)
        back.cancel()
    }

    @Test
    fun `browsing categories reads the TV language only for its pane and never on the main thread`() = runTest(mainDispatcher.dispatcher) {
        val io = RecordingDispatcher()
        val h = SettingsHarness(languages = FakeLanguageGateway(inBackground = io::running), io = io, track = mainDispatcher::track).also { harnesses += it }
        val vm = h.viewModel
        SettingsCategory.entries.filter { it != SettingsCategory.LANGUAGE }.forEach(h::enterCategory)
        assertEquals(listOf(true), h.languages.reads)
        h.enterCategory(SettingsCategory.LANGUAGE)
        assertEquals(listOf(true, true), h.languages.reads)
        vm.selectLanguage(fr.sygix.sygixos.domain.AppLanguage.GERMAN)
        assertEquals(listOf(true), h.languages.writes)
        assertEquals(fr.sygix.sygixos.domain.AppLanguage.GERMAN, vm.state.await { it.language.selected != null }.language.selected)
    }

    @Test
    fun `the last language pick wins even when an earlier write finishes later`() = runTest(mainDispatcher.dispatcher) {
        val io = ManualDispatcher()
        val h = SettingsHarness(languages = FakeLanguageGateway(), io = io, track = mainDispatcher::track).also { harnesses += it }
        val vm = h.viewModel
        io.drainLastFirst()
        vm.selectLanguage(fr.sygix.sygixos.domain.AppLanguage.GERMAN)
        vm.selectLanguage(fr.sygix.sygixos.domain.AppLanguage.ITALIAN)
        io.drainLastFirst()
        assertEquals(fr.sygix.sygixos.domain.AppLanguage.ITALIAN, h.languages.state.selected)
        assertEquals(fr.sygix.sygixos.domain.AppLanguage.ITALIAN, vm.state.await { it.language.selected != null }.language.selected)
    }

    @Test
    fun `a system language pick made before the first read is applied`() = runTest(mainDispatcher.dispatcher) {
        val io = ManualDispatcher()
        val languages = FakeLanguageGateway(fr.sygix.sygixos.domain.LanguageState(selected = fr.sygix.sygixos.domain.AppLanguage.GERMAN, system = fr.sygix.sygixos.domain.AppLanguage.FRENCH))
        val h = SettingsHarness(languages = languages, io = io, track = mainDispatcher::track).also { harnesses += it }
        val vm = h.viewModel
        vm.selectLanguage(null)
        io.drainLastFirst()
        assertEquals(listOf<fr.sygix.sygixos.domain.AppLanguage?>(null), languages.selections)
        assertNull(languages.state.selected)
        assertNull(vm.state.await { it.language.system != null }.language.selected)
    }

    private class ManualDispatcher : kotlinx.coroutines.CoroutineDispatcher() {
        private val pending = ArrayDeque<Runnable>()
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { pending.addLast(block) }
        fun drainLastFirst() { while (pending.isNotEmpty()) pending.removeLast().run() }
    }

    private class RecordingDispatcher : kotlinx.coroutines.CoroutineDispatcher() {
        private var depth = 0
        fun running(): Boolean = depth > 0
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
            depth++
            try { block.run() } finally { depth-- }
        }
    }
}
