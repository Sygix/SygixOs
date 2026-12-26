/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.os.SystemClock
import fr.sygix.sygixos.domain.KeyHelper
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.domain.TsuyuMinimumApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class RemoteKeysLink(
    private val api: ShizukuApi,
    confined: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val now: () -> Long = SystemClock::elapsedRealtime,
) : KeyHelper {
    private class Session {
        var binding: AutoCloseable? = null
        var remote: RemoteKeysRemote? = null
        var connectedAt: Long? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + confined)
    private val mutableState = MutableStateFlow(RemoteKeysState.DISCONNECTED)
    override val state: StateFlow<RemoteKeysState> = mutableState

    private var wanted = false
    private var filtering = false
    private var session: Session? = null
    private var listeners = emptyList<AutoCloseable>()
    private var retry: Job? = null
    private var failures = 0

    override fun start() = confine {
        if (wanted) return@confine connect()
        wanted = true
        listeners = listOf(
            api.onBinderReceived { confine { failures = 0; connect() } },
            api.onBinderDead { confine { drop() } },
            api.onPermissionResult { _, granted -> if (granted) confine { connect() } },
        )
    }

    override fun stop() = confine {
        wanted = false
        failures = 0
        listeners.forEach(AutoCloseable::close)
        listeners = emptyList()
        drop()
    }

    override fun setFiltering(active: Boolean) = confine {
        filtering = active
        session?.remote?.let(::sendFiltering)
    }

    private fun connect() {
        if (!wanted || session != null || state.value == RemoteKeysState.UNAVAILABLE) return
        retry?.cancel()
        if (!api.granted() || (runCatching { api.version() }.getOrNull() ?: 0) < TsuyuMinimumApi) return
        val current = Session()
        session = current
        try {
            current.binding = api.bindRemoteKeys(
                connected = { remote -> confine { attach(current, remote) } },
                lost = { confine { lost(current) } },
            )
            if (session !== current) release(current)
        } catch (_: Exception) {
            lost(current)
        }
    }

    private fun attach(current: Session, remote: RemoteKeysRemote) {
        if (session !== current) return
        val started = runCatching { remote.start { confine { unavailable(current) } } }.getOrElse { return lost(current) }
        if (!started) return unavailable(current)
        current.remote = remote
        current.connectedAt = now()
        sendFiltering(remote)
        mutableState.value = RemoteKeysState.CONNECTED
    }

    private fun lost(current: Session) {
        if (session !== current) return
        drop()
        if (current.connectedAt?.let { now() - it >= StableMs } == true) failures = 0
        val wait = RetryMs shl failures.coerceAtMost(MaximumShift)
        failures++
        retry = scope.launch { delay(wait); connect() }
    }

    private fun unavailable(current: Session) {
        if (session !== current) return
        drop()
        mutableState.value = RemoteKeysState.UNAVAILABLE
    }

    private fun drop() {
        retry?.cancel()
        val dropped = session
        session = null
        if (state.value == RemoteKeysState.CONNECTED) mutableState.value = RemoteKeysState.DISCONNECTED
        dropped?.let(::release)
    }

    private fun release(dropped: Session) {
        dropped.remote = null
        runCatching { dropped.binding?.close() }
        dropped.binding = null
    }

    private fun sendFiltering(remote: RemoteKeysRemote) {
        runCatching { remote.setFiltering(filtering) }
    }

    private fun confine(block: () -> Unit) {
        scope.launch { block() }
    }

    private companion object {
        const val RetryMs = 1_000L
        const val StableMs = 60_000L
        const val MaximumShift = 8
    }
}
