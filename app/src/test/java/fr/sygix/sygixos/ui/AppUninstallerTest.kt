/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.coldStart
import fr.sygix.sygixos.model.TvApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
class AppUninstallerTest {
    private val base = ApplicationProvider.getApplicationContext<Context>()
    private val refreshed = mutableListOf<String>()
    private val uninstaller = AppUninstaller(CoroutineScope(Dispatchers.Unconfined)) { refreshed += it }
    private val started = mutableListOf<Intent>()

    private fun request(failure: RuntimeException? = null) {
        val activity = object : ContextWrapper(base) {
            override fun startActivity(intent: Intent) {
                failure?.let { throw it }
                started += intent
            }
        }
        uninstaller.request(activity, TvApp("com.video", "Vidéo"))
    }

    @Test
    fun `android may be asked to delete a package`() {
        val requested = base.packageManager.getPackageInfo(base.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue("android.permission.REQUEST_DELETE_PACKAGES" in requested)
    }

    @Test
    fun `the request names the package, stays in the task of SygixOs and asks for no result`() {
        request()
        val intent = started.single()
        assertEquals(Intent.ACTION_DELETE, intent.action)
        assertEquals("package:com.video", intent.dataString)
        assertEquals(0, intent.flags)
        assertNull(intent.extras)
        assertNull(ShadowToast.getLatestToast())
    }

    @Test
    fun `the app is read once, when SygixOs comes back`() {
        request()
        assertTrue(uninstaller.inProgress)
        assertEquals(emptyList<String>(), refreshed)
        uninstaller.onReturn()
        assertFalse(uninstaller.inProgress)
        uninstaller.onReturn()
        assertEquals(listOf("com.video"), refreshed)
    }

    @Test
    fun `a request that cannot be opened says so in the language of SygixOs and leaves nothing pending`() {
        coldStart(tv = "en", language = "fr")
        for (failure in listOf(ActivityNotFoundException(), SecurityException())) {
            ShadowToast.reset()
            request(failure)
            assertEquals("Impossible de désinstaller Vidéo", ShadowToast.getTextOfLatestToast())
            assertFalse(uninstaller.inProgress)
        }
        uninstaller.onReturn()
        assertEquals(emptyList<String>(), refreshed)
    }
}
