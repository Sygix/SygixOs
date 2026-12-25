/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class InputKeyDecoderTest {
    private val up = VolumeKey.UP.input
    private val down = VolumeKey.DOWN.input

    private fun decoder(wide: Boolean = true) = InputKeyDecoder(source = 7, keys = setOf(up, down), wide = wide)
    private fun InputKeyDecoder.read(records: ByteArray) = decode(records.copyOf(1_536), records.size)
    private fun pressed(key: InputKey) = InputKeyEvent(7, key, KeyMotion.PRESSED)
    private fun repeated(key: InputKey) = InputKeyEvent(7, key, KeyMotion.REPEATED)
    private fun released(key: InputKey) = InputKeyEvent(7, key, KeyMotion.RELEASED)

    private fun onEachRecordSize(check: (InputKeyDecoder, Boolean) -> Unit) = listOf(true, false).forEach { wide -> check(decoder(wide), wide) }

    @Test fun kernelCodesOfBothRecordSizes() = onEachRecordSize { decoder, wide ->
        assertEquals(listOf(pressed(up)), decoder.read(records(wide, key(115, 1), sync())))
        assertEquals(listOf(repeated(up), released(up)), decoder.read(records(wide, key(115, 2), sync(), key(115, 0), sync())))
        assertEquals(listOf(pressed(down), released(down)), decoder.read(records(wide, key(114, 1), sync(), key(114, 0), sync())))
    }

    @Test fun unnamedKeyIsRecognizedByItsUsage() = onEachRecordSize { decoder, wide ->
        assertEquals(listOf(pressed(up)), decoder.read(records(wide, scan(0x0c00e9), key(240, 1), sync())))
        assertEquals(listOf(repeated(up)), decoder.read(records(wide, key(240, 2), sync())))
        assertEquals(listOf(released(up)), decoder.read(records(wide, scan(0x0c00e9), key(240, 0), sync())))
        assertEquals(listOf(pressed(down)), decoder.read(records(wide, scan(0x0c00ea), key(240, 1), sync())))
    }

    @Test fun usageDoesNotOutliveItsReport() {
        assertEquals(emptyList<InputKeyEvent>(), decoder().read(records(true, scan(0x0c00e9), sync(), key(240, 1), sync(), key(240, 0), sync())))
    }

    @Test fun everyOtherKeyIsIgnored() = onEachRecordSize { decoder, wide ->
        val others = records(wide, key(113, 1), sync(), scan(0x0c0078), key(240, 1), sync(), key(240, 0), sync(), key(28, 1), intArrayOf(2, 0, 115), sync())
        assertEquals(emptyList<InputKeyEvent>(), decoder.read(others))
    }

    @Test fun droppedEventsReleaseTheHeldKeys() {
        val dropped = intArrayOf(0, 3, 0)
        assertEquals(listOf(pressed(up), released(up)), decoder().read(records(true, key(115, 1), sync(), dropped, dropped)))
    }

    @Test fun lostDeviceReleasesTheHeldKeysOnce() {
        val decoder = decoder()
        decoder.read(records(true, scan(0x0c00e9), key(240, 1), sync()))
        assertEquals(listOf(released(up)), decoder.releaseAll())
        assertEquals(emptyList<InputKeyEvent>(), decoder.releaseAll())
        assertEquals(emptyList<InputKeyEvent>(), decoder.read(records(true, key(240, 2), sync())))
    }

    @Test fun incompleteRecordIsIgnored() {
        val whole = records(true, key(115, 1), key(115, 0))
        assertEquals(listOf(pressed(up)), decoder().decode(whole, whole.size - 1))
        assertEquals(emptyList<InputKeyEvent>(), decoder().decode(whole, 0))
    }
}
