/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

enum class VolumeKey(val input: InputKey) {
    UP(InputKey(code = 115, usages = setOf(0x0c00e9, 0x070080))),
    DOWN(InputKey(code = 114, usages = setOf(0x0c00ea, 0x070081))),
}

interface VolumeSteps {
    fun repeat(key: VolumeKey, count: Int, pressedAt: Long)
    fun end(key: VolumeKey, pressedAt: Long)
}

class VolumeHold(
    private val steps: VolumeSteps,
    private val timeoutMs: Long,
    private val periodMs: Long,
    private val longestMs: Long = 10_000,
) {
    private class Press(val source: Int, val key: VolumeKey, val at: Long, var nextAt: Long?) {
        var count = 0
    }

    private var press: Press? = null

    val wakeAt: Long? get() = press?.nextAt

    fun on(event: InputKeyEvent, now: Long) {
        val key = VolumeKey.entries.find { it.input == event.key } ?: return
        val current = press?.takeIf { it.source == event.source }
        when {
            event.motion == KeyMotion.RELEASED -> if (current != null) stop()
            current?.key == key -> current.nextAt = null
            event.motion == KeyMotion.PRESSED -> {
                stop()
                press = Press(event.source, key, now, now + timeoutMs)
            }
        }
    }

    fun tick(now: Long) {
        val current = press ?: return
        val due = current.nextAt ?: return
        when {
            now < due -> return
            now - current.at >= longestMs -> stop()
            else -> {
                current.count++
                current.nextAt = now + periodMs
                steps.repeat(current.key, current.count, current.at)
            }
        }
    }

    fun stop() {
        val ended = press ?: return
        press = null
        if (ended.count > 0) steps.end(ended.key, ended.at)
    }
}
