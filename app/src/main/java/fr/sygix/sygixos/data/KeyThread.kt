/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher

class KeyThread(parent: CoroutineScope) : AutoCloseable {
    private val thread = HandlerThread("SygixOs-keys", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    val looper: Looper = thread.looper
    private val handler = Handler(looper)
    private val job = SupervisorJob(parent.coroutineContext[Job])
    val scope = CoroutineScope(parent.coroutineContext + job + handler.asCoroutineDispatcher())
    val executor = Executor { handler.post(it) }

    fun run(task: () -> Unit) {
        if (looper.isCurrentThread) task() else handler.post(task)
    }

    fun <T> ask(question: () -> T): T {
        if (looper.isCurrentThread) return question()
        val answer = FutureTask(question)
        check(handler.post(answer))
        return answer.get()
    }

    override fun close() {
        job.invokeOnCompletion { thread.quitSafely() }
        job.cancel()
        thread.join()
    }
}
