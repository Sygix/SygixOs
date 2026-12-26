/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteKeyRulesTest {
    private val own = "fr.sygix.sygixos"
    private val ownService = KeyService(own, system = false, canFilterKeys = true)
    private val keyMapper = KeyService("com.example.keymapper", system = false, canFilterKeys = true)
    private val screenReader = KeyService("com.example.reader", system = true, canFilterKeys = true)
    private val clipboard = KeyService("com.example.clipboard", system = false, canFilterKeys = false)

    private val youtube = RemoteAction.OpenApp("com.google.android.youtube.tv")
    private val settings = RemoteAction.UseTv(TvFunction.SETTINGS)
    private val chosen = RemoteAction.OpenApp("com.example.player")
    private val netflixKey = checkNotNull(RemoteKey.of(4062))
    private val guideKey = checkNotNull(RemoteKey.of(KeyCodes.GUIDE))

    private var services = listOf(ownService)
    private var choices = emptyMap<RemoteKey, RemoteAction>()
    private var foreground = true
    private var signals = 0
    private val homes = mutableListOf<Boolean>()
    private val performed = mutableListOf<RemoteAction>()
    private val resolver = OriginResolver(
        firmware = FirmwareKeys.Table(mapOf(guideKey to "com.example.gone")),
        knownKeys = KnownKeys.forBrand("TCL", "TCL"),
        packageState = { PackageState.ABSENT },
        available = { it in listOf(youtube, settings, chosen) },
    )
    private var filtering = true
    private val filter = RemoteKeyFilter(
        now = { 0L },
        foreground = { foreground },
        keyHelperConnected = { true },
        decisions = ::decisions,
        openHome = { homes += it },
        perform = { performed += it },
        signalNoEffect = { signals++ },
    )

    private fun decisions(): Map<RemoteKey, RemoteDecision> = buildMap {
        val known = listOf(83, 190, KeyCodes.GUIDE, 4062).map { checkNotNull(RemoteKey.of(it)) }
        (known + choices.keys).forEach { key ->
            val origin = resolver.resolve(key, stockHomeDisabled = true, otherKeyApp = services.any { it.isOtherKeyApp(own) })
            put(key, resolver.decide(choices[key], origin))
        }
    }

    private fun event(keyCode: Int, scanCode: Int = 0, down: Boolean) =
        RemoteKeyEvent(keyCode, scanCode, down = down, timeMs = 0, downTimeMs = 0)

    private fun press(keyCode: Int, scanCode: Int = 0): Boolean {
        val down = filter.filter(event(keyCode, scanCode, down = true), connected = true)
        assertEquals(down, filter.filter(event(keyCode, scanCode, down = false), connected = true))
        return down
    }

    private fun filters(effectiveHome: Boolean = true, addingKey: Boolean = false) = KeyFiltering.shouldFilter(
        filtering,
        FilteringFacts(
            pressing = false,
            effectiveHome = effectiveHome,
            addingKey = addingKey,
            keyHelperConnected = true,
            gamepad = false,
            foreground = foreground,
            decisions = decisions().values,
        ),
    ).also { filtering = it }

    private fun assertRemaps() {
        performed.clear()
        signals = 0
        assertTrue(filters())
        assertTrue(press(83))
        assertTrue(press(190))
        assertFalse(press(KeyCodes.GUIDE))
        assertEquals(listOf(settings, youtube), performed)
        assertEquals(1, signals)
    }

    private fun assertLeavesKeys() {
        performed.clear()
        signals = 0
        assertFalse(filters())
        listOf(83, 190, KeyCodes.GUIDE, 4062).forEach { assertFalse("$it", press(it)) }
        assertTrue(performed.isEmpty())
        assertEquals(0, signals)
    }

    @Test
    fun `default remapping stops with another key app, comes back without it and stops again with it`() {
        assertRemaps()
        services = listOf(ownService, keyMapper)
        assertLeavesKeys()
        services = listOf(ownService)
        assertRemaps()
        services = listOf(keyMapper, ownService)
        assertLeavesKeys()
    }

    @Test
    fun `a key kept on its original function stays with the TV until another choice`() {
        choices = listOf(83, 190, KeyCodes.GUIDE).associate { checkNotNull(RemoteKey.of(it)) to RemoteAction.KeepOriginal }
        assertLeavesKeys()
        choices = choices - guideKey
        assertFalse(press(KeyCodes.GUIDE))
        assertEquals(1, signals)
        choices = mapOf(guideKey to chosen)
        assertTrue(press(KeyCodes.GUIDE))
        assertEquals(listOf(chosen), performed)
        choices = emptyMap()
        assertRemaps()
    }

    @Test
    fun `a button kept on its original function does not follow the default of its Android code`() {
        choices = mapOf(checkNotNull(RemoteKey.of(190, 569)) to RemoteAction.KeepOriginal)
        assertFalse(press(190, 569))
        assertTrue(performed.isEmpty())
        assertTrue(press(190, 570))
        assertEquals(listOf(youtube), performed)
    }

    @Test
    fun `a button whose chosen app is gone does not follow the choice of another button`() {
        choices = mapOf(
            checkNotNull(RemoteKey.of(196)) to chosen,
            checkNotNull(RemoteKey.of(196, 485)) to RemoteAction.OpenApp("com.example.uninstalled"),
        )
        assertFalse(press(196, 485))
        assertTrue(performed.isEmpty())
        assertTrue(press(196, 490))
        assertEquals(listOf(chosen), performed)
    }

    @Test
    fun `system services and services that cannot filter keys change nothing`() {
        services = listOf(ownService, screenReader, clipboard)
        assertRemaps()
        services += keyMapper
        assertLeavesKeys()
    }

    @Test
    fun `chosen keys, Home and adding a key keep their rule next to another key app`() {
        services = listOf(ownService, keyMapper)
        assertTrue(filters(effectiveHome = false))
        assertTrue(filters(addingKey = true))
        assertTrue(press(KeyCodes.HOME))
        assertEquals(listOf(true), homes)

        choices = mapOf(netflixKey to chosen)
        foreground = false
        assertTrue(filters())
        assertTrue(press(4062))
        assertFalse(press(190))
        assertEquals(listOf(chosen), performed)
        assertEquals(0, signals)
    }

    @Test
    fun `a remapped key already pressed ends once when another key app starts`() {
        assertTrue(filter.filter(event(83, down = true), connected = true))
        services = listOf(ownService, keyMapper)
        assertTrue(filter.filter(event(83, down = false), connected = true))
        assertEquals(listOf(settings), performed)
        assertFalse(press(83))
        assertEquals(listOf(settings), performed)
    }
}
