/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import android.view.accessibility.AccessibilityManager
import fr.sygix.sygixos.domain.KeyService
import fr.sygix.sygixos.domain.alphabetical
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.withContext

data class KeyApp(val packageName: String, val label: String)

class OtherKeyApps(private val context: Context, dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    private val manager = context.getSystemService(AccessibilityManager::class.java)

    private val services: Flow<Unit> = callbackFlow {
        val listener = AccessibilityManager.AccessibilityServicesStateChangeListener { trySend(Unit) }
        manager.addAccessibilityServicesStateChangeListener(Runnable::run, listener)
        send(Unit)
        awaitClose { manager.removeAccessibilityServicesStateChangeListener(listener) }
    }

    val apps: Flow<List<KeyApp>> = merge(services, context.broadcasts(Intent.ACTION_LOCALE_CHANGED)).conflate().runningFold<Unit, List<KeyApp>?>(null) { known, _ ->
        withContext(dispatcher) {
            runCatching(::read).onFailure { Log.w("OtherKeyApps", "unreadable accessibility services", it) }.getOrDefault(known.orEmpty())
        }
    }.filterNotNull().distinctUntilChanged()

    private fun read(): List<KeyApp> {
        val packages = context.localizedPackages()
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .mapNotNull { service -> service.resolveInfo?.serviceInfo?.applicationInfo?.let { service to it } }
            .filter { (service, app) ->
                KeyService(
                    packageName = app.packageName,
                    system = app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                    canFilterKeys = service.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS != 0,
                ).isOtherKeyApp(context.packageName)
            }
            .map { (_, app) -> KeyApp(app.packageName, packages.label(app)) }
            .distinctBy(KeyApp::packageName)
            .sortedWith(compareBy(alphabetical(context.inAppLocale()), KeyApp::label))
    }
}
