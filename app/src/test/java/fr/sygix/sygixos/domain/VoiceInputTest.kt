/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceInputTest {
    private fun spoken(language: AppLanguage, vararg tv: String) = language.spokenOn(tv.map(Locale::forLanguageTag))

    @Test
    fun `the region of the TV is kept when it speaks the language of SygixOs`() {
        assertEquals("fr-CA", spoken(AppLanguage.FRENCH, "fr-CA"))
        assertEquals("es-419", spoken(AppLanguage.SPANISH, "pt-BR", "es-419"))
        assertEquals("de-AT", spoken(AppLanguage.GERMAN, "de-AT-u-fw-mon-mu-celsius"))
    }

    @Test
    fun `each language has a region when the TV has none for it`() {
        val spoken = AppLanguage.entries.associateWith { spoken(it, "ja-JP", it.tag) }
        val expected = mapOf(
            AppLanguage.GERMAN to "de-DE",
            AppLanguage.ENGLISH to "en-US",
            AppLanguage.SPANISH to "es-ES",
            AppLanguage.FRENCH to "fr-FR",
            AppLanguage.ITALIAN to "it-IT",
        )
        assertEquals(expected, spoken)
    }
}
