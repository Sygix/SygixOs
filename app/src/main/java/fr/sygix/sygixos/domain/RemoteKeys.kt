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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

interface KeyHelper {
    val state: StateFlow<RemoteKeysState>
    fun start()
    fun stop()
    fun setFiltering(active: Boolean)
}

class RemoteKeys(
    private val scope: CoroutineScope,
    now: () -> Long,
    private val buttons: StateFlow<RemoteButtonsState?>,
    private val helper: KeyHelper,
    private val gamepads: StateFlow<Set<Int>>,
    private val foreground: StateFlow<Boolean>,
    private val capture: KeyCapture,
    private val homeChanges: Flow<Unit>,
    private val screenOff: Flow<Unit>,
    private val effectiveHome: suspend () -> Boolean?,
    openHome: (wasForeground: Boolean) -> Unit,
    perform: (RemoteAction) -> Unit,
    signalNoEffect: () -> Unit,
) {
    private val decisions get() = buttons.value?.decisions.orEmpty()
    private val filter = RemoteKeyFilter(
        now = now,
        foreground = { foreground.value },
        keyHelperConnected = { helper.state.value == RemoteKeysState.CONNECTED },
        decisions = { decisions },
        openHome = openHome,
        perform = perform,
        signalNoEffect = signalNoEffect,
    )
    private var applyFiltering: ((Boolean) -> Unit)? = null
    private var filtering = false
    private var isEffectiveHome: Boolean? = null
    private var watching: Job? = null
    private var pausing: Job? = null
    private var helping = false
    private var stoppingHelper: Job? = null

    fun connect(apply: (Boolean) -> Unit) {
        disconnect()
        applyFiltering = apply
        setFiltering(true)
        watching = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            launch {
                merge(buttons, helper.state, gamepads, foreground, capture.state).collect { update() }
            }
            launch {
                screenOff.collect {
                    filter.reset()
                    capture.forgetPresses()
                    update()
                }
            }
            merge(flowOf(Unit), homeChanges).conflate().collect {
                isEffectiveHome = effectiveHome()
                update()
            }
        }
    }

    fun disconnect() {
        watching?.cancel()
        pausing?.cancel()
        pausing = null
        isEffectiveHome = null
        applyFiltering = null
        filter.reset()
        capture.reset()
        if (filtering) helper.setFiltering(false)
        filtering = false
        updateHelper()
    }

    fun onKey(event: RemoteKeyEvent): Boolean {
        val known = event.copy(gamepad = event.deviceId in gamepads.value)
        val wasPressing = pressing()
        val consumed = filtering && capture.filter(known) || filter.filter(known, filtering)
        if (wasPressing && !pressing()) update()
        return consumed
    }

    private fun pressing() = capture.pressing || filter.pressing

    private fun update() {
        if (applyFiltering == null) return
        updateHelper()
        if (shouldFilter()) {
            pausing?.cancel()
            pausing = null
            setFiltering(true)
        } else if (filtering && pausing == null) {
            pausing = scope.launch {
                isEffectiveHome = effectiveHome()
                pausing = null
                if (!shouldFilter()) setFiltering(false)
            }
        }
    }

    private fun shouldFilter() = KeyFiltering.shouldFilter(
        current = filtering,
        facts = FilteringFacts(
            pressing = pressing(),
            effectiveHome = isEffectiveHome,
            addingKey = capture.state.value is KeyCaptureState.Waiting,
            keyHelperConnected = helper.state.value == RemoteKeysState.CONNECTED,
            gamepad = gamepads.value.isNotEmpty(),
            foreground = foreground.value,
            decisions = decisions.values,
        ),
    )

    private fun setFiltering(active: Boolean) {
        if (filtering == active) return
        filtering = active
        applyFiltering?.invoke(active)
        helper.setFiltering(active)
    }

    private fun updateHelper() {
        val needed = applyFiltering != null && (isEffectiveHome != true || decisions.values.any { it != RemoteDecision.LeaveToTv })
        if (needed) {
            stoppingHelper?.cancel()
            stoppingHelper = null
            if (!helping) helper.start()
            helping = true
        } else if (helping && stoppingHelper == null) {
            stoppingHelper = scope.launch {
                delay(HELPER_GRACE_MS)
                stoppingHelper = null
                helping = false
                helper.stop()
            }
        }
    }

    private companion object {
        const val HELPER_GRACE_MS = 10_000L
    }
}
