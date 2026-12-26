/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import fr.sygix.sygixos.data.AndroidLauncherSystemGateway
import fr.sygix.sygixos.data.HomeAccessibilityService
import fr.sygix.sygixos.data.PrivilegedCommands
import fr.sygix.sygixos.data.PrivilegedShell
import fr.sygix.sygixos.domain.SygixHomeComponent
import fr.sygix.sygixos.domain.SygixHomeService
import fr.sygix.sygixos.tracking.AndroidTrackingScheduler
import fr.sygix.sygixos.tracking.TrackingSyncWorker
import fr.sygix.sygixos.ui.MainActivity
import java.io.File
import java.lang.reflect.Modifier
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.w3c.dom.Element

@RunWith(AndroidJUnit4::class)
class InstalledIdentityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val service = "fr.sygix.sygixos/.data.HomeAccessibilityService"
    private val home = "fr.sygix.sygixos/.ui.MainActivity"
    private val worker = "fr.sygix.sygixos.tracking.TrackingSyncWorker"

    private fun nameOf(type: Class<*>) = ComponentName(context, type).flattenToShortString()

    private fun declared(variant: String, tag: String): List<String> {
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/$variant/AndroidManifest.xml"))
        val nodes = manifest.getElementsByTagName(tag)
        return (0 until nodes.length).map { (nodes.item(it) as Element).getAttribute("android:name") }
    }

    @Test
    fun `the accessibility service keeps the name Android stored when it was enabled`() {
        assertEquals(service, nameOf(HomeAccessibilityService::class.java))
        assertEquals(service, SygixHomeService)
        assertEquals(listOf(".data.HomeAccessibilityService"), declared("main", "service"))
        val installed = context.packageManager.queryIntentServices(
            Intent("android.accessibilityservice.AccessibilityService").setPackage(context.packageName), 0,
        ).map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name).flattenToShortString() }
        assertEquals(listOf(service), installed)
        for (stored in listOf(service, "fr.sygix.sygixos/fr.sygix.sygixos.data.HomeAccessibilityService")) {
            assertTrue(PrivilegedShell.ownService(stored))
            Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, stored)
            assertTrue(AndroidLauncherSystemGateway.serviceEnabledIn(context))
        }
        val command = PrivilegedCommands.accessibilityServices(0, listOf(SygixHomeService))
        assertEquals("settings --user 0 put secure enabled_accessibility_services '$service'", command)
        assertTrue(PrivilegedCommands.allowed(command))
    }

    @Test
    fun `the home activity keeps the name Android stored as the default home`() {
        assertEquals(home, nameOf(MainActivity::class.java))
        assertEquals(home, SygixHomeComponent)
        assertEquals(listOf(".ui.MainActivity", ".ui.sources.SourcesActivity"), declared("main", "activity"))
        assertEquals(listOf(".ui.MainActivity"), declared("perf", "activity"))
        val installed = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY,
        ).map { ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToShortString() }
        assertEquals(listOf(home), installed)
        val command = PrivilegedCommands.setHome(0, SygixHomeComponent)
        assertEquals("cmd package set-home-activity --user 0 $home", command)
        assertTrue(PrivilegedCommands.allowed(command))
    }

    @Test
    fun `a synchronization scheduled by an older version is still found and created`() {
        assertEquals(worker, TrackingSyncWorker::class.java.name)
        val constructor = Class.forName(worker).getDeclaredConstructor(Context::class.java, WorkerParameters::class.java)
        assertTrue(Modifier.isPublic(constructor.modifiers))
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val scheduler = AndroidTrackingScheduler(context)
        val works = WorkManager.getInstance(context)
        scheduler.enqueue("fixture")
        val scheduled = works.getWorkInfosForUniqueWork("tracking-fixture").get().single()
        assertEquals(WorkInfo.State.ENQUEUED, scheduled.state)
        assertTrue(worker in scheduled.tags)
        scheduler.cancel("fixture")
        assertEquals(WorkInfo.State.CANCELLED, works.getWorkInfosForUniqueWork("tracking-fixture").get().single().state)
    }
}
