/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class CaptureNotice { NAVIGATION, VOLUME, INDISTINCT }

sealed interface KeyCaptureState {
    data object Off : KeyCaptureState
    data class Waiting(val endsAtMs: Long, val notice: CaptureNotice? = null) : KeyCaptureState
    data class Captured(val key: RemoteKey) : KeyCaptureState
    data object KeptByTv : KeyCaptureState
    data object TimedOut : KeyCaptureState
}

class KeyCapture(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val active: StateFlow<Boolean>,
    private val connected: StateFlow<Boolean>,
    private val volumeChanges: Flow<Unit>,
) {
    private val mutableState = MutableStateFlow<KeyCaptureState>(KeyCaptureState.Off)
    val state: StateFlow<KeyCaptureState> = mutableState.asStateFlow()

    private val pressed = mutableSetOf<KeyButton>()
    val pressing: Boolean get() = pressed.isNotEmpty()

    private var watching: Job? = null
    private var deadline: Job? = null

    suspend fun start() = scope.launch { begin() }.join()

    fun stop() {
        scope.launch { end(KeyCaptureState.Off) }
    }

    fun forgetPresses() = pressed.clear()

    fun reset() {
        forgetPresses()
        end(KeyCaptureState.Off)
    }

    private fun begin() {
        if (!connected.value || !active.value) return end(KeyCaptureState.Off)
        watching?.cancel()
        waitAgain(null)
        watching = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            launch { volumeChanges.collect { waitAgain(CaptureNotice.VOLUME) } }
            launch { active.first { !it }; end(KeyCaptureState.KeptByTv) }
            launch { connected.first { !it }; end(KeyCaptureState.Off) }
        }
    }

    fun filter(event: RemoteKeyEvent): Boolean {
        val button = event.button
        if (!event.down) return pressed.remove(button)
        if (event.repeated) return button in pressed
        pressed -= button
        if (mutableState.value !is KeyCaptureState.Waiting || event.gamepad || event.isLate(now())) return false
        when (event.keyCode) {
            KeyCodes.HOME, KeyCodes.BACK -> return false
            KeyCodes.VOLUME_UP, KeyCodes.VOLUME_DOWN -> return false.also { waitAgain(CaptureNotice.VOLUME) }
            in RemoteKey.navigation -> return false.also { waitAgain(CaptureNotice.NAVIGATION) }
        }
        pressed += button
        val key = RemoteKey.of(event.keyCode, event.scanCode)
        if (key == null) waitAgain(CaptureNotice.INDISTINCT) else end(KeyCaptureState.Captured(key))
        return true
    }

    private fun waitAgain(notice: CaptureNotice?) {
        mutableState.value = KeyCaptureState.Waiting(now() + LIMIT_MS, notice)
        deadline?.cancel()
        deadline = scope.launch {
            delay(LIMIT_MS)
            end(KeyCaptureState.TimedOut)
        }
    }

    private fun end(result: KeyCaptureState) {
        mutableState.value = result
        watching?.cancel()
        deadline?.cancel()
    }

    private companion object {
        const val LIMIT_MS = 10_000L
    }
}
