/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.net.Uri
import android.provider.Settings

class TvIntents(private val context: Context) {
    fun settings(): Intent? = resolve(Intent(Settings.ACTION_SETTINGS))

    fun sourcePanel(): Intent? = Intent("com.android.tv.action.VIEW_INPUTS").let { intent -> system(intent, activities(intent)) }

    fun liveTv(): Intent? = resolve(view(TvContract.Programs.CONTENT_URI, TvContract.Programs.CONTENT_TYPE))
        ?: resolve(view(TvContract.Channels.CONTENT_URI, TvContract.Channels.CONTENT_TYPE))

    fun input(id: String): Intent? =
        resolve(view(TvContract.buildChannelUriForPassthroughInput(id), TvContract.Channels.CONTENT_ITEM_TYPE))

    fun assistant(): Intent? = resolve(Intent(Intent.ACTION_VOICE_COMMAND)) ?: resolve(Intent(Intent.ACTION_ASSIST))

    private fun view(uri: Uri, type: String) = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)

    private fun resolve(intent: Intent): Intent? {
        val activities = activities(intent)
        return system(intent, activities) ?: intent.takeIf { activities.isNotEmpty() }
    }

    private fun system(intent: Intent, activities: List<ActivityInfo>): Intent? =
        activities.firstOrNull { it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            ?.let { Intent(intent).setClassName(it.packageName, it.name) }

    private fun activities(intent: Intent): List<ActivityInfo> =
        runCatching { context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrDefault(emptyList())
            .mapNotNull { it.activityInfo }.filter { it.exported && (it.permission == null || context.checkSelfPermission(it.permission) == PackageManager.PERMISSION_GRANTED) }
}

fun PackageManager.launchIntent(packageName: String): Intent? =
    getLeanbackLaunchIntentForPackage(packageName) ?: getLaunchIntentForPackage(packageName)
