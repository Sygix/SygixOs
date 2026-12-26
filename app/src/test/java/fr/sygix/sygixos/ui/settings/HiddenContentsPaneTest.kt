/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.advanceUntil
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.model.UpNextContentType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class HiddenContentsPaneTest : RemoteKeys {
    @get:Rule
    override val compose = createComposeRule()

    private val harness = SettingsHarness(launcherRow = true)

    @After
    fun clearViewModel() = harness.clear()

    private fun openHomeScreen() {
        compose.showSettings(harness)
        repeat(2) { press(Key.DirectionDown) }
        assertFocused("settings-category-HOME_SCREEN")
    }

    private fun enterGroup() {
        press(Key.DirectionRight)
        assertFocused("setting-upnext-visible")
        repeat(3) { press(Key.DirectionDown) }
    }

    private fun row(key: UpNextContentKey) = "hidden-content-row-${key.serialized}"

    private fun action(key: UpNextContentKey) = "hidden-content-action-${key.serialized}"

    private fun top(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().top.value

    private fun assertFocused(tag: String) {
        compose.onNodeWithTag(tag).assertIsFocused()
    }

    private fun assertWholeAndFocused(tag: String) {
        val shown = compose.onNodeWithTag(tag).assertIsFocused().fetchSemanticsNode()
        assertEquals(shown.size.height, shown.boundsInRoot.height.toInt())
    }

    private fun texts(tag: String): List<String> =
        compose.onAllNodes(hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { text -> text.text } }

    private val contentRows = SemanticsMatcher("removed content") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("hidden-content-row-") == true
    }

    @Test
    fun `removed contents follow the visual motion, most recent first, and the dpad crosses them both ways`() {
        harness.install("Jelly", "Keep")
        val series = harness.removeContent("Serie", UpNextContentType.EPISODE, "com.jelly", "com.gone")
        val film = harness.removeContent("Film", UpNextContentType.MOVIE)
        openHomeScreen()
        val order = listOf("setting-visual-motion", "hidden-group-upnext", row(film), row(series), "setting-launcher-group", "setting-launcher-guide")
        assertTrue(order.map(::top).zipWithNext().all { (a, b) -> a < b })
        assertTrue(texts(row(series)).contains("Série · Jelly"))
        assertTrue(texts(row(film)).contains("Film"))
        enterGroup()
        assertFocused(row(film))
        compose.onNodeWithTag(action(film)).assertExists()
        compose.onNodeWithTag(action(series)).assertDoesNotExist()
        press(Key.DirectionRight)
        assertFocused(row(film))
        press(Key.DirectionDown)
        assertFocused(row(series))
        press(Key.DirectionDown)
        assertFocused("setting-launcher-guide")
        press(Key.DirectionUp)
        assertFocused(row(series))
        repeat(2) { press(Key.DirectionUp) }
        assertFocused("setting-visual-motion")
        press(Key.DirectionDown)
        press(Key.DirectionLeft)
        assertFocused("settings-category-HOME_SCREEN")
        press(Key.DirectionRight)
        press(Key.Back)
        assertEquals(1, harness.backs)
    }

    @Test
    fun `the line after a restored content takes its height in a long list`() {
        val contents = (1..14).map { harness.removeContent("Titre $it") }.reversed()
        openHomeScreen()
        enterGroup()
        repeat(3) { press(Key.DirectionDown) }
        press(Key.Enter)
        repeat(8) { press(Key.DirectionDown) }
        press(Key.DirectionUp)
        assertFocused(row(contents[10]))
        val height = top(row(contents[10]))
        press(Key.Enter)
        compose.onNodeWithTag(row(contents[10])).assertDoesNotExist()
        assertFocused(row(contents[11]))
        assertEquals(height, top(row(contents[11])), 0.5f)
    }

    @Test
    fun `restoring contents down to the last one moves the focus to the next line, the previous one, then the visual motion`() {
        val first = harness.removeContent("Premier")
        val second = harness.removeContent("Second")
        val third = harness.removeContent("Troisieme")
        openHomeScreen()
        enterGroup()
        press(Key.DirectionDown)
        assertFocused(row(second))
        press(Key.Enter)
        compose.waitForIdle()
        assertEquals(listOf(first, third), harness.removedNow())
        compose.onNodeWithTag(row(second)).assertDoesNotExist()
        assertFocused(row(first))
        press(Key.Enter)
        compose.waitForIdle()
        assertFocused(row(third))
        press(Key.Enter)
        compose.waitForIdle()
        assertEquals(emptyList<UpNextContentKey>(), harness.removedNow())
        compose.onNodeWithTag("hidden-group-upnext").assertDoesNotExist()
        assertFocused("setting-visual-motion")
    }

    @Test
    fun `a content that comes back while another line has the focus leaves the focus there`() {
        val only = harness.removeContent("Seul")
        openHomeScreen()
        enterGroup()
        assertFocused(row(only))
        press(Key.DirectionDown)
        assertFocused("setting-launcher-guide")
        harness.contents.actions.onRestore(only)
        compose.waitForIdle()
        compose.onNodeWithTag("hidden-group-upnext").assertDoesNotExist()
        assertFocused("setting-launcher-guide")
    }

    @Test
    fun `the group shows three lines until it is expanded and folds again at the next entry`() {
        val contents = (1..4).map { harness.removeContent("Contenu $it") }.reversed()
        openHomeScreen()
        assertEquals(3, compose.onAllNodes(contentRows).fetchSemanticsNodes().size)
        assertTrue(texts("hidden-show-more-upnext").contains("Afficher l'autre"))
        enterGroup()
        repeat(3) { press(Key.DirectionDown) }
        assertFocused("hidden-show-more-upnext")
        press(Key.Enter)
        compose.onNodeWithTag("hidden-show-more-upnext").assertDoesNotExist()
        assertWholeAndFocused(row(contents[3]))
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        compose.onNodeWithTag("hidden-show-more-upnext").assertDoesNotExist()
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        compose.onNodeWithTag("hidden-show-more-upnext").assertExists()
        assertEquals(3, compose.onAllNodes(contentRows).fetchSemanticsNodes().size)
    }

    @Test
    fun `every line stays whole under the focus when the group is taller than the screen`() {
        val contents = (1..12).map { harness.removeContent("Contenu $it") }.reversed()
        openHomeScreen()
        enterGroup()
        repeat(3) { press(Key.DirectionDown) }
        press(Key.Enter)
        contents.drop(3).forEach {
            assertWholeAndFocused(row(it))
            press(Key.DirectionDown)
        }
        assertWholeAndFocused("setting-launcher-guide")
        contents.reversed().forEach {
            press(Key.DirectionUp)
            assertWholeAndFocused(row(it))
        }
        repeat(3) { press(Key.DirectionUp) }
        assertWholeAndFocused("setting-upnext-visible")
    }

    @Test
    fun `without a removed content the visual motion leads to the launcher line`() {
        openHomeScreen()
        compose.onNodeWithTag("hidden-group-upnext").assertDoesNotExist()
        enterGroup()
        assertFocused("setting-launcher-guide")
    }
}
