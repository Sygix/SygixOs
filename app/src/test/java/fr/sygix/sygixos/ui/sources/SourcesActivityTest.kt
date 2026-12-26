/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.SygixOsApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SourcesActivityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val foreground get() = (context as SygixOsApp).graph.foregroundTracker

    private fun launched(check: (ActivityController<SourcesActivity>) -> Unit) {
        Robolectric.buildActivity(SourcesActivity::class.java).use { check(it.setup()) }
    }

    @Test
    fun `the panel is closed to other apps, has its own task and stays out of the recent apps`() {
        val info = context.packageManager.getActivityInfo(ComponentName(context, SourcesActivity::class.java), 0)
        assertFalse(info.exported)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_INSTANCE, info.launchMode)
        assertTrue(info.taskAffinity.isNullOrEmpty())
        assertTrue(info.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS != 0)
        val translucent = TypedValue()
        assertTrue(ContextThemeWrapper(context, info.theme).theme.resolveAttribute(android.R.attr.windowIsTranslucent, translucent, true))
        assertTrue(translucent.data != 0)
    }

    @Test
    fun `the button that opened the panel closes it`() = launched { panel ->
        assertFalse(panel.get().isFinishing)
        panel.pause().newIntent(Intent(context, SourcesActivity::class.java))
        assertTrue(panel.get().isFinishing)
    }

    @Test
    fun `the panel closes as soon as something covers it, not when it is recreated`() = launched { panel ->
        panel.recreate()
        assertFalse(panel.get().isFinishing)
        panel.pause().stop()
        assertTrue(panel.get().isFinishing)
    }

    @Test
    fun `the panel does not bring SygixOs to the foreground`() = launched {
        assertFalse(foreground.isForeground)
        assertFalse(foreground.foreground.value)
        assertFalse(foreground.active.value)
    }
}
