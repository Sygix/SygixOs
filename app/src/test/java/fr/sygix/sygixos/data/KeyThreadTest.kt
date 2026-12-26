/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.os.SystemClock
import fr.sygix.sygixos.domain.KeyCapture
import fr.sygix.sygixos.domain.KeyHelper
import fr.sygix.sygixos.domain.KeyOrigin
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteButton
import fr.sygix.sygixos.domain.RemoteButtonsState
import fr.sygix.sygixos.domain.RemoteDecision
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.RemoteKeyEvent
import fr.sygix.sygixos.domain.RemoteKeys
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.holdUntilItWaits
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class KeyThreadTest {
    private val thread = KeyThread(CoroutineScope(Job()))
    private val key = checkNotNull(RemoteKey.of(83))
    private val decisions = listOf(
        RemoteDecision.Run(RemoteAction.UseTv(TvFunction.SETTINGS)),
        RemoteDecision.Run(RemoteAction.UseTv(TvFunction.MUTE)),
        RemoteDecision.LeaveToTv,
    )
    private val buttons = MutableStateFlow<RemoteButtonsState?>(null)
    private val gamepads = MutableStateFlow(emptySet<Int>())
    private val foreground = MutableStateFlow(false)
    private val helper = object : KeyHelper {
        override val state = MutableStateFlow(RemoteKeysState.CONNECTED)
        override fun start() = Unit
        override fun stop() = Unit
        override fun setFiltering(active: Boolean) = Unit
    }
    private val answers = mutableListOf<Boolean>()
    private val performed = mutableListOf<RemoteAction>()
    private val keys = RemoteKeys(
        scope = thread.scope,
        now = SystemClock::uptimeMillis,
        buttons = buttons,
        helper = helper,
        gamepads = gamepads,
        foreground = foreground,
        capture = KeyCapture(thread.scope, SystemClock::uptimeMillis, foreground, MutableStateFlow(true), emptyFlow()),
        homeChanges = emptyFlow(),
        screenOff = emptyFlow(),
        effectiveHome = { true },
        openHome = {},
        perform = { performed += it },
        signalNoEffect = {},
    )

    @After
    fun close() = thread.close()

    private fun decide(decision: RemoteDecision) {
        buttons.value = RemoteButtonsState(
            mapOf(key to RemoteButton(null, KeyOrigin.Original(null), decision, targetMissing = false, removable = false)),
            known = emptySet(),
            choicesRead = true,
        )
    }

    private fun send(press: Int, down: Boolean) {
        val time = SystemClock.uptimeMillis()
        val event = RemoteKeyEvent(key.keyCode, 0, press, down, time, time)
        thread.executor.execute { answers += keys.onKey(event) }
    }

    @Test
    fun `presses sent while the settings change stay whole`() {
        thread.run { keys.connect {} }
        repeat(300) { press ->
            decide(decisions[press % 3])
            gamepads.value = if (press % 5 == 0) setOf(1_000) else emptySet()
            send(press, down = true)
            decide(decisions[(press + 1) % 3])
            foreground.value = press % 2 == 0
            send(press, down = false)
        }
        decide(decisions[1])
        shadowOf(thread.looper).idle()

        assertEquals(600, answers.size)
        answers.chunked(2).forEachIndexed { press, (down, up) -> assertEquals("press $press", down, up) }
        assertEquals(answers.count { it } / 2, performed.size)

        send(press = 300, down = true)
        send(press = 300, down = false)
        shadowOf(thread.looper).idle()
        assertTrue(answers.takeLast(2).all { it })
        assertEquals(RemoteAction.UseTv(TvFunction.MUTE), performed.last())
    }

    @Test
    fun `a question asked from another thread waits for the work already sent`() {
        val order = mutableListOf<String>()
        thread.run { order += "sent" }
        assertEquals(thread.looper.thread, thread.ask { order += "asked"; Thread.currentThread() })
        thread.run { thread.run { order += "nested" }; order += "after" }
        shadowOf(thread.looper).idle()
        assertEquals(listOf("sent", "asked", "nested", "after"), order)
    }

    @Test
    fun `closing waits until a slow thread has ended its coroutines`() {
        var ended = false
        thread.scope.launch { try { awaitCancellation() } finally { ended = true } }
        shadowOf(thread.looper).idle()
        val closed = AtomicBoolean()
        val closing = Thread.currentThread()
        thread.run { closing.holdUntilItWaits(closed) }
        thread.close()
        val endedAtClose = ended
        closed.set(true)
        assertTrue(endedAtClose)
        assertFalse(thread.looper.thread.isAlive)
    }
}
