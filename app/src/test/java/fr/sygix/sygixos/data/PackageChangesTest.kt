/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.domain.PackageChange
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class PackageChangesTest {
    private val app: SygixOsApp = ApplicationProvider.getApplicationContext()

    @Test
    fun `each package event is published under its own name and a language change concerns them all`() = runTest {
        val received = mutableListOf<PackageChange>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { app.graph.packageChanges.events.toList(received) }
        listOf(
            Intent(Intent.ACTION_PACKAGE_ADDED, Uri.parse("package:com.installed")),
            Intent(Intent.ACTION_PACKAGE_REPLACED, Uri.parse("package:com.updated")),
            Intent(Intent.ACTION_PACKAGE_CHANGED, Uri.parse("package:com.disabled")),
            Intent(Intent.ACTION_PACKAGE_REMOVED, Uri.parse("package:com.removed")),
            Intent(Intent.ACTION_LOCALE_CHANGED),
        ).forEach(app::sendBroadcast)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            listOf("com.installed", "com.updated", "com.disabled", "com.removed").map(PackageChange::One) + PackageChange.All,
            received,
        )
        assertEquals(received.size, app.graph.appArtwork.changes.value)
    }
}
