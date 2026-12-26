/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.VolumeHold

class RemoteKeysLoop(private val reader: InputKeyReader, private val hold: VolumeHold, private val now: () -> Long) {
    private var reading = false

    @Volatile private var filtering = false

    fun setFiltering(active: Boolean) {
        filtering = active
        reader.wake()
    }

    fun run(stopped: () -> Unit) {
        runCatching { while (true) step() }
        stopped()
    }

    fun step() {
        if (filtering != reading) toggle()
        val timeout = hold.wakeAt?.let { (it - now()).coerceAtLeast(0).toInt() } ?: Forever
        reader.await(timeout).forEach { hold.on(it, now()) }
        if (filtering) hold.tick(now())
    }

    private fun toggle() {
        reading = !reading
        if (reading) return reader.open()
        reader.close()
        hold.stop()
    }

    private companion object {
        const val Forever = -1
    }
}
