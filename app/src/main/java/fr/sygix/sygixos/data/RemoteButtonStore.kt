/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteChoices
import fr.sygix.sygixos.domain.RemoteKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class RemoteButtonStore private constructor(private val store: DataStore<Preferences>) : RemoteChoices {
    private val readRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val buttons: Flow<Map<RemoteKey, RemoteAction?>> = store.data.map { preferences ->
        buildMap {
            preferences.asMap().forEach { (entry, value) ->
                remoteKey(entry.name)?.let { put(it, (value as? String)?.let(RemoteAction::fromStored)) }
            }
        }
    }.distinctUntilChanged()

    val readable: Flow<Map<RemoteKey, RemoteAction?>?> = buttons.map<_, Map<RemoteKey, RemoteAction?>?> { it }
        .catch { failure ->
            emit(null)
            throw failure
        }.retryingReads(readRequests)

    suspend fun needsService(): Boolean = buttons.first().values.any { it != null && it != RemoteAction.KeepOriginal }

    override suspend fun add(key: RemoteKey) {
        store.edit { if (entry(key) !in it) it[entry(key)] = LISTED }
    }

    override suspend fun choose(key: RemoteKey, action: RemoteAction) {
        store.edit { it[entry(key)] = action.stored }
    }

    override suspend fun remove(key: RemoteKey) {
        store.edit { it.remove(entry(key)) }
    }

    override suspend fun restoreAll() {
        store.edit { preferences ->
            preferences.asMap().keys.map { it.name }.filter { it.startsWith(KEY) }
                .forEach { preferences[stringPreferencesKey(it)] = LISTED }
        }
    }

    override fun readAgain() {
        readRequests.tryEmit(Unit)
    }

    companion object {
        private const val FILE = "remote_buttons"
        private const val KEY = "key:"
        private const val LISTED = "listed"

        fun open(
            context: Context,
            scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        ) = RemoteButtonStore(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
            ) { context.preferencesDataStoreFile(FILE) },
        )

        private fun entry(key: RemoteKey) =
            stringPreferencesKey(KEY + listOfNotNull(key.keyCode, key.scanCode).joinToString(":"))

        private fun remoteKey(name: String): RemoteKey? {
            if (!name.startsWith(KEY)) return null
            val codes = name.removePrefix(KEY).split(':').map { it.toIntOrNull() ?: return null }
            return RemoteKey.of(codes[0], codes.getOrElse(1) { 0 })?.takeIf { entry(it).name == name }
        }
    }
}
