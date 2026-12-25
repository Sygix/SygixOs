/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

internal class MemorySession(
    var value: String? = "fixture-token",
    private val onWrite: (Int) -> Unit = {},
    private val onRead: suspend (Int) -> Unit = {},
) : TrackingSessionStore {
    var reads = 0
        private set
    var writes = 0
        private set

    override suspend fun read(): String? {
        val current = value
        onRead(++reads)
        return current
    }

    override suspend fun write(token: String?) {
        onWrite(++writes)
        value = token
    }
}

internal class FakeTrackingProvider(
    private val account: suspend (String) -> TrackingAccount = { TrackingAccount("fixture", "Fixture") },
    private val revoke: suspend (String) -> Unit = {},
    private val snapshot: suspend (String) -> TrackingSnapshot = { TrackingSnapshot(emptyList()) },
) : WatchTrackingProvider {
    override suspend fun account(token: String) = account.invoke(token)
    override suspend fun snapshot(token: String) = snapshot.invoke(token)
    override suspend fun revoke(token: String) = revoke.invoke(token)
}
