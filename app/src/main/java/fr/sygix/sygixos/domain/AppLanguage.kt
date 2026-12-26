/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.util.Locale

enum class AppLanguage(val tag: String, val nativeName: String, val speechTag: String) {
    GERMAN("de", "Deutsch", "de-DE"),
    ENGLISH("en", "English", "en-US"),
    SPANISH("es", "Español", "es-ES"),
    FRENCH("fr", "Français", "fr-FR"),
    ITALIAN("it", "Italiano", "it-IT"),
    ;

    companion object {
        val Fallback = ENGLISH

        fun of(locale: Locale): AppLanguage? = entries.firstOrNull { it.tag == locale.language }

        fun resolve(locales: List<Locale>): AppLanguage? = locales.firstNotNullOfOrNull(::of)
    }
}

data class LanguageState(val selected: AppLanguage? = null, val system: AppLanguage? = null) {
    val effective: AppLanguage get() = selected ?: system ?: AppLanguage.Fallback
}
