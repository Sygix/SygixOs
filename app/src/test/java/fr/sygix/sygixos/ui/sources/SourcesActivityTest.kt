/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.media.tv.TvContract
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.assertNoTextOnlyIn
import fr.sygix.sygixos.coldStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SourcesActivityTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val foreground get() = (context as SygixOsApp).graph.foregroundTracker

    private fun launched(check: (ActivityController<SourcesActivity>) -> Unit) {
        Robolectric.buildActivity(SourcesActivity::class.java).use { check(it.setup()) }
    }

    private val packages = shadowOf(context.packageManager)
    private val liveTv = ComponentName("com.example.tv", "com.example.tv.Main")

    private fun installLiveTv() {
        packages.addOrUpdateActivity(ActivityInfo().apply {
            packageName = liveTv.packageName
            name = liveTv.className
            exported = true
            applicationInfo = ApplicationInfo().apply {
                packageName = liveTv.packageName
                flags = ApplicationInfo.FLAG_INSTALLED or ApplicationInfo.FLAG_SYSTEM
            }
        })
        packages.addIntentFilterForActivity(liveTv, IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme("content")
            addDataType(TvContract.Programs.CONTENT_TYPE)
        })
    }

    private fun ActivityController<SourcesActivity>.press(code: Int) {
        compose.runOnIdle { listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { get().dispatchKeyEvent(KeyEvent(it, code)) } }
        compose.waitForIdle()
    }

    private fun waitFor(tag: String) = compose.waitUntil(5_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `OK opens the focused source and closes the panel`() {
        installLiveTv()
        launched { panel ->
            waitFor("source-input-1")
            compose.onNodeWithTag("source-input-1").assertIsFocused()
            panel.press(KeyEvent.KEYCODE_DPAD_CENTER)
            compose.waitUntil(5_000) { compose.waitForIdle(); panel.get().isFinishing }
            assertEquals(liveTv, shadowOf(context as SygixOsApp).nextStartedActivity.component)
        }
    }

    @Test
    fun `a refused source says why, then Back closes the panel`() {
        installLiveTv()
        launched { panel ->
            waitFor("source-input-1")
            packages.deletePackage(liveTv.packageName)
            panel.press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitFor("source-error")
            compose.onNodeWithTag("source-error").assertIsDisplayed()
            compose.onNodeWithTag("source-input-1").assertIsFocused()
            assertFalse(panel.get().isFinishing)
            panel.press(KeyEvent.KEYCODE_BACK)
            assertTrue(panel.get().isFinishing)
        }
    }

    @Test
    fun `no text is in the language of the TV when SygixOs starts in another one`() {
        coldStart(tv = "en", language = "fr")
        installLiveTv()
        launched { panel ->
            waitFor("source-input-1")
            packages.deletePackage(liveTv.packageName)
            panel.press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitFor("source-error")
            compose.assertNoTextOnlyIn("en", shown = "fr", "source-panel")
        }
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
        compose.onNodeWithTag("source-panel").assertExists()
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
