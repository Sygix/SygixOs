/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.installActivity
import fr.sygix.sygixos.model.TvApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InstalledAppsSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val source = InstalledAppsSource(context)

    private fun install(pkg: String, vararg categories: String, activity: String = "Main", flags: Int = 0) = context.packageManager.installActivity(
        ResolveInfo().apply {
            nonLocalizedLabel = "$pkg $activity"
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.$activity"
                applicationInfo = ApplicationInfo().apply { packageName = pkg; this.flags = flags }
            }
        },
        *categories,
    )

    private fun tv() = source.tvApps().getOrThrow()

    private fun ordinary() = source.ordinaryApps(tv().map { it.packageName }.toSet()).getOrThrow()

    @Test
    fun `an app is read with its kind and whether it came with the TV, alone or with the others`() {
        install("com.tv", TV)
        install("com.phone", ORDINARY)
        install("com.system", ORDINARY, flags = ApplicationInfo.FLAG_SYSTEM)
        install("com.updated", TV, flags = ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)
        val tvApps = listOf(
            TvApp("com.tv", "com.tv Main", "com.tv.Main"),
            TvApp("com.updated", "com.updated Main", "com.updated.Main", system = true),
        )
        val ordinaryApps = listOf(
            TvApp("com.phone", "com.phone Main", "com.phone.Main", forTv = false),
            TvApp("com.system", "com.system Main", "com.system.Main", system = true, forTv = false),
        )
        assertEquals(tvApps.toSet(), tv().toSet())
        assertEquals(ordinaryApps.toSet(), ordinary().toSet())
        for (app in tvApps + ordinaryApps) assertEquals(app, source.app(app.packageName).getOrThrow())
    }

    @Test
    fun `an app with both icons is a TV app and one with several activities is listed once`() {
        install("com.both", TV, activity = "Tv")
        install("com.both", ORDINARY, activity = "Phone")
        install("com.many", ORDINARY, activity = "First")
        install("com.many", ORDINARY, activity = "Second")
        assertEquals(listOf("com.both.Tv"), tv().map { it.activityName })
        assertEquals("com.both.Tv", source.app("com.both").getOrThrow()?.activityName)
        assertEquals(listOf("com.many"), ordinary().map { it.packageName })
        assertEquals(ordinary().single(), source.app("com.many").getOrThrow())
    }

    @Test
    fun `an app that is disabled, absent or SygixOs itself is not an app of the grid`() {
        install("com.off", TV)
        install(context.packageName, TV, ORDINARY)
        context.packageManager.setApplicationEnabledSetting("com.off", PackageManager.COMPONENT_ENABLED_STATE_DISABLED, 0)
        assertEquals(emptyList<TvApp>(), tv() + ordinary())
        for (pkg in listOf("com.off", "com.absent", context.packageName)) assertEquals(pkg, Result.success(null), source.app(pkg))
    }

    @Test
    fun `a reading that fails is an error and never an empty list`() {
        val broken = InstalledAppsSource(object : ContextWrapper(context) {
            override fun getPackageManager(): PackageManager = throw IllegalStateException("unavailable")
        })
        assertTrue(broken.tvApps().isFailure)
        assertTrue(broken.ordinaryApps(emptySet()).isFailure)
        assertTrue(broken.app("com.tv").isFailure)
    }

    private companion object {
        const val TV = Intent.CATEGORY_LEANBACK_LAUNCHER
        const val ORDINARY = Intent.CATEGORY_LAUNCHER
    }
}
