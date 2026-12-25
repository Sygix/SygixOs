/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VolumeHoldTest {
    private var now = 1_000L
    private val sent = mutableListOf<String>()
    private val steps = object : VolumeSteps {
        override fun repeat(key: VolumeKey, count: Int, pressedAt: Long) { sent += "$key $count @${now - pressedAt}" }
        override fun end(key: VolumeKey, pressedAt: Long) { sent += "$key end @${now - pressedAt}" }
    }
    private val hold = VolumeHold(steps, timeoutMs = 400, periodMs = 50, longestMs = 2_000)

    private fun advance(ms: Long) {
        val until = now + ms
        while (true) {
            val due = hold.wakeAt?.takeIf { it <= until } ?: break
            now = maxOf(now, due)
            hold.tick(now)
        }
        now = until
    }

    private fun press(key: VolumeKey, source: Int = 1) = send(key, KeyMotion.PRESSED, source)
    private fun repeatItself(key: VolumeKey) = send(key, KeyMotion.REPEATED, 1)
    private fun release(key: VolumeKey, source: Int = 1) = send(key, KeyMotion.RELEASED, source)
    private fun send(key: VolumeKey, motion: KeyMotion, source: Int) = hold.on(InputKeyEvent(source, key.input, motion), now)

    @Test fun shortPressAddsNothing() {
        press(VolumeKey.UP)
        advance(399)
        release(VolumeKey.UP)
        advance(5_000)
        assertEquals(emptyList<String>(), sent)
        assertNull(hold.wakeAt)
    }

    @Test fun holdRepeatsAtTheRhythmOfAndroidUntilRelease() {
        press(VolumeKey.DOWN)
        advance(600)
        assertEquals(listOf("DOWN 1 @400", "DOWN 2 @450", "DOWN 3 @500", "DOWN 4 @550", "DOWN 5 @600"), sent)
        sent.clear()
        release(VolumeKey.DOWN)
        advance(5_000)
        assertEquals(listOf("DOWN end @600"), sent)
    }

    @Test fun releaseReadWithADueRepeatWins() {
        press(VolumeKey.UP)
        now += 400
        release(VolumeKey.UP)
        hold.tick(now)
        assertEquals(emptyList<String>(), sent)
    }

    @Test fun lateWakeAddsOneStepAndShiftsTheNext() {
        press(VolumeKey.UP)
        now += 730
        hold.tick(now)
        hold.tick(now)
        assertEquals(listOf("UP 1 @730"), sent)
        assertEquals(now + 50, hold.wakeAt)
    }

    @Test fun remoteThatRepeatsItselfSilencesTheHold() {
        press(VolumeKey.UP)
        advance(250)
        repeatItself(VolumeKey.UP)
        assertNull(hold.wakeAt)
        advance(1_500)
        release(VolumeKey.UP)
        assertEquals(emptyList<String>(), sent)
    }

    @Test fun slowSelfRepeatStopsTheStepsAlreadyStarted() {
        press(VolumeKey.UP)
        advance(460)
        repeatItself(VolumeKey.UP)
        advance(1_000)
        assertEquals(listOf("UP 1 @400", "UP 2 @450"), sent)
        release(VolumeKey.UP)
        assertEquals("UP end @1460", sent.last())
    }

    @Test fun secondPressWithoutReleaseCountsAsSelfRepeat() {
        press(VolumeKey.UP)
        advance(110)
        press(VolumeKey.UP)
        advance(1_500)
        assertEquals(emptyList<String>(), sent)
    }

    @Test fun quickPressesNeverRepeat() {
        repeat(30) {
            press(VolumeKey.UP)
            advance(55)
            release(VolumeKey.UP)
            advance(55)
        }
        assertEquals(emptyList<String>(), sent)
    }

    @Test fun otherVolumeKeyReplacesTheHeldOne() {
        press(VolumeKey.UP)
        advance(400)
        press(VolumeKey.DOWN)
        advance(400)
        assertEquals(listOf("UP 1 @400", "UP end @400", "DOWN 1 @400"), sent)
        release(VolumeKey.UP)
        assertNull(hold.wakeAt)
    }

    @Test fun releaseOnAnotherDeviceChangesNothing() {
        press(VolumeKey.UP, source = 1)
        release(VolumeKey.UP, source = 2)
        advance(400)
        assertEquals(listOf("UP 1 @400"), sent)
    }

    @Test fun stoppedHoldIgnoresTheRestOfThePress() {
        press(VolumeKey.UP)
        advance(400)
        hold.stop()
        repeatItself(VolumeKey.UP)
        advance(1_000)
        release(VolumeKey.UP)
        assertEquals(listOf("UP 1 @400", "UP end @400"), sent)
    }

    @Test fun releaseNeverSeenEndsAtTheLongestHold() {
        press(VolumeKey.UP)
        advance(60_000)
        assertEquals("UP 32 @1950", sent[31])
        assertEquals("UP end @2000", sent.last())
        assertEquals(33, sent.size)
    }

    @Test fun otherKeyIsIgnored() {
        hold.on(InputKeyEvent(1, InputKey(code = 113, usages = emptySet()), KeyMotion.PRESSED), now)
        assertNull(hold.wakeAt)
    }
}
