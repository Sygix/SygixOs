/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.nio.ByteBuffer
import java.nio.ByteOrder

fun key(code: Int, value: Int) = intArrayOf(1, code, value)
fun scan(usage: Int) = intArrayOf(4, 4, usage)
fun sync() = intArrayOf(0, 0, 0)

fun records(wide: Boolean, vararg events: IntArray): ByteArray {
    val size = if (wide) 24 else 16
    val buffer = ByteBuffer.allocate(size * events.size).order(ByteOrder.nativeOrder())
    events.forEach { (type, code, value) ->
        repeat(size / 8 - 1) { buffer.putLong(0x0102030405060708) }
        buffer.putShort(type.toShort()).putShort(code.toShort()).putInt(value)
    }
    return buffer.array()
}
