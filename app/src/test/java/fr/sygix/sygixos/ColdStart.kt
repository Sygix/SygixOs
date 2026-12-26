/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals

private val app get() = ApplicationProvider.getApplicationContext<TestSygixOsApp>()

fun chooseLanguage(language: String) {
    app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
}

fun coldStart(tv: String, language: String) {
    chooseLanguage(language)
    app.resourcesAtStart = app.inLanguage(tv).resources
}

fun ComposeTestRule.assertNoTextOnlyIn(foreign: String, shown: String, screen: String) {
    val (unwanted, wanted) = listOf(foreign, shown).map { language ->
        val texts = app.inLanguage(language)
        R.string::class.java.fields.map { texts.getText(it.getInt(null)).toString() }
    }
    val patterns = (unwanted - wanted.toSet()).map { text -> text.split(Placeholder).joinToString(".+", transform = Regex::escape).toRegex() }
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { it.config[SemanticsProperties.Text] }.map { it.text }
    assertEquals(screen, emptyList<String>(), texts.filter { text -> patterns.any { it.matches(text) } })
}

private fun Context.inLanguage(tag: String) = createConfigurationContext(Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) })

private val Placeholder = Regex("%(\\d+\\$)?[sd]")
