/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface ForegroundState {
    val isForeground: Boolean
}

class ForegroundTracker : ForegroundState, Application.ActivityLifecycleCallbacks {

    private val started = AtomicInteger(0)
    private val mutableForeground = MutableStateFlow(false)
    private val mutableActive = MutableStateFlow(false)
    val foreground: StateFlow<Boolean> = mutableForeground.asStateFlow()
    val active: StateFlow<Boolean> = mutableActive.asStateFlow()

    override val isForeground: Boolean get() = started.get() > 0

    override fun onActivityStarted(activity: Activity) {
        started.incrementAndGet()
        mutableForeground.value = isForeground
    }

    override fun onActivityStopped(activity: Activity) {
        started.updateAndGet { (it - 1).coerceAtLeast(0) }
        mutableForeground.value = isForeground
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    @Volatile var resumed: java.lang.ref.WeakReference<Activity>? = null
        private set

    override fun onActivityResumed(activity: Activity) {
        resumed = java.lang.ref.WeakReference(activity)
        mutableActive.value = true
    }

    override fun onActivityPaused(activity: Activity) {
        if (resumed?.get() !== activity) return
        resumed = null
        mutableActive.value = false
    }
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
