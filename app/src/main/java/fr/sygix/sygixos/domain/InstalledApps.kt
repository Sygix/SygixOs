/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import fr.sygix.sygixos.model.TvApp

data class InstalledApps(val tv: List<TvApp> = emptyList(), val ordinary: List<TvApp> = emptyList()) {

    fun isOrdinary(packageName: String): Boolean = ordinary.any { it.packageName == packageName }

    fun ofLauncher(added: Set<String>): List<TvApp> = tv + ordinary.filter { it.packageName in added }

    fun shown(choices: GridChoices): List<TvApp> = ofLauncher(choices.added).filter { it.packageName !in choices.hidden }

    fun addable(choices: GridChoices): List<TvApp> =
        tv.filter { it.packageName in choices.hidden } + ordinary.filter { it.packageName !in choices.added }

    fun with(packageName: String, app: TvApp?): InstalledApps = InstalledApps(
        tv = tv.with(packageName, app?.takeIf { it.forTv }),
        ordinary = ordinary.with(packageName, app?.takeIf { !it.forTv }),
    )

    private fun List<TvApp>.with(packageName: String, app: TvApp?): List<TvApp> =
        (filter { it.packageName != packageName } + listOfNotNull(app)).sortedBy { it.packageName }
}
