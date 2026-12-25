/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = SygixOsApp::class)
class ProcessStartTest {
    private val app: SygixOsApp = ApplicationProvider.getApplicationContext()

    private fun built(name: String): Boolean {
        val field = AppGraph::class.java.getDeclaredField(name).apply { isAccessible = true }
        return (field.get(app.graph) as Lazy<*>).isInitialized()
    }

    private fun assertHeavyObjectsWait() =
        assertEquals(emptyList<String>(), listOf("tracking\$delegate", "programArtworkInstance", "defaultLauncherController\$delegate").filter(::built))

    @Test
    fun `starting the process builds neither tracking nor program images nor the home setup`() = assertHeavyObjectsWait()

    @Test
    fun `a changed package does not build them`() {
        app.sendBroadcast(Intent(Intent.ACTION_PACKAGE_REPLACED, Uri.parse("package:com.example")))
        shadowOf(Looper.getMainLooper()).idle()
        assertHeavyObjectsWait()
    }

    @Test
    fun `the accessibility service opening the home after boot does not build them`() = runTest {
        app.graph.bootStartDispatcher.onServiceConnected()
        assertHeavyObjectsWait()
    }

    @Test
    fun `the first activity creating the application objects does not build them`() {
        app.onUiStarted()
        assertHeavyObjectsWait()
    }
}
