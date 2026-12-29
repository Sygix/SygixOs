/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.app.LocaleManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.LocaleList

class LocalizedPackages(private val pm: PackageManager, val locales: LocaleList, private val current: () -> LocaleList = { locales }) {
    private val chosen = Configuration().also { it.setLocales(locales) }
    private val configuration get() = chosen.takeUnless { locales == current() }

    fun resources(app: ApplicationInfo): Resources =
        if (configuration == null) pm.getResourcesForApplication(app) else pm.getResourcesForApplication(app, configuration)

    fun drawable(app: ApplicationInfo, resource: Int): Drawable? =
        if (configuration == null) pm.getDrawable(app.packageName, resource, app) else resources(app).getDrawable(resource, null)

    fun label(info: ResolveInfo): String {
        val activity = info.activityInfo
        val app = activity.applicationInfo
        return translated(app, info.nonLocalizedLabel to info.labelRes, activity.nonLocalizedLabel to activity.labelRes, app.nonLocalizedLabel to app.labelRes)
            ?: info.loadLabel(pm).toString()
    }

    fun label(app: ApplicationInfo): String =
        translated(app, app.nonLocalizedLabel to app.labelRes) ?: pm.getApplicationLabel(app).toString()

    fun label(packageName: String): String? = runCatching { label(pm.getApplicationInfo(packageName, 0)) }.getOrNull()

    private fun translated(app: ApplicationInfo, vararg labels: Pair<CharSequence?, Int>): String? {
        if (configuration == null) return null
        val (fixed, resource) = labels.firstOrNull { (text, resource) -> text != null || resource != 0 } ?: return null
        return if (fixed != null) null else runCatching { resources(app).getString(resource).trim() }.getOrNull()
    }
}

fun Context.localizedPackages(): LocalizedPackages {
    val manager = getSystemService(LocaleManager::class.java)
    val locales = manager.applicationLocales.toList() + manager.systemLocales.toList()
    return LocalizedPackages(packageManager, LocaleList(*locales.distinct().toTypedArray())) { applicationContext.resources.configuration.locales }
}
