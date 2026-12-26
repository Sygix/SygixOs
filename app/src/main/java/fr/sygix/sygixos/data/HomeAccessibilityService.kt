/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.domain.RemoteKeyEvent

class HomeAccessibilityService : AccessibilityService() {
    private val app get() = application as? SygixOsApp
    private val graph get() = app?.graph

    override fun onServiceConnected() {
        super.onServiceConnected()
        graph?.accessibilityConnection?.update(true)
        graph?.remoteMessages?.attach(this)
        graph?.remoteKeys?.connect(::filterKeys)
        graph?.sleepControl?.connect(this)
        app?.onAccessibilityConnected()
    }

    override fun onSystemActionsChanged() {
        graph?.sleepControl?.connect(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = graph?.remoteKeys?.onKey(
        RemoteKeyEvent(
            keyCode = event.keyCode,
            scanCode = event.scanCode,
            deviceId = event.deviceId,
            down = event.action == KeyEvent.ACTION_DOWN,
            timeMs = event.eventTime,
            downTimeMs = event.downTime,
            canceled = event.isCanceled,
            repeatCount = event.repeatCount,
        ),
    ) == true

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        graph?.accessibilityConnection?.update(false)
        graph?.remoteKeys?.disconnect()
        graph?.remoteMessages?.detach()
        graph?.sleepControl?.disconnect()
    }

    private fun filterKeys(active: Boolean) {
        val info = serviceInfo ?: return
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        info.flags = if (active) info.flags or flag else info.flags and flag.inv()
        serviceInfo = info
    }
}
