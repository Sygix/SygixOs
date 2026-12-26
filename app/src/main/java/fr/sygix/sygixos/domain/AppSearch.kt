/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.text.Normalizer

class AppSearch(text: String) {
    private val wanted = text.trim().removeSuffix(".").trimEnd().folded()

    fun matches(name: String): Boolean = wanted in name.folded()

    companion object {
        const val MIN_APPS = 8
        private val Accents = Regex("\\p{Mn}+")

        private fun String.folded() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
            .replace(Accents, "")
            .replace("ß", "ss")
            .replace("œ", "oe")
            .replace("æ", "ae")
    }
}
