/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import fr.sygix.sygixos.model.TvApp
import java.util.Locale

interface InstalledAppsReader {
    fun language(): Locale
    fun tvApps(): Result<List<TvApp>>
    fun ordinaryApps(tvPackages: Set<String>): Result<List<TvApp>>
    fun app(packageName: String): Result<TvApp?>
}

class InstalledAppsSource(private val context: Context) : InstalledAppsReader {

    override fun language(): Locale = context.inAppLocale()

    override fun tvApps(): Result<List<TvApp>> = runCatching { query(Intent.CATEGORY_LEANBACK_LAUNCHER) }

    override fun ordinaryApps(tvPackages: Set<String>): Result<List<TvApp>> =
        runCatching { query(Intent.CATEGORY_LAUNCHER, except = tvPackages) }

    override fun app(packageName: String): Result<TvApp?> = runCatching {
        query(Intent.CATEGORY_LEANBACK_LAUNCHER, packageName).firstOrNull() ?: query(Intent.CATEGORY_LAUNCHER, packageName).firstOrNull()
    }

    private fun query(category: String, packageName: String? = null, except: Set<String> = emptySet()): List<TvApp> {
        val pm = context.packageManager
        val packages = context.localizedPackages()
        val skipped = except + context.packageName
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(packageName), 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in skipped }
            .map { info ->
                val activity = info.activityInfo
                TvApp(
                    packageName = activity.packageName,
                    label = packages.label(info).ifEmpty { activity.packageName },
                    activityName = activity.name,
                    system = activity.applicationInfo.flags and SYSTEM_FLAGS != 0,
                    forTv = category == Intent.CATEGORY_LEANBACK_LAUNCHER,
                )
            }
    }

    private companion object {
        const val SYSTEM_FLAGS = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
    }
}
