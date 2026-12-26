/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.os.Handler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowPausedLooper

@OptIn(ExperimentalCoroutinesApi::class)
fun <T> TestSygixOsApp.awaitOnMain(block: suspend CoroutineScope.() -> T): T {
    val work = CoroutineScope(Dispatchers.Default).async(block = block)
    work.invokeOnCompletion { Handler(mainLooper).post { } }
    val main = shadowOf(mainLooper) as ShadowPausedLooper
    main.idle()
    while (!work.isCompleted) {
        main.poll(0)
        if (guard.stuck) throw InterruptedException()
        main.idle()
    }
    return work.getCompleted()
}
