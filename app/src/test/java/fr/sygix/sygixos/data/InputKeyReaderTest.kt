/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.KeyMotion
import fr.sygix.sygixos.domain.VolumeKey
import fr.sygix.sygixos.domain.key
import fr.sygix.sygixos.domain.records
import fr.sygix.sygixos.domain.sync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputKeyReaderTest {
    private val files = FakeInputFiles()
    private val reader = InputKeyReader(files, setOf(VolumeKey.UP.input), wide = true)

    private fun paths() = files.opened.values.toList()
    private fun press(path: String) = run {
        files.pending[path] = records(true, key(115, 1), sync())
        reader.await(-1)
    }

    @Test fun devicesAreOpenOnlyWhileReading() {
        reader.await(-1)
        assertEquals(0, files.opens)
        reader.open()
        reader.await(-1)
        assertEquals(listOf("event0", "event1"), paths())
        reader.close()
        assertTrue(files.opened.isEmpty())
        assertNull(files.changed)
        reader.open()
        reader.await(-1)
        assertEquals(listOf("event0", "event1"), paths())
    }

    @Test fun changeReportedAfterClosingOpensNothing() {
        reader.open()
        reader.await(-1)
        val late = files.changed
        reader.close()
        late?.invoke()
        reader.await(-1)
        assertTrue(files.opened.isEmpty())
    }

    @Test fun reconnectedRemoteIsReadAgainAsAnotherSource() {
        reader.open()
        reader.await(-1)
        val first = press("event1").single()
        files.listed = listOf("event0")
        files.pending["event1"] = null
        assertEquals(first.copy(motion = KeyMotion.RELEASED), reader.await(-1).single())
        assertEquals(listOf("event0"), paths())
        files.listed = listOf("event0", "event1")
        files.changed?.invoke()
        reader.await(-1)
        val second = press("event1").single()
        assertEquals(KeyMotion.PRESSED, second.motion)
        assertNotEquals(first.source, second.source)
    }

    @Test fun remoteRecreatedBeforeItsLossIsReadIsOpenedAgain() {
        reader.open()
        reader.await(-1)
        files.pending["event1"] = null
        reader.await(-1)
        reader.await(-1)
        assertEquals(listOf("event0", "event1"), paths())
    }

    @Test fun deviceIsOpenedOnceItsAccessIsSet() {
        files.refused += "event1"
        reader.open()
        reader.await(-1)
        assertEquals(listOf("event0"), paths())
        files.refused.clear()
        reader.await(-1)
        assertEquals(1, files.opens)
        files.changed?.invoke()
        reader.await(-1)
        assertEquals(listOf("event0", "event1"), paths())
        assertEquals(2, files.opens)
    }

    @Test fun oneReadableDeviceIsEnough() {
        assertTrue(reader.readable())
        assertTrue(files.opened.isEmpty())
        files.refused += "event0"
        assertTrue(reader.readable())
        files.refused += "event1"
        assertFalse(reader.readable())
        files.listed = null
        assertFalse(reader.readable())
        files.listed = emptyList()
        assertTrue(reader.readable())
    }
}
