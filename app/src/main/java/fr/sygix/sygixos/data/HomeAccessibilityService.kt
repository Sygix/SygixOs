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
import java.util.concurrent.Executor

class HomeAccessibilityService : AccessibilityService() {
    private val app get() = application as? SygixOsApp
    private val graph get() = app?.graph

    override fun getMainExecutor(): Executor = graph?.keyThread?.executor ?: super.getMainExecutor()

    override fun onServiceConnected() {
        super.onServiceConnected()
        val graph = graph ?: return
        graph.keyThread.run {
            graph.remoteKeys.connect(::filterKeys)
            onMain(::attach)
        }
    }

    override fun onSystemActionsChanged() = onMain { graph?.sleepControl?.connect(this) }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val graph = graph ?: return false
        val key = RemoteKeyEvent(
            keyCode = event.keyCode,
            scanCode = event.scanCode,
            deviceId = event.deviceId,
            down = event.action == KeyEvent.ACTION_DOWN,
            timeMs = event.eventTime,
            downTimeMs = event.downTime,
            canceled = event.isCanceled,
            repeatCount = event.repeatCount,
        )
        return graph.keyThread.ask { graph.remoteKeys.onKey(key) }
    }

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
        val graph = graph ?: return
        detach()
        graph.keyThread.run {
            graph.remoteKeys.disconnect()
            onMain(::detach)
        }
    }

    private fun attach() {
        graph?.accessibilityConnection?.update(true)
        graph?.remoteMessages?.attach(this)
        graph?.sleepControl?.connect(this)
        app?.onAccessibilityConnected()
    }

    private fun detach() {
        graph?.accessibilityConnection?.update(false)
        graph?.remoteMessages?.detach()
        graph?.sleepControl?.disconnect()
    }

    private fun onMain(task: () -> Unit) = baseContext.mainExecutor.execute(task)

    private fun filterKeys(active: Boolean) {
        val info = serviceInfo ?: return
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        info.flags = if (active) info.flags or flag else info.flags and flag.inv()
        serviceInfo = info
    }
}
