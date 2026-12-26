/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.ui.MainActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LauncherSystemIntentsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val intents = LauncherSystemIntents { Intent(context, MainActivity::class.java) }

    @Test
    fun `internal boot and Home requests are distinct and explicitly targeted`() {
        val boot = intents.boot()
        assertTrue(intents.isBoot(boot))
        assertFalse(intents.isForegroundHome(boot))
        assertEquals(MainActivity::class.java.name, boot.component?.className)
        val home = intents.home(true)
        assertTrue(intents.isForegroundHome(home))
        assertFalse(intents.isBoot(home))
        assertFalse(intents.isForegroundHome(intents.home(false)))
    }

    @Test
    fun `exported activity callers cannot forge boot observation or foreground reset`() {
        val forged = Intent(context, MainActivity::class.java)
            .putExtra("fr.sygix.sygixos.LAUNCHER_SOURCE", "boot")
            .putExtra("fr.sygix.sygixos.LAUNCHER_TOKEN", "forged")
            .putExtra("fr.sygix.sygixos.LAUNCHER_FOREGROUND", true)
        assertFalse(intents.isBoot(forged))
        forged.putExtra("fr.sygix.sygixos.LAUNCHER_SOURCE", "accessibility")
        assertFalse(intents.isForegroundHome(forged))
        assertFalse(intents.isBoot(Intent(Intent.ACTION_MAIN)))
    }

    @Test
    fun `a requested action is read once and only from the process that asked for it`() {
        val action = RemoteAction.OpenScreen(SygixScreen.UP_NEXT)
        val intent = intents.request(action)
        assertFalse(intents.isBoot(intent))
        assertFalse(intents.isForegroundHome(intent))
        assertNull(LauncherSystemIntents { Intent(context, MainActivity::class.java) }.takeRequest(intent))
        assertEquals(action, intents.takeRequest(intent))
        assertNull(intents.takeRequest(intent))
        assertEquals(RemoteAction.ResumeWatching, intents.takeRequest(intents.request(RemoteAction.ResumeWatching)))
        assertNull(intents.takeRequest(intents.home(true)))
        assertNull(intents.takeRequest(Intent(Intent.ACTION_MAIN)))
    }
}
