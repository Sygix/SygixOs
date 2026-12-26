/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.AdbAccess
import fr.sygix.sygixos.domain.TsuyuMinimumApi
import fr.sygix.sygixos.model.AdbAccessState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class TsuyuAccess(
    private val api: ShizukuApi,
    confined: CoroutineDispatcher,
    private val connectMs: Long = 10_000,
    private val commandMs: Long = 12_000,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : AdbAccess {
    private class Session {
        val ready = CompletableDeferred<PrivilegedOpsRemote>()
        val handles = mutableListOf<AutoCloseable>()
        @Volatile var remote: PrivilegedOpsRemote? = null
    }

    private class Refusal(val state: AdbAccessState, val reason: String)

    private val calls = CoroutineScope(SupervisorJob() + io)
    private val bindings = CoroutineScope(SupervisorJob() + confined)
    private val lock = Any()
    private var session: Session? = null
    private val mutableState = MutableStateFlow(AdbAccessState.DISABLED)
    override val state: StateFlow<AdbAccessState> = mutableState

    override fun debugEnabled() = api.running()
    override fun previouslyAuthorized() = api.granted()

    override suspend fun connect(): Result<Unit> {
        close()
        withContext(io) { refusal() }?.let { return refuse(it) }
        mutableState.value = AdbAccessState.WAITING
        val current = Session()
        synchronized(lock) { session = current }
        bind(current)
        val remote = try {
            withTimeoutOrNull(connectMs) { current.ready.await() }
        } catch (cancelled: CancellationException) {
            drop(current)
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (remote == null || !owns(current)) {
            drop(current)
            return refuse(Refusal(AdbAccessState.UNREACHABLE, "Privileged service unavailable"))
        }
        mutableState.value = AdbAccessState.READY
        return Result.success(Unit)
    }

    private fun refusal(): Refusal? = when {
        !api.running() -> Refusal(AdbAccessState.DISABLED, "Tsuyu stopped")
        (runCatching { api.version() }.getOrNull() ?: 0) < TsuyuMinimumApi -> Refusal(AdbAccessState.UNREACHABLE, "Tsuyu outdated")
        !api.granted() -> Refusal(AdbAccessState.REFUSED, "SygixOs not authorized in Tsuyu")
        else -> null
    }

    private fun bind(current: Session) {
        bindings.launch {
            if (!owns(current)) return@launch
            try {
                current.handles += api.onBinderDead { lost(current) }
                current.handles += api.bindOps(
                    connected = { remote -> current.remote = remote; current.ready.complete(remote) },
                    lost = { lost(current) },
                )
            } catch (_: Exception) {
                drop(current)
            }
        }
    }

    override suspend fun execute(command: String): Result<String> {
        val current = synchronized(lock) { session }
        val remote = current?.remote
        if (current == null || remote == null || mutableState.value != AdbAccessState.READY || !withContext(io) { api.granted() }) {
            current?.let(::lost)
            mutableState.value = AdbAccessState.LOST
            return Result.failure(IllegalStateException("Tsuyu lost"))
        }
        if (!PrivilegedCommands.allowed(command)) return Result.failure(IllegalArgumentException("Command refused"))
        val call = calls.async { remote.run(command) }
        val reply = try {
            withTimeoutOrNull(commandMs) { call.await() }
        } catch (cancelled: CancellationException) {
            call.cancel()
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val outcome = PrivilegedReply.decode(reply)
        return when {
            outcome == null || outcome.code == PrivilegedReply.Timeout -> {
                call.cancel()
                lost(current)
                Result.failure(IllegalStateException("Tsuyu lost"))
            }
            outcome.code == 0 -> Result.success(outcome.output.trim())
            else -> Result.failure(ShellOperationFailure(outcome.output))
        }
    }

    override fun close() {
        val current = synchronized(lock) { session.also { session = null } }
        if (current != null) release(current)
        if (mutableState.value == AdbAccessState.READY || mutableState.value == AdbAccessState.WAITING) mutableState.value = AdbAccessState.LOST
    }

    private fun lost(current: Session) {
        if (!drop(current)) return
        mutableState.value = AdbAccessState.LOST
    }

    private fun drop(current: Session): Boolean {
        val owned = synchronized(lock) { (session === current).also { if (it) session = null } }
        release(current)
        return owned
    }

    private fun owns(current: Session) = synchronized(lock) { session === current }

    private fun release(current: Session) {
        current.remote = null
        current.ready.completeExceptionally(IllegalStateException("Privileged service released"))
        bindings.launch {
            current.handles.asReversed().forEach { runCatching { it.close() } }
            current.handles.clear()
        }
    }

    private fun refuse(refusal: Refusal): Result<Unit> {
        mutableState.value = refusal.state
        return Result.failure(IllegalStateException(refusal.reason))
    }
}
