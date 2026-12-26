/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import java.util.concurrent.Future
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.junit.rules.TestWatcher
import org.junit.runner.Description

class StuckTestGuard(private val schedule: (alarm: Runnable) -> Future<*> = ::everyTwoMinutes) : TestWatcher() {
    private var test: Thread? = null
    private var alarm: Future<*>? = null
    val watching @Synchronized get() = test != null
    var stuck = false
        @Synchronized get
        private set

    @Synchronized
    fun watch() {
        stuck = false
        test = Thread.currentThread()
        alarm = schedule(::interrupt)
    }

    @Synchronized
    fun release() {
        test = null
        alarm?.cancel(false)
        Thread.interrupted()
    }

    @Synchronized
    private fun interrupt() {
        stuck = watching
        test?.interrupt()
    }

    override fun starting(description: Description) = watch()

    override fun finished(description: Description) = release()
}

private val Alarms = ScheduledThreadPoolExecutor(1) { task -> Thread(task, "stuck-test-guard").apply { isDaemon = true } }
    .apply { removeOnCancelPolicy = true }

private fun everyTwoMinutes(alarm: Runnable): Future<*> = Alarms.scheduleWithFixedDelay(alarm, 2, 2, TimeUnit.MINUTES)
