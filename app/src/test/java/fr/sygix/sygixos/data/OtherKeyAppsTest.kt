/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.view.accessibility.AccessibilityManager
import fr.sygix.sygixos.R
import fr.sygix.sygixos.chooseLanguage
import fr.sygix.sygixos.coldStart
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.launchIn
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

    private fun service(name: String, label: String? = name, appFlags: Int = 0, canFilterKeys: Boolean = true) =
        AccessibilityServiceInfo().apply {
            val application = ApplicationInfo().apply {
                packageName = name
                nonLocalizedLabel = label
                labelRes = R.string.setup_debug_label
                sourceDir = context.applicationInfo.sourceDir
                publicSourceDir = context.applicationInfo.publicSourceDir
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
    fun `other key apps are named and sorted in the language of SygixOs and not the one of the TV`() = runTest {
        val published = mutableListOf<List<String>>()
        val inFrench = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("sv"))
            coldStart(tv = "fr", language = "es")
            manager.setEnabledAccessibilityServiceList(listOf(service("com.example.zapper", "Zapper"), service("com.example.open", "Öppen"), service("com.example.debug", label = null)))
            backgroundScope.launch { OtherKeyApps(context, StandardTestDispatcher(testScheduler)).apps.collect { apps -> published += apps.map { it.label } } }
            runCurrent()
            assertEquals(listOf(listOf("Depuración", "Öppen", "Zapper")), published)
            chooseLanguage("it")
            context.sendBroadcast(Intent(Intent.ACTION_LOCALE_CHANGED))
            shadowOf(context.mainLooper).idle()
            runCurrent()
            assertEquals(listOf("Debug", "Öppen", "Zapper"), published.last())
        } finally {
            Locale.setDefault(inFrench)
        }
    }

    @Test
    fun `a cancelled follower stops listening at once, without waiting for the thread that reads`() {
        fun receivers() = shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers.count { it.intentFilter.hasAction(Intent.ACTION_LOCALE_CHANGED) }
        val before = receivers()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val reading = StandardTestDispatcher()
        OtherKeyApps(context, reading).apps.launchIn(scope)
        reading.scheduler.runCurrent()
        assertEquals(before + 1, receivers())
        scope.cancel()
        assertEquals(before, receivers())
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
