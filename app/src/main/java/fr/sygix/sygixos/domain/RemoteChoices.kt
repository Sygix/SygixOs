/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

interface RemoteChoices {
    suspend fun add(key: RemoteKey)
    suspend fun choose(key: RemoteKey, action: RemoteAction)
    suspend fun remove(key: RemoteKey)
    suspend fun restoreAll()
    fun readAgain()
}
