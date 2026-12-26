/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.TvFunction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RemoteButtonStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val file = context.preferencesDataStoreFile("remote_buttons")
    private val netflix = RemoteAction.OpenApp("com.netflix.ninja")

    private fun key(keyCode: Int, scanCode: Int = 0) = checkNotNull(RemoteKey.of(keyCode, scanCode))

    private suspend fun <T> TestScope.session(block: suspend (CoroutineScope) -> T): T {
        val job = Job()
        return try {
            block(CoroutineScope(coroutineContext + job))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun <T> TestScope.opened(block: suspend (RemoteButtonStore) -> T): T =
        session { block(RemoteButtonStore.open(context, it)) }

    private suspend fun TestScope.written(change: (MutablePreferences) -> Unit = {}): Map<String, Any> = session { scope ->
        PreferenceDataStoreFactory.create(scope = scope) { file }.edit { change(it) }.asMap().mapKeys { it.key.name }
    }

    @Test
    fun `only a choice handled by SygixOs needs the service`() = runTest {
        opened { store ->
            store.add(key(83))
            store.choose(key(190), RemoteAction.KeepOriginal)
            assertFalse(store.needsService())
            store.choose(key(83), RemoteAction.DoNothing)
            assertTrue(store.needsService())
            store.choose(key(83), netflix)
            assertTrue(store.needsService())
        }
    }

    @Test
    fun `choices and added keys are given back by a new storage`() = runTest {
        val choices = mapOf(
            key(83) to netflix,
            key(190, 569) to RemoteAction.KeepOriginal,
            key(190) to RemoteAction.DoNothing,
            key(0, 571) to RemoteAction.OpenScreen(SygixScreen.UP_NEXT),
            key(191) to RemoteAction.ResumeWatching,
            key(192) to RemoteAction.UseTv(TvFunction.SOURCES),
            key(193) to RemoteAction.OpenInput("com.example.tv/.Hdmi/HW5"),
        )
        opened { store ->
            choices.forEach { (key, action) -> store.choose(key, action) }
            store.add(key(194))
        }
        assertEquals(choices + (key(194) to null), opened { it.buttons.first() })
        assertEquals("app:com.netflix.ninja", written()["key:83"])
        assertEquals("origin", written()["key:190:569"])
        assertEquals("listed", written()["key:194"])
    }

    @Test
    fun `adding a key again keeps its choice`() = runTest {
        opened { store ->
            store.choose(key(83), netflix)
            store.add(key(83))
            assertEquals(mapOf(key(83) to netflix), store.buttons.first())
        }
    }

    @Test
    fun `removing a key erases it with its choice and nothing else`() = runTest {
        opened { store ->
            store.choose(key(190), netflix)
            store.choose(key(190, 569), RemoteAction.KeepOriginal)
            store.remove(key(190, 569))
            assertEquals(mapOf(key(190) to netflix), store.buttons.first())
        }
        assertEquals(mapOf<String, Any>("key:190" to "app:com.netflix.ninja"), written())
    }

    @Test
    fun `a choice that cannot be read is ignored without being erased or losing the others`() = runTest {
        val unreadable = mapOf(
            "key:170" to "future:thing",
            "key:later:1" to "app:com.example.later",
            "key:171:1:2" to "none",
            "key:3" to "none",
            "other" to "none",
        )
        written { file -> unreadable.forEach { (name, value) -> file[stringPreferencesKey(name)] = value } }
        opened { store ->
            store.choose(key(83), netflix)
            assertEquals(mapOf(key(170) to null, key(83) to netflix), store.buttons.first())
        }
        assertEquals(unreadable + ("key:83" to "app:com.netflix.ninja"), written())
    }

    @Test
    fun `restoring every key erases the choices and keeps the added keys`() = runTest {
        written { it[stringPreferencesKey("key:170")] = "future:thing" }
        opened { store ->
            store.choose(key(83), netflix)
            store.choose(key(190, 569), RemoteAction.KeepOriginal)
            store.add(key(194))
            store.restoreAll()
        }
        assertEquals(
            listOf(key(83), key(190, 569), key(194), key(170)).associateWith { null },
            opened { it.buttons.first() },
        )
        assertEquals(setOf<Any>("listed"), written().values.toSet())
    }

    @Test
    fun `a damaged file starts empty and accepts a new choice at once`() = runTest {
        opened { it.choose(key(83), netflix) }
        file.writeBytes(ByteArray(64) { 0x7F })
        opened { store ->
            assertTrue(store.buttons.first().isEmpty())
            store.choose(key(191), netflix)
        }
        assertEquals(mapOf(key(191) to netflix), opened { it.buttons.first() })
    }

    @Test
    fun `a change is published and a write that changes no choice is not`() = runTest {
        written { it[stringPreferencesKey("key:170")] = "future:thing" }
        opened { store ->
            val published = mutableListOf<Map<RemoteKey, RemoteAction?>>()
            val collecting = launch { store.buttons.toList(published) }
            runCurrent()
            store.restoreAll()
            store.choose(key(170), netflix)
            store.choose(key(170), netflix)
            store.choose(key(170), RemoteAction.DoNothing)
            runCurrent()
            assertEquals(listOf(null, netflix, RemoteAction.DoNothing).map { mapOf(key(170) to it) }, published)
            collecting.cancelAndJoin()
        }
    }
}
