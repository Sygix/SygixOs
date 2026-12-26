/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

sealed interface RemoteDecision {
    data class Run(val action: RemoteAction) : RemoteDecision
    data object NoEffect : RemoteDecision
    data object LeaveToTv : RemoteDecision
}

data class RemoteKeyEvent(
    val keyCode: Int,
    val scanCode: Int = 0,
    val deviceId: Int = 0,
    val down: Boolean,
    val timeMs: Long,
    val downTimeMs: Long,
    val canceled: Boolean = false,
    val gamepad: Boolean = false,
    val repeatCount: Int = 0,
) {
    val repeated: Boolean get() = repeatCount > 0 || timeMs != downTimeMs
    val button: KeyButton get() = KeyButton(deviceId, keyCode, scanCode)
    fun isLate(nowMs: Long): Boolean = nowMs - timeMs > MAX_AGE_MS

    private companion object {
        const val MAX_AGE_MS = 400L
    }
}

data class KeyButton(val deviceId: Int, val keyCode: Int, val scanCode: Int)

class RemoteKeyFilter(
    private val now: () -> Long,
    private val foreground: () -> Boolean,
    private val keyHelperConnected: () -> Boolean,
    private val decisions: () -> Map<RemoteKey, RemoteDecision>,
    private val openHome: (wasForeground: Boolean) -> Unit,
    private val perform: (RemoteAction) -> Unit,
    private val signalNoEffect: () -> Unit,
) {
    private sealed interface Press {
        data class Home(val wasForeground: Boolean) : Press
        data class Action(val action: RemoteAction) : Press
    }

    private val presses = mutableMapOf<KeyButton, Press>()

    val pressing: Boolean get() = presses.isNotEmpty()

    fun filter(event: RemoteKeyEvent, connected: Boolean): Boolean {
        if (!connected) {
            reset()
            return false
        }
        val button = event.button
        if (event.down) {
            if (!event.repeated) {
                val press = press(event)
                if (press == null) presses.remove(button) else presses[button] = press
            }
            return button in presses
        }
        val press = presses.remove(button) ?: return false
        if (!event.canceled) release(press, event)
        return true
    }

    fun reset() = presses.clear()

    private fun press(event: RemoteKeyEvent): Press? {
        if (event.keyCode == KeyCodes.HOME) return Press.Home(isForeground())
        if (event.gamepad || event.isLate(now()) || !keyHelperConnected()) return null
        val key = RemoteKey.of(event.keyCode, event.scanCode) ?: return null
        return when (val decision = decisions().matching(key)) {
            is RemoteDecision.Run -> Press.Action(decision.action)
            RemoteDecision.NoEffect -> {
                if (isForeground()) runCatching(signalNoEffect)
                null
            }
            RemoteDecision.LeaveToTv, null -> null
        }
    }

    private fun release(press: Press, event: RemoteKeyEvent) {
        when (press) {
            is Press.Home -> runCatching { openHome(press.wasForeground) }
            is Press.Action -> if (!event.isLate(now())) runCatching { perform(press.action) }
        }
    }

    private fun isForeground(): Boolean = runCatching(foreground).getOrDefault(false)
}
