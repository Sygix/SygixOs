/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.model.TvApp
import java.util.Locale

class FakeInstalledApps(vararg apps: TvApp) : InstalledAppsReader {
    private val installed = apps.associateByTo(LinkedHashMap()) { it.packageName }
    val reads = mutableListOf<String>()
    var failing: Set<String> = emptySet()
    var locale: Locale = Locale.FRENCH

    fun install(vararg apps: TvApp) = apps.forEach { installed[it.packageName] = it }

    fun uninstall(packageName: String) {
        installed.remove(packageName)
    }

    override fun language() = locale

    override fun tvApps() = read(TV) { installed.values.filter { it.forTv } }

    override fun ordinaryApps(tvPackages: Set<String>) = read(ORDINARY) { installed.values.filter { !it.forTv && it.packageName !in tvPackages } }

    override fun app(packageName: String) = read(packageName) { installed[packageName] }

    private fun <T> read(what: String, value: () -> T): Result<T> {
        reads += what
        return if (what in failing) Result.failure(IllegalStateException("unavailable")) else Result.success(value())
    }

    companion object {
        const val TV = "tv"
        const val ORDINARY = "ordinary"
    }
}
