/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class OtherKeyAppsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = shadowOf(context.getSystemService(AccessibilityManager::class.java))

    private fun service(name: String, label: String = name, appFlags: Int = 0, canFilterKeys: Boolean = true) =
        AccessibilityServiceInfo().apply {
            val application = ApplicationInfo().apply {
                packageName = name
                nonLocalizedLabel = label
                flags = appFlags
            }
            val info = ResolveInfo().apply {
                serviceInfo = ServiceInfo().apply {
                    packageName = name
                    this.name = "$name.Service"
                    applicationInfo = application
                }
            }
            AccessibilityServiceInfo::class.java.getDeclaredField("mResolveInfo").apply { isAccessible = true }.set(this, info)
            val capability = if (canFilterKeys) AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS else 0
            AccessibilityServiceInfo::class.java.getMethod("setCapabilities", Int::class.javaPrimitiveType).invoke(this, capability)
        }

    @Test
    fun `only enabled services of user apps that can filter keys count, and their changes are followed`() = runTest {
        val published = mutableListOf<List<KeyApp>>()
        val ignored = listOf(
            service(context.packageName),
            service("com.example.reader", appFlags = ApplicationInfo.FLAG_SYSTEM),
            service("com.example.updated", appFlags = ApplicationInfo.FLAG_UPDATED_SYSTEM_APP),
            service("com.example.gestures", canFilterKeys = false),
        )
        manager.setEnabledAccessibilityServiceList(ignored)
        val watching = launch { OtherKeyApps(context, StandardTestDispatcher(testScheduler)).apps.toList(published) }
        runCurrent()

        manager.setEnabledAccessibilityServiceList(ignored + service("com.example.zapper", "Zapper") + service("com.example.screens", "Écrans") + service("com.example.buttons", "buttons"))
        runCurrent()
        manager.setEnabledAccessibilityServiceList(ignored)
        runCurrent()
        val apps = listOf(KeyApp("com.example.buttons", "buttons"), KeyApp("com.example.screens", "Écrans"), KeyApp("com.example.zapper", "Zapper"))
        assertEquals(listOf(emptyList(), apps, emptyList()), published)

        watching.cancelAndJoin()
        manager.setEnabledAccessibilityServiceList(listOf(service("com.example.zapper")))
        runCurrent()
        assertEquals(3, published.size)
    }

    @Test
    fun `an unreadable list keeps the apps already known, and the next change is read`() = runTest {
        val published = mutableListOf<List<KeyApp>>()
        val unreadable = service("com.example.broken").apply {
            resolveInfo.serviceInfo.applicationInfo = object : ApplicationInfo() {
                override fun loadLabel(manager: PackageManager): CharSequence = error("unreadable")
            }.apply { packageName = "com.example.broken" }
        }
        manager.setEnabledAccessibilityServiceList(listOf(unreadable))
        backgroundScope.launch { OtherKeyApps(context, StandardTestDispatcher(testScheduler)).apps.toList(published) }
        runCurrent()
        assertEquals(listOf(emptyList<KeyApp>()), published)

        val known = listOf(KeyApp("com.example.zapper", "Zapper"))
        listOf(service("com.example.zapper", "Zapper"), unreadable).forEach {
            manager.setEnabledAccessibilityServiceList(listOf(it))
            runCurrent()
            assertEquals(listOf(emptyList(), known), published)
        }
        manager.setEnabledAccessibilityServiceList(emptyList())
        runCurrent()
        assertEquals(listOf(emptyList(), known, emptyList()), published)
    }
}
