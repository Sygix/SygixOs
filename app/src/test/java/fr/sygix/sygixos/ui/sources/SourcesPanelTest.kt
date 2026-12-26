/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.assertNoTextIsCut
import fr.sygix.sygixos.core.designsystem.SygixOsTheme
import fr.sygix.sygixos.data.ProviderQueries
import fr.sygix.sygixos.data.TvSources
import fr.sygix.sygixos.data.TvSourcesState
import fr.sygix.sygixos.data.blockingQueries
import fr.sygix.sygixos.data.virtualQueries
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.domain.TvInput
import fr.sygix.sygixos.domain.tvSources
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SourcesPanelTest : RemoteKeys {
    private val scheduler = TestCoroutineScheduler()

    @get:Rule(order = 0)
    val main = MainDispatcherRule(UnconfinedTestDispatcher(scheduler))

    @get:Rule(order = 1)
    override val compose = createComposeRule(StandardTestDispatcher(scheduler))
    override val keyTarget = "source-panel"

    private val tests = TestScope(scheduler)
    private val hdmi1 = port(1)
    private val hdmi2 = port(2)
    private val hdmi3 = port(3)
    private val console = TvInput("tv/.Hdmi/HDMI100008", hdmi = true, portId = hdmi1.id, name = "Console")
    private val av = TvInput("tv/.Composite/HW9", hdmi = false, name = "AV")
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var inputs = listOf<TvInput>()
    private var failure: Exception? = null
    private var liveTv = true
    private var refuses = false
    private val opened = mutableListOf<RemoteAction>()
    private var closed = 0

    private fun port(number: Int) = TvInput("tv/.Hdmi/HW$number", hdmi = true, name = "HDMI $number")

    private fun sources(queries: ProviderQueries = tests.virtualQueries(), read: () -> List<TvInput> = { failure?.let { throw it } ?: inputs }) =
        TvSources(read, changes, { liveTv }, queries).state

    private fun show(states: Flow<TvSourcesState> = sources()) {
        val viewModel = main.track(SourcesViewModel(states) { opened += it; !refuses })
        compose.setContent {
            val state by viewModel.state.collectAsState()
            SygixOsTheme { SourcesPanel(state, SourcesActions(viewModel::onFocused, viewModel::open, viewModel::read) { closed++ }) }
        }
        compose.waitForIdle()
    }

    private fun show(vararg inputs: TvInput) {
        this.inputs = inputs.toList()
        show()
    }

    private fun change(vararg inputs: TvInput) {
        this.inputs = inputs.toList()
        compose.runOnIdle { assertTrue(changes.tryEmit(Unit)) }
        compose.waitForIdle()
    }

    private fun texts(tag: String = "source-panel"): List<SemanticsNode> =
        compose.onAllNodes(hasAnyAncestor(hasTestTag(tag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()

    private fun read(tag: String = "source-panel") = texts(tag).map { node -> node.config[SemanticsProperties.Text].joinToString { it.text } }

    private fun rows() = generateSequence(1) { it + 1 }.map { read("source-input-$it") }.takeWhile { it.isNotEmpty() }.toList()

    private fun assertFocused(tag: String) = compose.onNodeWithTag(tag).assertIsFocused()

    private fun assertFocusedRow(name: String) {
        val focused = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).fetchSemanticsNodes().single()
        assertEquals(name, read(focused.config[SemanticsProperties.TestTag]).first())
    }

    @Test
    fun `live TV, the HDMI ports then the other inputs each have one row, with the port beside another name`() {
        show(av, hdmi3.copy(customName = "Barre de son"), hdmi2, console, hdmi1, port(4).copy(hidden = true), TvInput("tv/.Hdmi/HW5", hdmi = true),
            TvInput("tv/.Hdmi/HW6", hdmi = true, customName = "Décodeur"))
        assertEquals(
            listOf(listOf("TV en direct"), listOf("Console", "HDMI 1"), listOf("HDMI 2"), listOf("Barre de son", "HDMI 3"), listOf("HDMI 5"), listOf("Décodeur", "HDMI 6"), listOf("AV")),
            rows(),
        )
        assertEquals("Choix de la source", read().first())
        assertEquals("Retour : fermer", read().last())
    }

    @Test
    fun `up and down stop at the ends, left and right do nothing and OK opens the source`() {
        show(hdmi1, console, av)
        assertFocused("source-input-1")
        press(Key.DirectionUp)
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        assertFocused("source-input-1")
        repeat(4) { press(Key.DirectionDown) }
        assertFocused("source-input-3")
        press(Key.DirectionUp)
        assertFocused("source-input-2")
        press(Key.DirectionCenter)
        assertEquals(listOf<RemoteAction>(RemoteAction.OpenInput(console.id)), opened)
        assertEquals(1, closed)
        compose.onNodeWithTag("source-panel").assertDoesNotExist()
    }

    @Test
    fun `back closes the list without opening anything`() {
        show(hdmi1)
        press(Key.Back)
        assertEquals(1, closed)
        assertEquals(emptyList<RemoteAction>(), opened)
    }

    @Test
    fun `the panel says it is loading, then that the TV has no source`() {
        val states = MutableStateFlow<TvSourcesState>(TvSourcesState.Loading)
        show(states)
        compose.onNodeWithTag("source-loading").assertTextEquals("Chargement…")
        press(Key.Back)
        assertEquals(1, closed)
        states.value = TvSourcesState.Ready(liveTv = false, sources = emptyList())
        compose.waitForIdle()
        assertEquals("Aucune source trouvée", read().first())
        assertFocused("source-close")
        press(Key.DirectionLeft)
        press(Key.DirectionUp)
        assertFocused("source-close")
        press(Key.DirectionCenter)
        press(Key.Back)
        assertEquals(3, closed)
    }

    @Test
    fun `a failed reading offers to close or to try again, which has the focus`() {
        failure = SecurityException()
        show(hdmi1)
        assertEquals(listOf("Choix de la source", "Les sources n'ont pas pu être lues."), read().take(2))
        assertFocused("source-retry")
        press(Key.DirectionRight)
        assertFocused("source-retry")
        repeat(2) { press(Key.DirectionLeft) }
        assertFocused("source-close")
        press(Key.DirectionCenter)
        assertEquals(1, closed)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        assertFocused("source-retry")
        failure = null
        press(Key.DirectionCenter)
        assertEquals(listOf(listOf("TV en direct"), listOf("HDMI 1")), rows())
        assertFocused("source-input-1")
    }

    @Test
    fun `a reading longer than three seconds is a failure`() {
        val entered = CountDownLatch(1)
        val released = CountDownLatch(1)
        try {
            show(sources(tests.blockingQueries()) { entered.countDown(); released.await(); emptyList() })
            assertTrue(entered.await(30, TimeUnit.SECONDS))
            compose.onNodeWithTag("source-loading").assertIsFocused()
            compose.mainClock.advanceTimeBy(3_000)
            compose.waitForIdle()
            assertFocused("source-retry")
        } finally {
            released.countDown()
        }
    }

    @Test
    fun `a refused source keeps the panel open, its row focused and says so`() {
        refuses = true
        show(hdmi1, hdmi2)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        assertEquals(listOf("!", "Cette TV ne permet pas d'ouvrir cette source", "Choisissez-en une autre, ou utilisez le menu de la TV."), read("source-error"))
        assertFocusedRow("HDMI 1")
        assertEquals(0, closed)
        refuses = false
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        assertEquals(listOf(RemoteAction.OpenInput(hdmi1.id), RemoteAction.UseTv(TvFunction.LIVE_TV)), opened)
        assertEquals(1, closed)
    }

    @Test
    fun `the focus stays on its source when the list changes and goes to the closest one when it disappears`() {
        show(hdmi1, hdmi3)
        repeat(2) { press(Key.DirectionDown) }
        assertFocusedRow("HDMI 3")
        change(hdmi1, hdmi2, hdmi3, av)
        assertFocusedRow("HDMI 3")
        change(hdmi1, hdmi2, av)
        assertFocusedRow("AV")
        change(hdmi1, console, hdmi2)
        assertFocusedRow("HDMI 2")
        press(Key.DirectionUp)
        assertFocusedRow("Console")
        change(hdmi1, hdmi2)
        assertFocusedRow("HDMI 1")
        liveTv = false
        change()
        assertFocused("source-close")
        change(hdmi2)
        assertFocusedRow("HDMI 2")
    }

    @Test
    fun `a long list scrolls to the focused source`() {
        refuses = true
        show(*Array(14) { port(it + 1) })
        repeat(14) { press(Key.DirectionDown) }
        assertFocusedRow("HDMI 14")
        press(Key.DirectionCenter)
        compose.onNodeWithTag("source-input-15").assertIsDisplayed()
        assertUncut("long list")
        repeat(14) { press(Key.DirectionUp) }
        compose.onNodeWithTag("source-input-1").assertIsDisplayed().assertIsFocused()
    }

    private fun assertUncut(screen: String) {
        val panel = compose.onNodeWithTag("menu-glass").fetchSemanticsNode().boundsInRoot
        assertTrue("$screen: $panel", panel.top > 0 && panel.bottom < 1080 && panel.width == 1000f)
        compose.assertNoTextIsCut(screen)
    }

    private fun assertEveryStateIsUncut() {
        val states = MutableStateFlow<TvSourcesState>(TvSourcesState.Loading)
        refuses = true
        show(states)
        assertUncut("loading")
        states.value = TvSourcesState.Failed
        compose.waitForIdle()
        assertUncut("failed")
        states.value = TvSourcesState.Ready(liveTv = false, sources = emptyList())
        compose.waitForIdle()
        assertUncut("empty")
        states.value = TvSourcesState.Ready(liveTv = true, sources = tvSources(listOf(hdmi1, console, hdmi2, av.copy(name = null))))
        compose.waitForIdle()
        press(Key.DirectionCenter)
        compose.onNodeWithTag("source-error").assertExists()
        assertUncut("refused")
    }

    @Test
    fun `no text is cut in French`() = assertEveryStateIsUncut()

    @Test
    @Config(qualifiers = "en-w960dp-h540dp-xhdpi")
    fun `no text is cut in English`() = assertEveryStateIsUncut()

    @Test
    @Config(qualifiers = "de-w960dp-h540dp-xhdpi")
    fun `no text is cut in German`() = assertEveryStateIsUncut()

    @Test
    @Config(qualifiers = "es-w960dp-h540dp-xhdpi")
    fun `no text is cut in Spanish`() = assertEveryStateIsUncut()

    @Test
    @Config(qualifiers = "it-w960dp-h540dp-xhdpi")
    fun `no text is cut in Italian`() = assertEveryStateIsUncut()
}
