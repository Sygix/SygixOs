/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import fr.sygix.sygixos.MainDispatcherRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr")
class AppsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val harness = SettingsHarness(track = mainDispatcher::track)
    private val actions get() = harness.apps.actions

    @After
    fun clear() = harness.clear()

    private fun lines(query: String = "") = harness.apps.state.value.entries(query).map { entry ->
        when (entry) {
            is AppsEntry.App -> entry.app.label + if (entry.inGrid) " on" else " off"
            is AppsEntry.More -> "${entry.count} more"
            is AppsEntry.Title -> entry.group.name
            else -> entry.key
        }
    }

    private fun switch(label: String) = actions.onSwitch(harness.packageOf(label))

    @Test
    fun `hidden apps go from the last hidden to the first, the grid follows the alphabet of the language`() {
        harness.install("Zoo", "Écran", "Films", "eau", "Alpha", "Beta")
        harness.installForPhone("Carte", "Outil")
        harness.add("Carte")
        harness.pin("Films")
        harness.hideInOrder("Beta", "Alpha")
        actions.onEnter()
        assertEquals(
            listOf("add", "HIDDEN", "unhide-all", "Alpha off", "Beta off", "GRID", "Carte on", "eau on", "Écran on", "Films on", "Zoo on"),
            lines(),
        )
    }

    @Test
    fun `the search needs eight apps at the entry and stays until the next one`() {
        harness.install("A", "B", "C", "D", "E", "F", "G")
        actions.onEnter()
        assertEquals("GRID", lines().first())
        harness.install("H")
        harness.hideInOrder("A")
        assertEquals("GRID", lines().first())
        actions.onEnter()
        assertEquals("search", lines().first())
        harness.uninstall("B")
        assertEquals("search", lines().first())
    }

    @Test
    fun `a pinned app taken back by its switch finds its place and its pin again`() {
        harness.install("A", "B", "C", "D")
        harness.pin("A", "B", "C")
        actions.onEnter()
        switch("B")
        assertEquals(listOf("GRID", "A on", "B off", "C on", "D on"), lines())
        assertEquals(listOf("A", "C", "D"), harness.gridNow())
        assertEquals(listOf("A", "C"), harness.dockNow())
        switch("B")
        assertEquals(listOf("GRID", "A on", "B on", "C on", "D on"), lines())
        assertEquals(listOf("A", "B", "C", "D"), harness.gridNow())
        assertEquals(listOf("A", "B", "C"), harness.dockNow())
    }

    @Test
    fun `an added app goes back to its place by the switch and to the end by the panel`() {
        harness.install("A", "B")
        harness.installForPhone("Carte")
        harness.add("Carte")
        harness.pin("Carte")
        harness.move("Carte", -2)
        actions.onEnter()
        switch("Carte")
        assertEquals(listOf("A", "B"), harness.gridNow())
        assertEquals(listOf("GRID", "A on", "B on", "Carte off"), lines())
        switch("Carte")
        assertEquals(listOf("Carte", "A", "B"), harness.gridNow())
        assertEquals(listOf("Carte"), harness.dockNow())
        switch("Carte")
        harness.add("Carte")
        assertEquals(listOf("GRID", "A on", "B on", "Carte on"), lines())
        assertEquals(listOf("A", "B", "Carte"), harness.gridNow())
        assertEquals(emptyList<String>(), harness.dockNow())
    }

    @Test
    fun `an app taken back while the dock is full comes back without its pin`() {
        harness.install("A", "B", "C", "D", "E", "F", "G")
        harness.pin("A", "B", "C", "D", "E", "F")
        actions.onEnter()
        switch("A")
        harness.pin("G")
        switch("A")
        assertEquals(listOf("A", "B", "C", "D", "E", "F", "G"), harness.gridNow())
        assertEquals(listOf("B", "C", "D", "E", "F", "G"), harness.dockNow())
    }

    @Test
    fun `leaving the category forgets the pins and sorts the removed apps`() {
        harness.install("A", "B")
        harness.installForPhone("Carte")
        harness.add("Carte")
        harness.pin("A")
        actions.onEnter()
        switch("A")
        switch("Carte")
        actions.onEnter()
        assertEquals(listOf("add", "HIDDEN", "A off", "GRID", "B on"), lines())
        switch("A")
        assertEquals(listOf("A", "B"), harness.gridNow())
        assertEquals(emptyList<String>(), harness.dockNow())
        harness.now += 1_000
        switch("A")
        assertEquals(listOf("add", "HIDDEN", "A off", "GRID", "B on"), lines())
        assertEquals(harness.now, harness.hiddenAt("A"))
    }

    @Test
    fun `two quick presses on a switch leave the grid as it was`() {
        harness.install("A", "B")
        harness.pin("B")
        actions.onEnter()
        switch("B")
        switch("B")
        assertEquals(listOf("A", "B"), harness.gridNow())
        assertEquals(listOf("B"), harness.dockNow())
    }

    @Test
    fun `the hidden group folds after three apps until it is expanded and folds again at the next entry`() {
        harness.install("A", "B", "C", "D", "E", "Keep")
        harness.hideInOrder("A", "B", "C", "D", "E")
        actions.onEnter()
        assertEquals(listOf("add", "HIDDEN", "unhide-all", "E off", "D off", "C off", "2 more", "GRID", "Keep on"), lines())
        actions.onExpand()
        assertEquals(listOf("add", "HIDDEN", "unhide-all", "E off", "D off", "C off", "B off", "A off", "GRID", "Keep on"), lines())
        actions.onEnter()
        assertTrue("2 more" in lines())
    }

    @Test
    fun `unhiding all brings back the installed apps of the group only, folded ones included`() {
        harness.install("A", "B", "C", "D", "Gone", "Keep", "Other")
        harness.hideInOrder("Gone", "A", "B", "C", "D")
        harness.uninstall("Gone")
        actions.onEnter()
        switch("Other")
        actions.onUnhideAll()
        assertEquals(listOf("add", "HIDDEN", "unhide-all", "D on", "C on", "B on", "1 more", "GRID", "Keep on", "Other off"), lines())
        assertEquals(listOf("A", "B", "C", "D", "Keep"), harness.gridNow())
        assertEquals(setOf("com.gone", "com.other"), harness.hiddenNow())
    }

    @Test
    fun `a single hidden app has no control for all`() {
        harness.install("A", "Keep")
        harness.hideInOrder("A")
        actions.onEnter()
        assertEquals(listOf("add", "HIDDEN", "A off", "GRID", "Keep on"), lines())
    }

    @Test
    fun `the add button goes away with the last app to add and comes back at the next entry only`() {
        harness.install("A", "B")
        harness.hideInOrder("A")
        actions.onEnter()
        assertEquals(listOf("add", "HIDDEN", "A off", "GRID", "B on"), lines())
        switch("A")
        assertEquals(listOf("HIDDEN", "A on", "GRID", "B on"), lines())
        switch("A")
        assertEquals(listOf("HIDDEN", "A off", "GRID", "B on"), lines())
        actions.onEnter()
        assertEquals("add", lines().first())
    }

    @Test
    fun `an app that arrives takes its alphabetical place and only an uninstalled app loses its line`() {
        harness.install("Beta", "Delta")
        harness.installForPhone("Carte")
        actions.onEnter()
        switch("Beta")
        harness.install("Écran", "Alpha")
        harness.add("Carte")
        assertEquals(listOf("add", "GRID", "Alpha on", "Beta off", "Carte on", "Delta on", "Écran on"), lines())
        harness.uninstall("Delta")
        assertEquals(listOf("add", "GRID", "Alpha on", "Beta off", "Carte on", "Écran on"), lines())
        harness.uninstall("Alpha", "Beta", "Écran", "Carte")
        assertEquals(emptyList<String>(), lines())
        assertTrue(harness.apps.state.value.noApp)
        assertFalse(harness.apps.state.value.available)
    }

    @Test
    fun `a search shows the found apps, folded ones included, under the add button`() {
        harness.install("Météo", "Radio", "Films", "Musique", "Photos", "Météo marine", "Jeux", "Séries")
        harness.hideInOrder("Météo", "Radio", "Films", "Musique", "Photos")
        actions.onEnter()
        assertEquals(listOf("search", "add", "HIDDEN", "Météo off", "GRID", "Météo marine on"), lines("meteo"))
        assertEquals(listOf("search", "add", "GRID", "Séries on"), lines("series"))
        assertEquals(listOf("search", "add", "no-result"), lines("agenda"))
        assertEquals(lines(), lines("  "))
        switch("Météo")
        switch("Météo marine")
        assertEquals(listOf("search", "add", "HIDDEN", "Météo on", "GRID", "Météo marine off"), lines("meteo"))
    }

    @Test
    fun `a refused save keeps the stored switches and says so once per press`() {
        harness.install("A", "B", "Keep")
        harness.hideInOrder("A", "B")
        actions.onEnter()
        val stored = lines()
        harness.storageFails = true
        switch("Keep")
        assertEquals(stored, lines())
        assertEquals(1, ShadowToast.shownToastCount())
        assertEquals("Votre choix n'a pas pu être enregistré", ShadowToast.getTextOfLatestToast())
        actions.onUnhideAll()
        assertEquals(stored, lines())
        assertEquals(2, ShadowToast.shownToastCount())
        harness.storageFails = false
        switch("Keep")
        assertEquals(setOf("com.a", "com.b", "com.keep"), harness.hiddenNow())
        assertEquals(2, ShadowToast.shownToastCount())
    }

    @Test
    fun `the first read of the apps counts as an entry`() {
        actions.onEnter()
        assertFalse(harness.apps.state.value.noApp)
        assertFalse(harness.apps.state.value.available)
        harness.install("A", "B", "C", "D", "E", "F", "G", "H")
        assertEquals("search", lines().first())
        assertTrue("H on" in lines())
    }
}
