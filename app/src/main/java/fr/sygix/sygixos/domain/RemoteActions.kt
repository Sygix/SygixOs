/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import kotlinx.coroutines.flow.Flow

interface RemoteActions {
    val changes: Flow<RemoteAction>
    fun available(action: RemoteAction): Boolean
    suspend fun run(action: RemoteAction)
}
