/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class OriginResolverTest {
    private val stockHome = "com.google.android.apps.tv.launcherx"
    private val liveChannels = "com.google.android.tv"
    private val tvSettings = "com.android.tv.settings"
    private val tclPanel = "com.tcl.suspension"
    private val vendor = "com.example.keys"
    private val relays = listOf("com.realtek.globalkeyhandler", "com.realtek.advancesetting")
    private val settingsRelay = "com.mediatek.tv.service"

    private val settings = RemoteAction.UseTv(TvFunction.SETTINGS)
    private val sources = RemoteAction.UseTv(TvFunction.SOURCES)
    private val liveTv = RemoteAction.UseTv(TvFunction.LIVE_TV)
    private val youtube = RemoteAction.OpenApp("com.google.android.youtube.tv")
    private val netflix = RemoteAction.OpenApp("com.netflix.ninja")
    private val primeVideo = RemoteAction.OpenApp("com.amazon.amazonvideo.livingroom")
    private val disneyPlus = RemoteAction.OpenApp("com.disney.disneyplus")
    private val tubi = RemoteAction.OpenApp("com.tubitv")

    private val packages = mutableMapOf(
        stockHome to PackageState.DISABLED,
        liveChannels to PackageState.ABSENT,
        tvSettings to PackageState.ACTIVE,
        tclPanel to PackageState.ABSENT,
        vendor to PackageState.ACTIVE,
        settingsRelay to PackageState.ACTIVE,
    ).apply { relays.forEach { put(it, PackageState.ACTIVE) } }
    private val available = mutableSetOf(settings, sources, liveTv, youtube, netflix, primeVideo, disneyPlus, tubi)

    private val tclTable = table(
        KeyEvent.KEYCODE_GUIDE to stockHome,
        KeyEvent.KEYCODE_BUTTON_3 to stockHome,
        KeyEvent.KEYCODE_PROFILE_SWITCH to stockHome,
    )
    private val emulatorTable = table(
        KeyEvent.KEYCODE_DVR to liveChannels,
        KeyEvent.KEYCODE_GUIDE to liveChannels,
        KeyEvent.KEYCODE_TV to liveChannels,
        KeyEvent.KEYCODE_TV_INPUT to liveChannels,
        KeyEvent.KEYCODE_PAIRING to tvSettings,
    )

    private fun table(vararg entries: Pair<Int, String>) =
        FirmwareKeys.Table(entries.associate { (code, name) -> checkNotNull(RemoteKey.of(code)) to name })

    private fun resolver(brand: String, firmware: FirmwareKeys, manufacturer: String = brand) = OriginResolver(
        firmware = firmware,
        knownKeys = KnownKeys.forBrand(brand, manufacturer),
        packageState = { packages[it] ?: PackageState.UNKNOWN },
        available = { it in available },
    )

    private fun resolve(
        code: Int,
        brand: String,
        firmware: FirmwareKeys = FirmwareKeys.Absent,
        scanCode: Int = 0,
        manufacturer: String = brand,
        stockHomeDisabled: Boolean = true,
        otherKeyApp: Boolean = false,
    ) = resolver(brand, firmware, manufacturer).resolve(checkNotNull(RemoteKey.of(code, scanCode)), stockHomeDisabled, otherKeyApp)

    private fun remapped(action: RemoteAction) = KeyOrigin.Remapped(action)
    private fun original(function: RemoteAction? = null) = KeyOrigin.Original(function)

    @Test
    fun `TCL keys lost with the stock home are remapped whatever their scan code`() {
        val expected = mapOf(
            83 to settings, 176 to settings, 4077 to settings, 172 to liveTv,
            4001 to liveTv, 190 to youtube, 4065 to youtube, 4062 to netflix, 4099 to primeVideo,
        )
        expected.forEach { (code, action) ->
            assertEquals("$code", remapped(action), resolve(code, "TCL", tclTable))
            assertEquals("$code", remapped(action), resolve(code, "TCL", tclTable, scanCode = 233))
        }
        assertEquals(KeyOrigin.NoEffect, resolve(KeyEvent.KEYCODE_PROFILE_SWITCH, "TCL", tclTable))
        assertEquals(original(), resolve(KeyEvent.KEYCODE_CHANNEL_UP, "TCL", tclTable))
    }

    @Test
    fun `Thomson keys lost with the stock home are remapped with or without a readable table`() {
        val expected = mapOf(
            83 to settings, 178 to sources, 170 to sources, 190 to youtube,
            191 to netflix, 195 to primeVideo, 193 to disneyPlus,
        )
        listOf(FirmwareKeys.Absent, FirmwareKeys.Unreadable(IllegalStateException()), table()).forEach { firmware ->
            expected.forEach { (code, action) ->
                assertEquals("$code", remapped(action), resolve(code, "Thomson", firmware))
            }
        }
        val routed = table(*expected.keys.map { it to stockHome }.toTypedArray())
        expected.forEach { (code, action) -> assertEquals("$code", remapped(action), resolve(code, "THOMSON", routed)) }
    }

    @Test
    fun `the emulator remaps what its missing TV app handled and keeps the rest`() {
        listOf(170, 178).forEach { assertEquals(remapped(sources), resolve(it, "google", emulatorTable)) }
        assertEquals(remapped(liveTv), resolve(172, "google", emulatorTable))
        assertEquals(KeyOrigin.NoEffect, resolve(KeyEvent.KEYCODE_DVR, "google", emulatorTable))
        assertEquals(original(RemoteAction.OpenApp(tvSettings)), resolve(KeyEvent.KEYCODE_PAIRING, "google", emulatorTable))
        available -= setOf(sources, liveTv)
        listOf(170, 172, 178).forEach { assertEquals(KeyOrigin.NoEffect, resolve(it, "google", emulatorTable)) }
    }

    @Test
    fun `an unknown brand only gets the meaning Android gives to its codes`() {
        assertEquals(remapped(settings), resolve(83, "Example"))
        assertEquals(remapped(settings), resolve(176, "Example"))
        listOf(170, 172, 178, 190, 191, 193, 194, 195, 295, 606, 607, 1503, 1561, 1562, 4001, 4062, 4065, 4077, 4099).forEach {
            assertEquals("$it", original(), resolve(it, "Example"))
        }
        val lost = table(170 to stockHome, 172 to stockHome, 178 to stockHome, 190 to stockHome)
        assertEquals(remapped(sources), resolve(170, "Example", lost))
        assertEquals(remapped(liveTv), resolve(172, "Example", lost))
        assertEquals(remapped(sources), resolve(178, "Example", lost))
        assertEquals(KeyOrigin.NoEffect, resolve(190, "Example", lost))
    }

    @Test
    fun `a code whose app depends on the brand follows the brand or the manufacturer`() {
        assertEquals(remapped(disneyPlus), resolve(193, "Thomson"))
        assertEquals(remapped(primeVideo), resolve(194, "Xiaomi"))
        assertEquals(remapped(primeVideo), resolve(194, "Example", manufacturer = "xiaomi"))
        mapOf(
            190 to youtube, 295 to primeVideo, 607 to disneyPlus, 606 to tubi,
            1503 to primeVideo, 1562 to disneyPlus, 1561 to tubi,
        ).forEach { (code, action) ->
            assertEquals("$code", remapped(action), resolve(code, "Hisense"))
        }
        assertEquals(original(), resolve(193, "TCL"))
        assertEquals(original(), resolve(4062, "Thomson"))
    }

    @Test
    fun `an ambiguous code is remapped only when the table proves it lost`() {
        val gone = "com.example.gone"
        packages[gone] = PackageState.ABSENT
        mapOf(190 to youtube, 193 to netflix).forEach { (code, action) ->
            (relays + stockHome + gone).forEach { assertEquals("$code $it", remapped(action), resolve(code, "Xiaomi", table(code to it))) }
            assertEquals(original(RemoteAction.OpenApp(vendor)), resolve(code, "Xiaomi", table(code to vendor)))
            assertEquals(original(), resolve(code, "Xiaomi", table(code to "com.example.hidden")))
            listOf(FirmwareKeys.Absent, FirmwareKeys.Unreadable(IllegalStateException()), table()).forEach {
                assertEquals(original(), resolve(code, "Xiaomi", it))
                assertEquals(original(), resolve(code, "Xiaomi", it, stockHomeDisabled = false))
            }
            assertEquals(original(action), resolve(code, "Xiaomi", table(code to stockHome), stockHomeDisabled = false))
        }
    }

    @Test
    fun `a code whose app is not known for the brand never opens one`() {
        listOf(191, 192).forEach {
            assertEquals(original(), resolve(it, "Xiaomi"))
            assertEquals(original(RemoteAction.OpenApp(vendor)), resolve(it, "Xiaomi", table(it to vendor)))
            assertEquals(KeyOrigin.NoEffect, resolve(it, "Xiaomi", table(it to stockHome)))
        }
    }

    @Test
    fun `nothing is remapped while the stock home is active`() {
        packages[stockHome] = PackageState.ACTIVE
        fun name(code: Int, brand: String, firmware: FirmwareKeys) = resolve(code, brand, firmware, stockHomeDisabled = false)
        assertEquals(original(youtube), name(190, "TCL", tclTable))
        assertEquals(original(), name(172, "TCL", tclTable))
        assertEquals(original(netflix), name(4062, "TCL", tclTable))
        assertEquals(original(), name(183, "TCL", tclTable))
        assertEquals(original(), name(172, "google", emulatorTable))
        assertEquals(original(RemoteAction.OpenApp(vendor)), name(190, "TCL", table(190 to vendor)))
        relays.forEach { assertEquals(original(netflix), name(191, "Thomson", table(191 to it))) }
        assertEquals(original(settings), name(176, "Example", table(176 to settingsRelay)))
    }

    @Test
    fun `an app or live TV button is remapped whatever the state of what handles it`() {
        listOf(PackageState.ACTIVE, PackageState.UNKNOWN).forEach {
            packages[vendor] = it
            assertEquals(remapped(primeVideo), resolve(295, "Hisense", table(295 to vendor)))
            assertEquals(remapped(liveTv), resolve(4001, "TCL", table(4001 to vendor)))
        }
        assertEquals(original(), resolve(295, "Example", table(295 to vendor)))
        packages[vendor] = PackageState.ACTIVE
        available -= setOf(primeVideo, liveTv)
        assertEquals(original(RemoteAction.OpenApp(vendor)), resolve(295, "Hisense", table(295 to vendor)))
        assertEquals(original(RemoteAction.OpenApp(vendor)), resolve(4001, "TCL", table(4001 to vendor)))
    }

    @Test
    fun `an app that handles its own button keeps it`() {
        packages[netflix.packageName] = PackageState.ACTIVE
        assertEquals(original(netflix), resolve(4062, "TCL", table(4062 to netflix.packageName)))
    }

    @Test
    fun `other keys stay with an active app even when their code is known`() {
        listOf(83, 172, 176, 178).forEach {
            assertEquals("$it", original(RemoteAction.OpenApp(vendor)), resolve(it, "TCL", table(it to vendor)))
        }
    }

    @Test
    fun `a relay loses Settings, Source and app buttons with the stock home`() {
        relays.forEach { relay ->
            listOf(83, 176).forEach { assertEquals(remapped(settings), resolve(it, "Example", table(it to relay))) }
            listOf(170, 178).forEach { assertEquals(remapped(sources), resolve(it, "Example", table(it to relay))) }
            assertEquals(remapped(netflix), resolve(191, "Thomson", table(191 to relay)))
            assertEquals(original(), resolve(172, "Thomson", table(172 to relay)))
            assertEquals(original(), resolve(191, "Example", table(191 to relay)))
        }
        available.clear()
        listOf(83, 178, 191).forEach {
            assertEquals("$it", KeyOrigin.NoEffect, resolve(it, "Thomson", table(it to relays.first())))
        }
    }

    @Test
    fun `the MediaTek service only relays the Settings key`() {
        assertEquals(remapped(settings), resolve(176, "Example", table(176 to settingsRelay)))
        listOf(83, 178).forEach {
            assertEquals("$it", original(RemoteAction.OpenApp(settingsRelay)), resolve(it, "Thomson", table(it to settingsRelay)))
        }
    }

    @Test
    fun `a disabled or missing app is remapped, an app Android hides keeps Settings and Source`() {
        listOf(83 to settings, 178 to sources).forEach { (code, action) ->
            listOf(PackageState.DISABLED, PackageState.ABSENT).forEach {
                packages[vendor] = it
                assertEquals(remapped(action), resolve(code, "Thomson", table(code to vendor)))
            }
            packages[vendor] = PackageState.UNKNOWN
            assertEquals(original(), resolve(code, "Thomson", table(code to vendor)))
            assertEquals(original(), resolve(code, "Thomson", table(code to vendor), stockHomeDisabled = false))
        }
    }

    @Test
    fun `Source is left to the panel of the TV unless that panel is gone`() {
        listOf(PackageState.ACTIVE, PackageState.UNKNOWN).forEach {
            packages[tclPanel] = it
            assertEquals(original(sources), resolve(178, "TCL", tclTable))
            assertEquals(original(sources), resolve(178, "TCL", table(178 to stockHome)))
            assertEquals(remapped(settings), resolve(83, "TCL", tclTable))
        }
        listOf(PackageState.DISABLED, PackageState.ABSENT).forEach {
            packages[tclPanel] = it
            assertEquals(remapped(sources), resolve(178, "TCL", tclTable))
        }
    }

    @Test
    fun `a missing replacement leaves a dead key without effect and an unlisted key untouched`() {
        available.clear()
        assertEquals(KeyOrigin.NoEffect, resolve(190, "TCL", tclTable))
        assertEquals(KeyOrigin.NoEffect, resolve(172, "TCL", tclTable))
        assertEquals(original(), resolve(4062, "TCL", tclTable))
        assertEquals(original(), resolve(83, "TCL", tclTable))
    }

    @Test
    fun `a choice wins over the default of its key as long as it can run`() {
        val resolver = resolver("TCL", tclTable)
        val defaults = mapOf(
            original() to RemoteDecision.LeaveToTv,
            original(netflix) to RemoteDecision.LeaveToTv,
            remapped(youtube) to RemoteDecision.Run(youtube),
            KeyOrigin.NoEffect to RemoteDecision.NoEffect,
            KeyOrigin.LeftToOtherApp to RemoteDecision.LeaveToTv,
        )
        defaults.forEach { (origin, default) ->
            assertEquals("$origin", RemoteDecision.Run(primeVideo), resolver.decide(primeVideo, origin))
            assertEquals("$origin", default, resolver.decide(choice = null, origin))
            available -= primeVideo
            assertEquals("$origin", default, resolver.decide(primeVideo, origin))
            available += primeVideo
            assertEquals("$origin", RemoteDecision.LeaveToTv, resolver.decide(RemoteAction.KeepOriginal, origin))
        }
    }

    @Test
    fun `another key app takes over dead keys and leaves the others as they are`() {
        packages[tclPanel] = PackageState.ACTIVE
        fun shared(code: Int, home: Boolean = true) =
            resolve(code, "TCL", tclTable, stockHomeDisabled = home, otherKeyApp = true)
        listOf(83, 172, 190, 288, 4001, 4062).forEach { assertEquals("$it", KeyOrigin.LeftToOtherApp, shared(it)) }
        assertEquals(original(sources), shared(178))
        assertEquals(original(), shared(KeyEvent.KEYCODE_CHANNEL_UP))
        assertEquals(original(youtube), shared(190, home = false))
        assertEquals(original(netflix), shared(4062, home = false))
    }

    @Test
    fun `a button known only by its scan code keeps its unknown function`() {
        assertEquals(original(), resolve(KeyEvent.KEYCODE_UNKNOWN, "TCL", tclTable, scanCode = 377))
    }
}
