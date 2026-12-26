/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteButtonsTest {
    private val stockHome = StockHomePackages.first()
    private val netflix = RemoteAction.OpenApp("com.netflix.ninja")
    private val player = RemoteAction.OpenApp("com.example.player")
    private val settings = RemoteAction.UseTv(TvFunction.SETTINGS)
    private val netflixKey = key(191)
    private val settingsKey = key(KeyCodes.SETTINGS)
    private val guideKey = key(KeyCodes.GUIDE)
    private val addedKey = key(200, 88)

    private val packages = mutableMapOf(stockHome to PackageState.DISABLED, netflix.packageName to PackageState.ACTIVE)
    private val read = mutableListOf<String>()
    private val actions = FakeRemoteActions()
    private val choices = MutableStateFlow<Map<RemoteKey, RemoteAction?>?>(emptyMap())
    private val otherKeyApp = MutableStateFlow<Boolean?>(false)
    private val packageChanges = MutableSharedFlow<PackageChange>()
    private val table = mapOf(settingsKey to stockHome, guideKey to "com.example.guide")
    private val buttons = RemoteButtons(
        firmware = { FirmwareKeys.Table(table) },
        knownKeys = KnownKeys.forBrand("Thomson", "Thomson"),
        choices = choices,
        otherKeyApp = otherKeyApp.filterNotNull(),
        packageChanges = packageChanges,
        packageState = { name -> packages.getOrDefault(name, PackageState.ABSENT).also { read += name } },
        actions = actions,
    )

    private fun key(keyCode: Int, scanCode: Int = 0) = checkNotNull(RemoteKey.of(keyCode, scanCode))

    private fun TestScope.start() {
        buttons.start(backgroundScope, StandardTestDispatcher(testScheduler))
        runCurrent()
    }

    private fun decision(key: RemoteKey) = buttons.state.value?.decisions?.get(key)

    private suspend fun TestScope.change(name: String, state: PackageState) {
        packages[name] = state
        packageChanges.emit(PackageChange.One(name))
        runCurrent()
    }

    @Test
    fun `nothing is decided before the choices and the other key apps are read`() = runTest {
        otherKeyApp.value = null
        start()
        assertNull(buttons.state.value)
        otherKeyApp.value = false
        runCurrent()
        assertEquals(RemoteDecision.Run(netflix), decision(netflixKey))
    }

    @Test
    fun `the list has the firmware keys, the remapped keys and the added keys`() = runTest {
        choices.value = mapOf(addedKey to null)
        start()
        val state = checkNotNull(buttons.state.value)
        assertTrue(state.choicesRead)
        assertTrue(state.buttons.keys.containsAll(listOf(settingsKey, guideKey, netflixKey, addedKey)))
        assertEquals(RemoteDecision.Run(settings), decision(settingsKey))
        assertEquals(RemoteDecision.LeaveToTv, decision(addedKey))
        assertEquals(listOf(addedKey), state.buttons.filterValues { it.removable }.keys.toList())

        change(stockHome, PackageState.ACTIVE)
        assertEquals(setOf(settingsKey, guideKey, addedKey), buttons.state.value?.buttons?.keys)
        assertTrue(buttons.state.value?.decisions.orEmpty().values.all { it == RemoteDecision.LeaveToTv })
    }

    @Test
    fun `only an added key that leaves the list can be removed`() = runTest {
        choices.value = mapOf(addedKey to player, guideKey to player, netflixKey to player)
        start()
        fun removable() = buttons.state.value?.buttons?.filterValues { it.removable }?.keys
        assertEquals(setOf(addedKey), removable())
        change(stockHome, PackageState.ACTIVE)
        assertEquals(setOf(addedKey, netflixKey), removable())
    }

    @Test
    fun `a known key is one line whatever its hardware code, listed or not`() = runTest {
        start()
        change(stockHome, PackageState.ACTIVE)
        val state = checkNotNull(buttons.state.value)
        assertFalse(netflixKey in state.buttons)
        assertEquals(netflixKey, state.lineOf(key(191, 241)))
        assertEquals(netflixKey, state.lineOf(netflixKey))
        assertEquals(settingsKey, state.lineOf(key(KeyCodes.SETTINGS, 141)))
        assertEquals(guideKey, state.lineOf(key(KeyCodes.GUIDE, 362)))
    }

    @Test
    fun `an unknown key is told apart by its hardware code`() = runTest {
        choices.value = mapOf(addedKey to null, key(300) to null, key(KeyCodes.UNKNOWN, 377) to null)
        start()
        val state = checkNotNull(buttons.state.value)
        assertEquals(addedKey, state.lineOf(addedKey))
        assertEquals(key(200, 89), state.lineOf(key(200, 89)))
        assertEquals(key(300), state.lineOf(key(300, 55)))
        assertEquals(key(301, 55), state.lineOf(key(301, 55)))
        assertEquals(key(KeyCodes.UNKNOWN, 378), state.lineOf(key(KeyCodes.UNKNOWN, 378)))
    }

    @Test
    fun `a stored hardware code keeps the line that acts`() = runTest {
        val exact = key(191, 241)
        choices.value = mapOf(exact to player)
        start()
        assertEquals(exact, buttons.state.value?.lineOf(exact))
        assertEquals(netflixKey, buttons.state.value?.lineOf(key(191, 242)))
    }

    @Test
    fun `a missing target gives the default back, and the choice again when it returns`() = runTest {
        choices.value = mapOf(netflixKey to player, addedKey to player)
        start()
        assertEquals(RemoteDecision.Run(player), decision(netflixKey))
        assertFalse(buttons.state.value!!.buttons.getValue(netflixKey).targetMissing)

        actions.unavailable += player
        change(player.packageName, PackageState.ABSENT)
        assertEquals(RemoteDecision.Run(netflix), decision(netflixKey))
        assertEquals(RemoteDecision.LeaveToTv, decision(addedKey))
        buttons.state.value!!.buttons.getValue(netflixKey).let {
            assertTrue(it.targetMissing)
            assertEquals(player, it.choice)
        }

        actions.unavailable -= player
        change(player.packageName, PackageState.ACTIVE)
        assertEquals(RemoteDecision.Run(player), decision(netflixKey))
        assertEquals(RemoteDecision.Run(player), decision(addedKey))
    }

    @Test
    fun `a changed package is read again alone and changes only its keys`() = runTest {
        choices.value = mapOf(addedKey to player)
        start()
        val before = checkNotNull(buttons.state.value).buttons
        read.clear()
        actions.asked.clear()

        change("com.example.unknown", PackageState.ACTIVE)
        assertTrue(read.isEmpty())
        assertTrue(actions.asked.none { it is RemoteAction.OpenApp })

        change("com.example.guide", PackageState.ACTIVE)
        assertEquals(listOf("com.example.guide"), read)
        assertTrue(actions.asked.none { it is RemoteAction.OpenApp })
        val after = checkNotNull(buttons.state.value).buttons
        assertEquals(setOf(guideKey), after.filter { (key, button) -> before[key] != button }.keys)
        after.filterKeys { it != guideKey }.forEach { (key, button) -> assertTrue("$key", before[key] === button) }
    }

    @Test
    fun `an action that becomes available changes only the keys that use it`() = runTest {
        actions.unavailable += settings
        choices.value = mapOf(addedKey to player)
        start()
        assertEquals(RemoteDecision.NoEffect, decision(settingsKey))
        val before = checkNotNull(buttons.state.value).buttons
        actions.asked.clear()

        actions.unavailable -= settings
        actions.changes.emit(settings)
        runCurrent()
        assertEquals(RemoteDecision.Run(settings), decision(settingsKey))
        assertEquals(setOf<RemoteAction>(settings), actions.asked.toSet())
        val (changed, others) = checkNotNull(buttons.state.value).buttons.entries.partition { (key, button) -> before[key] != button }
        assertEquals(setOf(settingsKey, key(KeyCodes.NOTIFICATION)), changed.map { it.key }.toSet())
        others.forEach { (key, button) -> assertTrue("$key", before[key] === button) }
    }

    @Test
    fun `another key app suspends the default remapping and gives it back`() = runTest {
        choices.value = mapOf(addedKey to player)
        start()
        otherKeyApp.value = true
        runCurrent()
        assertEquals(KeyOrigin.LeftToOtherApp, buttons.state.value?.buttons?.get(netflixKey)?.origin)
        assertEquals(RemoteDecision.LeaveToTv, decision(netflixKey))
        assertEquals(RemoteDecision.Run(player), decision(addedKey))
        otherKeyApp.value = false
        runCurrent()
        assertEquals(RemoteDecision.Run(netflix), decision(netflixKey))
    }

    @Test
    fun `a changed choice applies to its key, and a removed key leaves the list`() = runTest {
        choices.value = mapOf(addedKey to player, netflixKey to RemoteAction.KeepOriginal)
        start()
        assertEquals(RemoteDecision.LeaveToTv, decision(netflixKey))
        choices.value = mapOf(netflixKey to RemoteAction.DoNothing)
        runCurrent()
        assertEquals(RemoteDecision.Run(RemoteAction.DoNothing), decision(netflixKey))
        assertNull(decision(addedKey))
        choices.value = emptyMap()
        runCurrent()
        assertEquals(RemoteDecision.Run(netflix), decision(netflixKey))
    }

    @Test
    fun `unreadable choices keep the defaults and are reported`() = runTest {
        choices.value = null
        start()
        assertEquals(false, buttons.state.value?.choicesRead)
        assertEquals(RemoteDecision.Run(netflix), decision(netflixKey))
        choices.value = mapOf(netflixKey to player)
        runCurrent()
        assertEquals(true, buttons.state.value?.choicesRead)
        assertEquals(RemoteDecision.Run(player), decision(netflixKey))
        choices.value = null
        runCurrent()
        assertEquals(RemoteDecision.Run(player), decision(netflixKey))
    }
}
