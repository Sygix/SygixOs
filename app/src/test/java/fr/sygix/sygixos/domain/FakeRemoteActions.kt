/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import kotlinx.coroutines.flow.MutableSharedFlow

class FakeRemoteActions : RemoteActions {
    val unavailable = mutableSetOf<RemoteAction>()
    val asked = mutableListOf<RemoteAction>()
    val performed = mutableListOf<RemoteAction>()
    override val changes = MutableSharedFlow<RemoteAction>()

    override fun available(action: RemoteAction): Boolean {
        asked += action
        return action !in unavailable
    }

    override suspend fun run(action: RemoteAction) {
        performed += action
    }
}
