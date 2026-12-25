/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.nio.ByteBuffer
import java.nio.ByteOrder

class InputKeyDecoder(private val source: Int, private val keys: Set<InputKey>, wide: Boolean) {
    private val recordSize = if (wide) WideRecord else NarrowRecord
    private val held = mutableSetOf<InputKey>()
    private var usage = 0
    private var unnamed: InputKey? = null

    fun decode(bytes: ByteArray, length: Int): List<InputKeyEvent> {
        val buffer = ByteBuffer.wrap(bytes, 0, length).order(ByteOrder.nativeOrder())
        return (recordSize..length step recordSize).flatMap { end ->
            record(buffer.getShort(end - 8).toInt(), buffer.getShort(end - 6).toInt(), buffer.getInt(end - 4))
        }
    }

    fun releaseAll(): List<InputKeyEvent> {
        val released = held.map { InputKeyEvent(source, it, KeyMotion.RELEASED) }
        held.clear()
        unnamed = null
        return released
    }

    private fun record(type: Int, code: Int, value: Int): List<InputKeyEvent> {
        when (type) {
            Sync -> {
                usage = 0
                if (code == SyncDropped) return releaseAll()
            }
            Misc -> if (code == MiscScan) usage = value
            Key -> return listOfNotNull(event(code, value))
        }
        return emptyList()
    }

    private fun event(code: Int, value: Int): InputKeyEvent? {
        val key = if (code == KeyUnknown) unnamed(value) else keys.find { it.code == code }
        val motion = when (value) {
            Released -> KeyMotion.RELEASED
            Pressed -> KeyMotion.PRESSED
            else -> KeyMotion.REPEATED
        }
        if (key == null) return null
        if (motion == KeyMotion.RELEASED) held -= key else held += key
        return InputKeyEvent(source, key, motion)
    }

    private fun unnamed(value: Int): InputKey? {
        if (value == Pressed) unnamed = keys.find { usage in it.usages }
        return unnamed.also { if (value == Released) unnamed = null }
    }

    companion object {
        const val WideRecord = 24
        const val NarrowRecord = 16
        private const val Sync = 0
        private const val Key = 1
        private const val Misc = 4
        private const val SyncDropped = 3
        private const val MiscScan = 4
        private const val KeyUnknown = 240
        private const val Released = 0
        private const val Pressed = 1
    }
}
