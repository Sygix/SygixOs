/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.domain.HomeKeyEvent
import fr.sygix.sygixos.domain.HomeKeyFilter

class HomeAccessibilityService : AccessibilityService() {
    private val app get() = application as? SygixOsApp
    private val graph get() = app?.graph
    private val filter by lazy {
        HomeKeyFilter(
            foreground = { graph?.foregroundTracker?.isForeground == true },
            openHome = { wasForeground -> runCatching { graph?.let { startActivity(it.launcherIntents.home(wasForeground)) } } },
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        graph?.accessibilityConnection?.update(true)
        app?.onAccessibilityConnected()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = filter.filter(
        HomeKeyEvent(
            home = event.keyCode == KeyEvent.KEYCODE_HOME,
            down = event.action == KeyEvent.ACTION_DOWN,
            repeatCount = event.repeatCount,
            canceled = event.isCanceled,
        ),
        graph?.accessibilityConnection?.connected?.value == true,
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = filter.reset()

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
        filter.reset()
    }
}
