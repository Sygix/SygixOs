/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.advanceUntil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class AppsPaneTest : RemoteKeys {
    @get:Rule
    override val compose = createComposeRule()

    private val harness = SettingsHarness()
    private val letters = ('A'..'L').map { "$it" }.toTypedArray()

    @After
    fun clearViewModel() = harness.clear()

    private fun openApps() {
        compose.showSettings(harness)
        press(Key.DirectionDown)
        assertFocused(CATEGORY)
    }

    private fun leaveAndComeBack() {
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        assertFocused(CATEGORY)
    }

    private fun search(text: String, whileTyping: (String) -> Unit = {}) {
        assertFocused("search-field")
        press(Key.Enter)
        text.indices.forEach { index ->
            compose.onNodeWithTag("search-field").performTextInput("${text[index]}")
            whileTyping(text.take(index + 1))
        }
        compose.onNodeWithTag("search-field").performImeAction()
        compose.waitForIdle()
    }

    private fun row(label: String) = "apps-row-${harness.packageOf(label)}"

    private fun top(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().top.value

    private fun assertFocused(tag: String) {
        compose.onNodeWithTag(tag).assertIsFocused().assertIsDisplayed()
    }

    private fun assertWholeAndFocused(tag: String) {
        val shown = compose.onNodeWithTag(tag).assertIsFocused().fetchSemanticsNode()
        assertEquals(shown.size.height, shown.boundsInRoot.height.toInt())
    }

    private val lines = SemanticsMatcher("line of the pane") {
        val tag = it.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
        tag.startsWith("apps-") && tag != "apps-pane" && !tag.startsWith("apps-switch") || tag == "search-field" || tag == "search-no-result"
    }

    private fun shown() = compose.onAllNodes(lines).fetchSemanticsNodes().sortedBy { it.boundsInRoot.top }.map { it.config[SemanticsProperties.TestTag] }

    @Test
    fun `the pane lists the search, the button, the hidden apps then the grid, and right gives the first control the focus`() {
        harness.install("Alpha", "Beta", "Delta", "Epsilon", "Films", "Gamma", "Hotel")
        harness.installForPhone("Carte", "Outil")
        harness.add("Carte")
        harness.pin("Films")
        harness.hideInOrder("Beta", "Alpha")
        openApps()
        compose.onNodeWithText("Choisissez les applications de la grille. Appui long : désinstaller, épingler.").assertIsDisplayed()
        assertEquals(
            listOf("search-field", "apps-add", "apps-group-hidden", "apps-unhide-all", row("Alpha"), row("Beta"), "apps-group-grid", row("Carte")),
            shown().take(8),
        )
        compose.onNodeWithTag(row("Alpha")).assertIsOff()
        compose.onNodeWithTag(row("Carte")).assertIsOn().assert(hasText("Non prévue pour la TV"))
        press(Key.DirectionRight)
        assertFocused("search-field")
        press(Key.DirectionDown)
        assertFocused("apps-add")
        press(Key.DirectionDown)
        assertFocused("apps-unhide-all")
    }

    @Test
    fun `without a search or an app to add the first app has the focus`() {
        harness.install("Alpha", "Beta")
        openApps()
        assertEquals(listOf("apps-group-grid", row("Alpha"), row("Beta")), shown())
        press(Key.DirectionRight)
        assertFocused(row("Alpha"))
    }

    @Test
    fun `without any app the category keeps the focus and Back closes the settings`() {
        harness.install()
        openApps()
        assertEquals(listOf("apps-empty"), shown())
        compose.onNodeWithTag("apps-empty").assertTextEquals("Aucune app TV détectée")
        press(Key.DirectionRight)
        assertFocused(CATEGORY)
        press(Key.Back)
        assertEquals(1, harness.backs)
    }

    @Test
    fun `an app removed then taken back keeps its line and the focus`() {
        harness.install("Alpha", "Beta", "Gamma")
        harness.pin("Beta")
        openApps()
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        val place = top(row("Beta"))
        press(Key.Enter)
        compose.onNodeWithTag(row("Beta")).assertIsOff().assertIsFocused()
        assertEquals(listOf("Alpha", "Gamma"), harness.gridNow())
        assertEquals(place, top(row("Beta")), 0.5f)
        press(Key.Enter)
        compose.onNodeWithTag(row("Beta")).assertIsOn().assertIsFocused()
        assertEquals(listOf("Beta"), harness.dockNow())
        press(Key.Enter)
        leaveAndComeBack()
        assertEquals(listOf("apps-add", "apps-group-hidden", row("Beta"), "apps-group-grid", row("Alpha"), row("Gamma")), shown())
    }

    @Test
    fun `expanding the hidden group focuses the fourth app and unhiding all moves nothing`() {
        harness.install("A", "B", "C", "D", "E", "Keep")
        harness.installForPhone("Outil")
        harness.hideInOrder("E", "D", "C", "B", "A")
        openApps()
        compose.onNodeWithText("Afficher les 2 autres").assertIsDisplayed()
        press(Key.DirectionRight)
        repeat(5) { press(Key.DirectionDown) }
        assertFocused("apps-show-more")
        press(Key.Enter)
        compose.onNodeWithTag("apps-show-more").assertDoesNotExist()
        assertFocused(row("D"))
        repeat(4) { press(Key.DirectionUp) }
        assertFocused("apps-unhide-all")
        val place = top("apps-unhide-all")
        press(Key.Enter)
        assertFocused("apps-unhide-all")
        assertEquals(place, top("apps-unhide-all"), 0.5f)
        assertEquals(emptySet<String>(), harness.hiddenNow())
        assertEquals(listOf("apps-add", "apps-group-hidden", "apps-unhide-all") + listOf("A", "B", "C", "D", "E").map(::row), shown().take(8))
        listOf("A", "B", "C", "D", "E").forEach { compose.onNodeWithTag(row(it)).assertIsOn() }
        leaveAndComeBack()
        assertEquals(listOf("apps-add", "apps-group-grid"), shown().take(2))
    }

    @Test
    fun `four hidden apps leave one behind the fold`() {
        harness.install("A", "B", "C", "D")
        harness.hideInOrder("A", "B", "C", "D")
        openApps()
        compose.onNodeWithText("Afficher l'autre").assertIsDisplayed()
    }

    @Test
    fun `a search filters the lines as it is written, keeps a switched line and ends with the category`() {
        harness.install("Météo", "Radio", "Films", "Musique", "Photos", "Météo marine", "Jeux", "Séries")
        harness.hideInOrder("Météo", "Radio", "Films", "Musique", "Photos")
        openApps()
        press(Key.DirectionRight)
        val labels = mapOf("m" to listOf("Musique", "Films", "Météo", "Météo marine"), "me" to listOf("Météo", "Météo marine"))
        search("meteo") { typed ->
            labels[typed]?.let { expected -> assertEquals(expected.map(::row), shown().filter { it.startsWith("apps-row") }) }
        }
        val found = listOf("search-field", "apps-add", "apps-group-hidden", row("Météo"), "apps-group-grid", row("Météo marine"))
        assertEquals(found, shown())
        repeat(3) { press(Key.DirectionDown) }
        assertFocused(row("Météo marine"))
        press(Key.Enter)
        compose.onNodeWithTag(row("Météo marine")).assertIsOff().assertIsFocused()
        assertEquals(found, shown())
        repeat(2) {
            press(Key.DirectionLeft)
            assertFocused(CATEGORY)
            press(Key.DirectionRight)
            assertFocused("search-field")
        }
        assertEquals(found, shown())
        leaveAndComeBack()
        compose.onNodeWithTag("search-text", useUnmergedTree = true).assertTextEquals("Rechercher une application")
        compose.onNodeWithTag("apps-unhide-all").assertExists()
    }

    @Test
    fun `a search without a result says so under the button and Back clears it before closing`() {
        harness.install(*letters)
        harness.hideInOrder("A")
        openApps()
        press(Key.DirectionRight)
        search("agenda")
        assertEquals(listOf("search-field", "apps-add", "search-no-result"), shown())
        compose.onNodeWithTag("search-no-result").assertTextEquals("Aucune application ne correspond à «\u00A0agenda\u00A0»")
        press(Key.DirectionDown)
        assertFocused("apps-add")
        press(Key.Back)
        assertFocused("search-field")
        assertEquals("apps-group-hidden", shown()[2])
        search("agenda")
        press(Key.Back)
        assertFocused("search-field")
        assertEquals("apps-group-hidden", shown()[2])
        assertEquals(0, harness.backs)
        press(Key.Back)
        assertEquals(1, harness.backs)
    }

    @Test
    fun `Back from a found app far below the field gives the field the focus`() {
        val labels = (10..40).map { "App $it" }
        harness.install(*labels.toTypedArray())
        openApps()
        press(Key.DirectionRight)
        search("app")
        repeat(25) { press(Key.DirectionDown) }
        compose.onNodeWithTag("search-field").assertDoesNotExist()
        press(Key.Back)
        assertFocused("search-field")
        compose.onNodeWithTag("search-text", useUnmergedTree = true).assertTextEquals("Rechercher une application")
        assertEquals(0, harness.backs)
    }

    @Test
    fun `the last found app uninstalled under the focus gives it to the field`() {
        harness.install(*letters, "Radio")
        harness.hideInOrder("A")
        openApps()
        press(Key.DirectionRight)
        search("radio")
        repeat(2) { press(Key.DirectionDown) }
        assertFocused(row("Radio"))
        harness.uninstall("Radio")
        compose.waitForIdle()
        assertFocused("search-field")
    }

    @Test
    fun `the focused line keeps its height when lines above it appear or go away`() {
        harness.install(*letters)
        harness.hideInOrder("B")
        openApps()
        press(Key.DirectionRight)
        repeat(10) { press(Key.DirectionDown) }
        assertFocused(row("I"))
        val place = top(row("I"))
        harness.add("B")
        compose.waitForIdle()
        compose.onNodeWithTag("apps-add").assertDoesNotExist()
        assertFocused(row("I"))
        assertEquals(place, top(row("I")), 0.5f)
        harness.install("Aa", "Bb")
        compose.waitForIdle()
        assertFocused(row("I"))
        assertEquals(place, top(row("I")), 0.5f)
        press(Key.DirectionUp)
        press(Key.Enter)
        compose.onNodeWithTag(row("H")).assertIsOff()
        repeat(12) { press(Key.DirectionUp) }
        assertFocused("search-field")
        compose.onNodeWithTag("apps-add").assertDoesNotExist()
        leaveAndComeBack()
        compose.onNodeWithTag("apps-add").assertExists()
    }

    @Test
    fun `an app uninstalled under the focus leaves it to the line in its place, down to the category`() {
        harness.install("Alpha", "Beta", "Gamma")
        harness.hideInOrder("Gamma")
        openApps()
        press(Key.DirectionRight)
        repeat(2) { press(Key.DirectionDown) }
        assertFocused(row("Alpha"))
        val place = top(row("Alpha"))
        harness.uninstall("Alpha")
        compose.waitForIdle()
        assertFocused(row("Beta"))
        assertEquals(place, top(row("Beta")), 0.5f)
        harness.uninstall("Beta")
        compose.waitForIdle()
        assertFocused(row("Gamma"))
        harness.uninstall("Gamma")
        compose.waitForIdle()
        assertFocused(CATEGORY)
        assertEquals(listOf("apps-empty"), shown())
    }

    @Test
    fun `an app uninstalled while unhide-all has the focus leaves it there, until the group is empty`() {
        harness.install("Alpha", "Beta", "Keep")
        harness.hideInOrder("Alpha", "Beta")
        openApps()
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertFocused("apps-unhide-all")
        val place = top("apps-unhide-all")
        harness.uninstall("Beta")
        compose.waitForIdle()
        compose.onNodeWithTag(row("Beta")).assertDoesNotExist()
        assertFocused("apps-unhide-all")
        assertEquals(place, top("apps-unhide-all"), 0.5f)
        harness.uninstall("Alpha")
        compose.waitForIdle()
        assertFocused(row("Keep"))
    }

    @Test
    fun `a list taller than the screen keeps the focused line whole and stops at its edges`() {
        harness.install(*letters)
        harness.hideInOrder("C", "B", "A")
        openApps()
        press(Key.DirectionRight)
        val path = listOf("search-field", "apps-add", "apps-unhide-all") + letters.map(::row)
        press(Key.DirectionUp)
        path.forEach {
            assertWholeAndFocused(it)
            if (it != "search-field") press(Key.DirectionRight)
            assertWholeAndFocused(it)
            press(Key.DirectionDown)
        }
        path.reversed().forEach {
            assertWholeAndFocused(it)
            press(Key.DirectionUp)
        }
        press(Key.DirectionDown)
        press(Key.DirectionLeft)
        assertFocused(CATEGORY)
        press(Key.DirectionRight)
        assertFocused("search-field")
        press(Key.Back)
        assertEquals(1, harness.backs)
    }

    @Test
    fun `a refused save keeps the switch and the focus and says so`() {
        harness.install("Alpha", "Beta", "Gamma")
        harness.hideInOrder("Alpha", "Beta")
        openApps()
        press(Key.DirectionRight)
        repeat(4) { press(Key.DirectionDown) }
        harness.storageFails = true
        press(Key.Enter)
        compose.onNodeWithTag(row("Gamma")).assertIsOn().assertIsFocused()
        assertEquals("Votre choix n'a pas pu être enregistré", ShadowToast.getTextOfLatestToast())
        repeat(3) { press(Key.DirectionUp) }
        press(Key.Enter)
        assertFocused("apps-unhide-all")
        listOf("Alpha", "Beta").forEach { compose.onNodeWithTag(row(it)).assertIsOff() }
        assertEquals(2, ShadowToast.shownToastCount())
    }

    @Test
    fun `coming back to the category never shows the previous list, even for one frame`() {
        harness.install("Alpha", "Beta", "Gamma")
        harness.hideInOrder("Alpha", "Beta")
        openApps()
        press(Key.DirectionRight)
        repeat(2) { press(Key.DirectionDown) }
        assertFocused(row("Beta"))
        press(Key.Enter)
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        compose.mainClock.autoAdvance = false
        send(Key.DirectionUp)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("apps-add", "apps-group-hidden", row("Alpha"), "apps-group-grid", row("Beta"), row("Gamma")), shown())
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `a line is one accessible switch named after its app`() {
        harness.install("Alpha")
        openApps()
        val row = compose.onNodeWithTag(row("Alpha"))
        row.assertIsOn()
        row.assert(hasClickAction())
        row.assert(hasText("Alpha"))
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        compose.onNodeWithTag("apps-switch-com.alpha", useUnmergedTree = true)
            .assertExists()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
    }

    @Test
    fun `the lines load the real icon of the apps`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Shadows.shadowOf(context.packageManager).setApplicationIcon(
            "com.iconed",
            BitmapDrawable(context.resources, Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)),
        )
        harness.install("Iconed", "Missing")
        openApps()
        compose.advanceUntil {
            compose.onAllNodesWithTag("app-icon-com.iconed", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("app-icon-com.missing", useUnmergedTree = true).assertDoesNotExist()
    }

    private companion object {
        const val CATEGORY = "settings-category-APPS"
    }
}
