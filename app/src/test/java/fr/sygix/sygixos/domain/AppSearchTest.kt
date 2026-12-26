/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.text.Normalizer
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {
    private val language = Locale.getDefault()

    @After
    fun restoreLanguage() = Locale.setDefault(language)

    @Test
    fun `accents and capitals are ignored in the text and in the name of each language`() {
        mapOf(
            "en" to ("cafe tv" to "Café TV"),
            "fr" to ("meteo" to "Météo"),
            "de" to ("fernsehkuche" to "FERNSEHKÜCHE"),
            "es" to ("espana" to "ESPAÑA"),
            "it" to ("citta" to "Città"),
        ).forEach { (tag, search) ->
            val (typed, name) = search
            Locale.setDefault(Locale.forLanguageTag(tag))
            assertTrue(tag, AppSearch(typed).matches(name))
            assertTrue(tag, AppSearch(name).matches(typed))
            assertTrue(tag, AppSearch(typed.uppercase()).matches(name))
            assertTrue(tag, AppSearch(typed).matches(Normalizer.normalize(name, Normalizer.Form.NFD)))
        }
    }

    @Test
    fun `a joined letter is the same as its two letters`() {
        listOf("coeur" to "Cœur", "OEUVRE" to "œuvre", "strasse" to "Straße", "STRASSE" to "STRAẞE", "laetitia" to "Lætitia").forEach { (two, joined) ->
            assertTrue(joined, AppSearch(two).matches(joined))
            assertTrue(joined, AppSearch(joined).matches(two))
        }
    }

    @Test
    fun `capitals are the same when the TV is in Turkish`() {
        Locale.setDefault(Locale.forLanguageTag("tr"))
        assertTrue(AppSearch("PRIME VIDEO").matches("Prime Video"))
        assertTrue(AppSearch("istanbul").matches("İstanbul"))
    }

    @Test
    fun `the spaces around the text and its last full stop are ignored`() {
        listOf(" météo", "météo ", "Météo.", " Météo. ", "météo .").forEach { assertTrue(it, AppSearch(it).matches("Météo")) }
        assertFalse(AppSearch("mé téo").matches("Météo"))
        assertTrue(AppSearch("canal.").matches("Canal+"))
        assertTrue(AppSearch("france.tv").matches("france.tv"))
        assertFalse(AppSearch("france.tv").matches("france tv"))
    }

    @Test
    fun `each letter keeps the names that contain the text in their order`() {
        val names = listOf("Calculatrice", "METEO", "Météo", "Podcasts", "Thermomètre")
        fun found(text: String) = names.filter(AppSearch(text)::matches)
        assertEquals(listOf("METEO", "Météo", "Thermomètre"), found("m"))
        assertEquals(listOf("METEO", "Météo", "Thermomètre"), found("met"))
        assertEquals(listOf("METEO", "Météo"), found("mete"))
        assertEquals(emptyList<String>(), found("agenda"))
        listOf("", " ", ".").forEach { assertEquals(names, found(it)) }
    }
}
