/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

@RunWith(AndroidJUnit4::class)
class SygixOsAppTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val app = object : SygixOsApp() {
        init { attachBaseContext(context) }
    }

    @Test
    fun `a storage error nobody handles is logged and leaves the launcher running`() = runTest {
        val failures = listOf(IOException("No space left on device"), SQLiteFullException("database or disk is full"))
        failures.forEach { failure -> app.graph.scope.launch { throw failure }.join() }
        assertEquals(failures, ShadowLog.getLogsForTag("SygixOs").map { it.throwable })
        var alive = false
        app.graph.scope.launch { alive = true }.join()
        assertEquals(true, alive)
    }

    @Test
    fun `a programming error in the application scope still crashes`() {
        assertThrows(IllegalStateException::class.java) {
            runTest { app.graph.scope.launch { error("bug") }.join() }
        }
    }

    @Test
    fun `boot count comes from the global setting and is absent without it`() {
        assertNull(app.bootCount())
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 5)
        assertEquals(5, app.bootCount())
    }
}
