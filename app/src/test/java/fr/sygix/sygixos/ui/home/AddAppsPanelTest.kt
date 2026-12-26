/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.settings.shows
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class AddAppsPanelTest : RemoteKeys {
    @get:Rule
    override val compose = createComposeRule()

    override val keyTarget: String?
        get() = PANEL.takeIf { harness.addApps.state.value.open }

    private lateinit var harness: AddAppsHarness

    private fun open(vararg apps: TvApp, prepare: AddAppsHarness.() -> Unit = {}) {
        harness = AddAppsHarness(*apps).apply(prepare)
        compose.setContent { harness.Home() }
        compose.waitForIdle()
        reopen()
    }

    private fun reopen() {
        repeat(10) { press(Key.DirectionRight) }
        focused("add-app-tile")
        press(Key.DirectionCenter)
        node(PANEL).assertExists()
    }

    @After
    fun clear() = harness.clear()

    private fun change(action: AddAppsHarness.() -> Unit) {
        compose.runOnIdle { harness.action() }
        compose.waitForIdle()
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)

    private fun focused(tag: String) = node(tag).assertIsFocused()

    private fun absent(vararg tags: String) = tags.forEach { node(it).assertDoesNotExist() }

    private fun focusedRow(name: String) {
        focused("add-app-row-com.${name.lowercase()}")
        val actions = compose.onAllNodes(SemanticsMatcher("action") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("add-app-action-") == true }, useUnmergedTree = true)
        assertEquals(listOf("add-app-action-com.${name.lowercase()}"), actions.fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] })
    }

    @Test
    fun `the panel lists what can be added in the order of the language`() {
        open(tvApp("Alpha"), phoneApp("Zoo"), tvApp("Podcasts"), phoneApp("Écran"), phoneApp("Agenda")) { hide("Podcasts") }
        node("add-app-title").assertTextEquals("Ajouter une application")
        node("add-app-description").assertTextEquals("Applications installées qui ne sont pas dans la grille. Celles non prévues pour la TV peuvent demander une souris.")
        node("add-app-help").assertTextEquals("OK : ajouter · Retour : fermer")
        focusedRow("Agenda")
        node("add-app-row-com.agenda").shows("Agenda", "Non prévue pour la TV", "Ajouter")
        press(Key.DirectionUp)
        focusedRow("Agenda")
        for (name in listOf("Écran", "Podcasts", "Zoo")) {
            press(Key.DirectionDown)
            focusedRow(name)
        }
        node("add-app-row-com.podcasts").shows("Podcasts", "Cachée")
        for (key in listOf(Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)) {
            press(key)
            focusedRow("Zoo")
        }
        absent("add-app-write-error", "add-app-row-com.alpha")
    }

    @Test
    fun `an added app leaves the list and its neighbour takes the focus`() {
        open(tvApp("Alpha"), tvApp("Beta"), phoneApp("One"), phoneApp("Three"), phoneApp("Two"), phoneApp("Zero")) { hide("Alpha") }
        focusedRow("Alpha")
        press(Key.Enter)
        focusedRow("One")
        press(Key.DirectionDown)
        press(Key.Enter)
        focusedRow("Two")
        assertEquals(listOf("Alpha", "Beta", "Three"), harness.grid())
        press(Key.DirectionDown)
        press(Key.Enter)
        focusedRow("Two")
        assertEquals(listOf("Alpha", "Beta", "Three", "Zero"), harness.grid())
        press(Key.Back)
        absent(PANEL)
        focused("app-tile-com.zero")
    }

    @Test
    fun `an app changed elsewhere changes its line only`() {
        open(tvApp("Alpha"), phoneApp("Bravo"), phoneApp("Delta"), phoneApp("Echo"))
        press(Key.DirectionDown)
        focusedRow("Delta")
        change { install(phoneApp("Charlie")) }
        focusedRow("Delta")
        node("add-app-row-com.charlie").assertExists()
        change { uninstall("Delta") }
        focusedRow("Echo")
        change { install(phoneApp("Bravo").copy(label = "Zulu")) }
        focusedRow("Echo")
        node("add-app-row-com.bravo").shows("Zulu")
        change { uninstall("Bravo") }
        change { uninstall("Echo") }
        focusedRow("Charlie")
        change { install(tvApp("Direct")) }
        absent("add-app-row-com.direct")
        assertEquals(listOf("Alpha", "Direct"), harness.grid())
        change { uninstall("Charlie") }
        absent(PANEL, "add-app-tile")
        focused("app-tile-com.direct")
    }

    @Test
    fun `closing goes back to the last app added and still there, or to the tile`() {
        open(tvApp("Alpha"), tvApp("Beta"), tvApp("Gamma"), phoneApp("One"), phoneApp("Two"), phoneApp("Zero")) { hide("Alpha") }
        press(Key.Back)
        absent(PANEL)
        focused("add-app-tile")
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        press(Key.Enter)
        press(Key.DirectionUp)
        focusedRow("Alpha")
        press(Key.Enter)
        press(Key.Back)
        focused("app-tile-com.alpha")
        reopen()
        press(Key.Enter)
        focusedRow("Zero")
        press(Key.Enter)
        absent(PANEL, "add-app-tile")
        focused("app-tile-com.zero")
        assertEquals(listOf("Alpha", "Beta", "Gamma", "One", "Two", "Zero"), harness.grid())
    }

    @Test
    fun `an app added then uninstalled no longer takes the focus when the panel closes`() {
        open(tvApp("Alpha"), phoneApp("One"), phoneApp("Two"), phoneApp("Zero"))
        press(Key.Enter)
        press(Key.Enter)
        assertEquals(listOf("Alpha", "One", "Two"), harness.grid())
        change { uninstall("Two") }
        press(Key.Back)
        focused("app-tile-com.one")
    }

    @Test
    fun `the last app shown again returns to its place with the focus`() {
        open(tvApp("Alpha"), tvApp("Beta"), tvApp("Gamma")) { hide("Alpha") }
        press(Key.Enter)
        absent(PANEL, "add-app-tile")
        focused("app-tile-com.alpha")
    }

    @Test
    fun `home closes the panel and keeps the added app`() {
        open(tvApp("Alpha"), phoneApp("One"), phoneApp("Two"))
        press(Key.Enter)
        change { homePresses++ }
        absent(PANEL)
        focused("zone-hero")
        assertEquals(listOf("Alpha", "One"), harness.grid())
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        node("settings-screen").assertExists()
        change { addApps.actions.onOpen() }
        press(Key.Enter)
        change { homePresses++ }
        absent(PANEL, "settings-screen")
        focused("zone-hero")
        assertEquals(listOf("Alpha", "One", "Two"), harness.grid())
    }

    @Test
    fun `a choice that cannot be saved stays in the list until it is`() {
        val names = listOf("A1", "A2", "A3", "A4", "A5", "A6")
        open(tvApp("Alpha"), *names.map(::phoneApp).toTypedArray())
        repeat(3) { press(Key.DirectionDown) }
        harness.storageFull = true
        press(Key.Enter)
        focusedRow("A4")
        assertWhole("A4")
        node("add-app-write-error").shows("Votre choix n'a pas pu être enregistré", "Réessayez avec OK.")
        harness.storageFull = false
        press(Key.Enter)
        absent("add-app-write-error", "add-app-row-com.a4")
        focusedRow("A5")
        assertEquals(listOf("Alpha", "A4"), harness.grid())
    }

    @Test
    fun `OK pressed again before the list changes adds nothing more`() {
        open(tvApp("Alpha"), phoneApp("One"), phoneApp("Three"), phoneApp("Two"))
        harness.holdWrites()
        repeat(2) { press(Key.Enter) }
        press(Key.DirectionDown)
        press(Key.Enter)
        change { releaseWrites() }
        focusedRow("Three")
        assertEquals(listOf("Alpha", "One"), harness.grid())
        repeat(2) { press(Key.Enter) }
        absent(PANEL)
        focused("app-tile-com.two")
        assertEquals(listOf("Alpha", "One", "Three", "Two"), harness.grid())
    }

    @Test
    fun `an app that arrives after the panel closed takes the focus`() {
        open(tvApp("Alpha"), tvApp("Beta"), phoneApp("One"), phoneApp("Two")) { hide("Alpha") }
        for (tile in listOf("one", "two", "alpha")) {
            if (tile != "one") reopen()
            press(Key.DirectionDown)
            harness.holdWrites()
            press(Key.Enter)
            press(Key.Back)
            absent(PANEL)
            focused("add-app-tile")
            change { releaseWrites() }
            focused("app-tile-com.$tile")
        }
    }

    @Test
    fun `an app that arrives late leaves the focus where the user moved it`() {
        open(tvApp("Alpha"), phoneApp("One"), phoneApp("Two"))
        harness.holdWrites()
        press(Key.Enter)
        press(Key.Back)
        press(Key.DirectionLeft)
        change { releaseWrites() }
        assertEquals(listOf("Alpha", "One"), harness.grid())
        focused("app-tile-com.alpha")
        reopen()
        harness.holdWrites()
        press(Key.Enter)
        change { homePresses++ }
        change { releaseWrites() }
        assertEquals(listOf("Alpha", "One", "Two"), harness.grid())
        focused("zone-hero")
    }

    @Test
    fun `a choice that fails after the panel closed no longer waits for the focus`() {
        open(tvApp("Alpha"), phoneApp("One"), phoneApp("Two"))
        harness.holdWrites()
        harness.storageFull = true
        press(Key.Enter)
        press(Key.Back)
        change { releaseWrites() }
        focused("add-app-tile")
        harness.storageFull = false
        change { add("One") }
        focused("add-app-tile")
    }

    @Test
    fun `every line of a long list is whole when it has the focus`() {
        val names = (10..29).map { "App$it" }
        open(tvApp("Alpha"), *names.map(::phoneApp).toTypedArray())
        for (name in names.drop(1)) {
            press(Key.DirectionDown)
            focusedRow(name)
            assertWhole(name)
        }
        for (name in names.reversed().drop(1)) {
            press(Key.DirectionUp)
            focusedRow(name)
            assertWhole(name)
        }
    }

    private fun assertWhole(name: String) {
        val row = node("add-app-row-com.${name.lowercase()}").fetchSemanticsNode()
        assertEquals(name, row.size.height.toFloat(), row.boundsInRoot.height, 0.5f)
        assertTrue(row.boundsInRoot.bottom <= node("add-app-help").fetchSemanticsNode().boundsInRoot.top)
    }

    private companion object {
        const val PANEL = "add-app-panel"
    }
}
