/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import fr.sygix.sygixos.model.TvApp

object SettingsOrdering {

    fun sources(apps: List<TvApp>, counts: Map<String, Int>, names: Comparator<String>): List<TvApp> {
        val byLabel = compareBy<TvApp, String>(names) { it.label }
        val (publishing, silent) = apps.partition { (counts[it.packageName] ?: 0) > 0 }
        return publishing.sortedWith(compareByDescending<TvApp> { counts.getValue(it.packageName) }.then(byLabel)) +
            silent.sortedWith(byLabel)
    }

    fun hidden(apps: List<TvApp>, dates: Map<String, Long?>, names: Comparator<String>): List<TvApp> {
        val (dated, undated) = apps.partition { dates[it.packageName] != null }
        return dated.sortedByDescending { dates.getValue(it.packageName) } + undated.sortedWith(compareBy(names) { it.label })
    }
}
