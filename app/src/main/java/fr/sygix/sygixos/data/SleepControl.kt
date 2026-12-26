/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SleepControl {
    private val mutableAvailable = MutableStateFlow(false)
    val available: StateFlow<Boolean> = mutableAvailable.asStateFlow()

    @Volatile private var service: AccessibilityService? = null

    fun connect(service: AccessibilityService) {
        this.service = service
        mutableAvailable.value = runCatching { service.systemActions.any { it.id == LOCK_SCREEN } }.getOrDefault(false)
    }

    fun disconnect() {
        mutableAvailable.value = false
        service = null
    }

    fun sleep(): Boolean = service?.performGlobalAction(LOCK_SCREEN) == true

    private companion object {
        const val LOCK_SCREEN = AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
    }
}
