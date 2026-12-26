/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider

private val app get() = ApplicationProvider.getApplicationContext<TestSygixOsApp>()

fun chooseLanguage(language: String) {
    app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
}

fun coldStart(tv: String, language: String) {
    chooseLanguage(language)
    app.resourcesAtStart = app.inLanguage(tv).resources
}

private fun Context.inLanguage(tag: String) = createConfigurationContext(Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) })
