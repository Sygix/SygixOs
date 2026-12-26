/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.VolumeHold
import fr.sygix.sygixos.domain.VolumeKey
import fr.sygix.sygixos.domain.VolumeSteps
import fr.sygix.sygixos.domain.key
import fr.sygix.sygixos.domain.records
import fr.sygix.sygixos.domain.scan
import fr.sygix.sygixos.domain.sync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteKeysLoopTest {
    private var now = 0L
    private var refused = false
    private val sent = mutableListOf<String>()
    private val steps = object : VolumeSteps {
        override fun repeat(key: VolumeKey, count: Int, pressedAt: Long) { check(!refused); sent += "$key $count" }
        override fun end(key: VolumeKey, pressedAt: Long) { sent += "$key end" }
    }
    private val files = FakeInputFiles { now += it.coerceAtLeast(0) }
    private val reader = InputKeyReader(files, VolumeKey.entries.map(VolumeKey::input).toSet(), wide = true)
    private val loop = RemoteKeysLoop(reader, VolumeHold(steps, timeoutMs = 400, periodMs = 50)) { now }

    private fun filter() { loop.setFiltering(true); loop.step() }
    private fun send(path: String, vararg events: IntArray) { files.pending[path] = records(true, *events); loop.step() }

    @Test fun nothingIsReadWithoutFilter() {
        files.pending["event1"] = records(true, key(115, 1), sync())
        loop.step()
        assertEquals(0, files.opens)
        assertEquals(listOf(-1), files.timeouts)
    }

    @Test fun idleFilterSleepsUntilAnEvent() {
        filter()
        loop.step()
        assertEquals(listOf(-1, -1), files.timeouts)
    }

    @Test fun holdSleepsBetweenStepsUntilRelease() {
        filter()
        send("event1", key(115, 1), sync())
        repeat(3) { loop.step() }
        assertEquals(listOf("UP 1", "UP 2", "UP 3"), sent)
        assertEquals(listOf(400, 50, 50), files.timeouts.takeLast(3))
        send("event1", key(115, 0), sync())
        loop.step()
        assertEquals("UP end", sent.last())
        assertEquals(-1, files.timeouts.last())
    }

    @Test fun otherKeyDuringAHoldDoesNotDelayTheNextStep() {
        filter()
        send("event1", key(114, 1), sync())
        now += 390
        send("event0", scan(0x0c0078), key(240, 1), sync())
        assertEquals(10, files.timeouts.last())
        loop.step()
        assertEquals(listOf("DOWN 1"), sent)
    }

    @Test fun lostRemoteEndsTheHold() {
        filter()
        send("event1", key(115, 1), sync())
        loop.step()
        files.pending["event1"] = null
        files.listed = listOf("event0")
        repeat(3) { loop.step() }
        assertEquals(listOf("UP 1", "UP end"), sent)
    }

    @Test fun refusedVolumeStopsTheLoopAndReportsItOnce() {
        refused = true
        var stops = 0
        filter()
        files.pending["event1"] = records(true, key(115, 1), sync())
        loop.run { stops++ }
        assertEquals(1, stops)
        assertEquals(400L, now)
        assertTrue(sent.isEmpty())
    }

    @Test fun filterStoppedDuringAHoldEndsIt() {
        filter()
        send("event1", key(115, 1), sync())
        loop.step()
        loop.setFiltering(false)
        repeat(2) { loop.step() }
        assertEquals(listOf("UP 1", "UP end"), sent)
        assertTrue(files.opened.isEmpty())
        loop.setFiltering(true)
        loop.step()
        send("event1", key(115, 2), sync())
        loop.step()
        assertEquals(listOf("UP 1", "UP end"), sent)
    }
}
