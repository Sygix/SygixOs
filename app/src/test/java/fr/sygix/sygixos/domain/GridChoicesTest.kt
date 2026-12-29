/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import fr.sygix.sygixos.model.TvApp
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridChoicesTest {
    private val alphabet = alphabetical(Locale.FRENCH)
    private fun tv(name: String) = TvApp(name, name)
    private fun phone(name: String) = TvApp(name, name, forTv = false)

    private var installed = InstalledApps(tv = listOf(tv("a"), tv("b"), tv("c")), ordinary = listOf(phone("aa"), phone("bb")))

    private fun grid(choices: GridChoices) = AppCatalog.grid(installed.shown(choices), alphabet, choices.order).map { it.packageName }

    private fun addable(choices: GridChoices) = installed.addable(choices).map { it.packageName }

    @Test
    fun `the apps to add are the ordinary ones left out and the hidden ones still installed`() {
        val choices = GridChoices(pinned = listOf("b"), hidden = setOf("c", "gone"), added = setOf("aa"))
        assertEquals(listOf("a", "aa", "b"), grid(choices))
        assertEquals(listOf("c", "bb"), addable(choices))
        val all = choices.add("c", installed, alphabet).add("bb", installed, alphabet)
        assertEquals(emptyList<String>(), addable(all))
        assertEquals(listOf("a"), addable(all.remove("a", installed)))
        assertEquals(listOf("bb"), addable(all.remove("bb", installed)))
    }

    @Test
    fun `an added app takes the last place with or without a chosen order`() {
        assertEquals(listOf("a", "b", "c", "aa"), grid(GridChoices().add("aa", installed, alphabet)))
        assertEquals(listOf("a", "b", "c", "bb", "aa"), grid(GridChoices().add("bb", installed, alphabet).add("aa", installed, alphabet)))
        val chosen = GridChoices(order = listOf("c", "gone", "a"), hidden = setOf("c"))
        val added = chosen.add("aa", installed, alphabet)
        assertEquals(listOf("c", "gone", "a", "b", "aa"), added.order)
        assertEquals(listOf("a", "b", "aa"), grid(added))
        installed = installed.with("a0", tv("a0"))
        assertEquals(listOf("a", "b", "aa", "a0"), grid(added))
    }

    @Test
    fun `an app shown again returns to its place without its pin`() {
        val choices = GridChoices(pinned = listOf("b"), order = listOf("c", "b", "a"))
        val hidden = choices.remove("b", installed)
        assertEquals(listOf("c", "a"), grid(hidden))
        val back = hidden.add("b", installed, alphabet)
        assertEquals(listOf("c", "b", "a"), grid(back))
        assertEquals(emptyList<String>(), back.pinned)
    }

    @Test
    fun `an added app keeps its place and its pin through an update, a reinstallation and a TV icon`() {
        val choices = GridChoices(pinned = listOf("aa"), order = listOf("a", "aa", "b", "c"), added = setOf("aa"))
        val apps = installed
        assertEquals(listOf("a", "aa", "b", "c"), grid(choices))
        installed = apps.with("aa", null)
        assertEquals(listOf("a", "b", "c"), grid(choices))
        installed = installed.with("aa", phone("aa"))
        assertEquals(listOf("a", "aa", "b", "c"), grid(choices))
        installed = installed.with("aa", tv("aa"))
        assertEquals(listOf("a", "aa", "b", "c"), grid(choices))
        assertEquals(listOf("aa"), AppCatalog.dock(installed.shown(choices), choices.pinned).map { it.packageName })
        val hidden = choices.remove("aa", installed)
        assertEquals(setOf("aa"), hidden.hidden)
        assertEquals(emptySet<String>(), hidden.added)
    }

    @Test
    fun `an added app taken out loses its place and its pin and is not hidden`() {
        val choices = GridChoices(pinned = listOf("aa", "b"), order = listOf("aa", "a", "b", "c"), added = setOf("aa"))
        val out = choices.remove("aa", installed)
        assertEquals(GridChoices(pinned = listOf("b"), order = listOf("a", "b", "c")), out)
        assertEquals(listOf("a", "b", "c", "aa"), grid(out.add("aa", installed, alphabet)))
    }

    @Test
    fun `a hidden app that lost its TV icon is added at the end`() {
        installed = InstalledApps(tv = listOf(tv("a"), tv("b")), ordinary = listOf(phone("c")))
        val hidden = GridChoices(order = listOf("c", "a", "b"), hidden = setOf("c"))
        assertEquals(listOf("c"), addable(hidden))
        val added = hidden.add("c", installed, alphabet)
        assertEquals(listOf("a", "b", "c"), grid(added))
        assertEquals(emptySet<String>(), added.hidden)
    }

    @Test
    fun `apps taken out during a visit find their place and their pin whatever the order of return`() {
        val choices = GridChoices(pinned = listOf("aa", "bb", "a"), order = listOf("b", "aa", "bb", "a", "c"), added = setOf("aa", "bb"))
        val first = choices.remove("aa", installed)
        val both = first.remove("bb", installed)
        val placeOfFirst = choices.placeOf("aa")
        val placeOfSecond = first.placeOf("bb")
        assertEquals(choices, both.restore("aa", placeOfFirst, installed, alphabet).restore("bb", placeOfSecond, installed, alphabet))
        assertEquals(choices, both.restore("bb", placeOfSecond, installed, alphabet).restore("aa", placeOfFirst, installed, alphabet))
        val hidden = choices.remove("a", installed)
        assertEquals(choices, hidden.restore("a", choices.placeOf("a"), installed, alphabet))
    }

    @Test
    fun `a pin is not restored in a dock filled meanwhile nor to an app that had none`() {
        val names = (1..7).map { "p$it" }
        installed = InstalledApps(tv = names.map(::tv))
        val choices = GridChoices(pinned = names.take(6))
        val place = choices.placeOf("p1")
        val filled = choices.remove("p1", installed).let { it.copy(pinned = it.pinned + "p7") }
        assertEquals(filled.pinned, filled.restore("p1", place, installed, alphabet).pinned)
        assertNull(choices.placeOf("p7").nextInDock)
    }
}
