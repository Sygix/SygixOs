/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.*
import fr.sygix.sygixos.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PrivilegedShellTest {
    private class Access : AdbAccess {
        override val state = MutableStateFlow(AdbAccessState.READY)
        val commands = mutableListOf<String>()
        var response: (String) -> Result<String> = { Result.success("") }
        override fun debugEnabled() = true
        override suspend fun connect() = Result.success(Unit)
        override suspend fun execute(command: String): Result<String> { commands += command; return response(command) }
        override fun close() = Unit
    }
    private var snapshot = HomeScreenSnapshot(provisioned = true, ownHomeEnabled = true, stock = StockHomePackages.associateWith { StockHomeState.ACTIVE })
    private var services: String? = null
    private var enabled = false
    private val access = Access()
    private fun shell(previous: String? = null) = PrivilegedShell(access, HomeStateReader { Result.success(snapshot) }, 12, { services }, { enabled }, { previous })

    @Test fun arbitraryTargetsAreRejectedWithoutSending() = runTest {
        assertTrue(shell().disable("another.app").isFailure)
        assertTrue(shell().restore("fr.sygix.sygixos").isFailure)
        assertTrue(shell().setHome("another.app/.Home").isFailure)
        assertTrue(shell().setHome("com.google.android.apps.tv.launcherx/.Home;id").isFailure)
        assertTrue(access.commands.isEmpty())
    }

    @Test fun disableRequiresReadBackAndCurrentUser() = runTest {
        val packageName = StockHomePackages.first()
        assertTrue(shell().disable(packageName).isFailure)
        assertEquals(listOf("pm disable-user --user 12 $packageName"), access.commands)
        access.response = { snapshot = snapshot.copy(stock = snapshot.stock + (packageName to StockHomeState.DISABLED_USER)); Result.success("") }
        assertTrue(shell().disable(packageName).isSuccess)
    }

    @Test fun unconfiguredDeviceCannotBeDisabled() = runTest {
        snapshot = snapshot.copy(provisioned = false)
        assertTrue(shell().disable(StockHomePackages.first()).isFailure)
        assertTrue(access.commands.isEmpty())
    }

    private inner class Tv(var mode: String = "ACCESS_RESTRICTED_SETTINGS: allow", val lift: Result<String> = Result.success(""), val enforces: Boolean = true) {
        fun answer(command: String): Result<String> {
            when {
                command == READ_BLOCK -> return Result.success(mode)
                command == LIFT_BLOCK -> return lift.onSuccess { mode = "ACCESS_RESTRICTED_SETTINGS: allow; time=+1s ago" }
                "enabled_accessibility_services" in command -> {
                    val blocked = enforces && Regex(": (deny|ignore)").containsMatchIn(mode)
                    services = command.substringAfter("'").substringBefore("'").split(':').filterNot { blocked && it == SygixHomeService }.joinToString(":")
                }
                command.endsWith("accessibility_enabled 1") -> enabled = true
            }
            return Result.success("")
        }
    }

    @Test fun accessibilityPreservesOtherServicesAndTurnsAccessibilityOn() = runTest {
        services = OTHER
        access.response = Tv()::answer
        assertTrue(shell().enableAccessibility().isSuccess)
        assertEquals(listOf(READ_BLOCK, "settings --user 12 put secure enabled_accessibility_services '$OTHER:$SygixHomeService'", "settings --user 12 put secure accessibility_enabled 1"), access.commands)
    }

    @Test fun aTvThatBlocksTheAppIsUnblockedBeforeTheServiceIsAdded() = runTest {
        for (mode in listOf("ACCESS_RESTRICTED_SETTINGS: deny; rejectTime=+2m3s ago", "No operations.\nDefault mode: deny")) {
            services = null
            access.commands.clear()
            access.response = Tv(mode)::answer
            assertTrue(mode, shell().enableAccessibility().isSuccess)
            assertEquals(mode, listOf(READ_BLOCK, LIFT_BLOCK, SAVE, READ_BLOCK), access.commands.take(4))
            assertEquals(mode, SygixHomeService, services)
        }
    }

    @Test fun aBlockedServiceIsLinkedAgainOnlyOnceUnblocked() = runTest {
        services = SygixHomeService
        access.response = Tv("ACCESS_RESTRICTED_SETTINGS: ignore; rejectTime=+2m3s ago")::answer
        assertTrue(shell().rebindAccessibility().isSuccess)
        assertEquals(listOf(READ_BLOCK, LIFT_BLOCK, SAVE, READ_BLOCK), access.commands.take(4))
        assertEquals(SygixHomeService, services)
    }

    @Test fun aRefusedLiftIsNotSavedAndTheListReadBackDecides() = runTest {
        for (enforces in listOf(true, false)) {
            services = OTHER
            access.commands.clear()
            access.response = Tv("ACCESS_RESTRICTED_SETTINGS: deny", lift = Result.failure(ShellOperationFailure("Permission denied")), enforces = enforces)::answer
            assertEquals(!enforces, shell().enableAccessibility().isSuccess)
            assertTrue(LIFT_BLOCK in access.commands)
            assertFalse(SAVE in access.commands)
        }
    }

    @Test fun aServiceRemovedAfterItsActivationOrItsLinkIsAFailure() = runTest {
        val writes = listOf<Pair<String, suspend PrivilegedShell.() -> Result<Unit>>>(
            OTHER to { enableAccessibility() },
            "$OTHER:$SygixHomeService" to { rebindAccessibility() },
        )
        for ((before, write) in writes) {
            services = before
            enabled = true
            access.response = Tv()::answer
            backgroundScope.launch { delay(PrivilegedShell.SETTLE_MS / 2); services = OTHER }
            assertTrue(before, shell().write().isFailure)
            assertTrue(before, enabled)
        }
    }

    @Test fun nothingIsUnblockedWithoutABlockOrWithoutTheSetting() = runTest {
        val replies = listOf("ACCESS_RESTRICTED_SETTINGS: allow; time=+1s ago", "No operations.\nDefault mode: allow", "").map { Result.success(it) } +
            Result.failure(ShellOperationFailure("Unknown operation"))
        for (reply in replies) {
            services = null
            access.commands.clear()
            val tv = Tv()
            access.response = { command -> if (command == READ_BLOCK) reply else tv.answer(command) }
            assertTrue("$reply", shell().enableAccessibility().isSuccess)
            assertTrue("$reply", access.commands.none { it == LIFT_BLOCK || it == SAVE })
        }
    }

    @Test fun theBlockIsReadWithoutChangingAnything() = runTest {
        val answers = mapOf(
            "ACCESS_RESTRICTED_SETTINGS: deny; time=+1s ago" to true,
            "ACCESS_RESTRICTED_SETTINGS: allow; time=+1s ago" to false,
            "ACCESS_RESTRICTED_SETTINGS: ignore" to true,
            "ACCESS_RESTRICTED_SETTINGS: default; time=+1s ago" to false,
            "No operations.\nDefault mode: deny" to false,
            "No operations.\nDefault mode: allow" to false,
        )
        for ((mode, restricted) in answers) {
            access.response = Tv(mode)::answer
            assertEquals(mode, restricted, shell().settingsRestricted().getOrThrow())
        }
        assertEquals(List(answers.size) { READ_BLOCK }, access.commands)
        access.response = { Result.failure(IllegalStateException()) }
        assertTrue(shell().settingsRestricted().isFailure)
    }

    @Test fun theLiftAloneLeavesTheServicesAsTheyAre() = runTest {
        services = OTHER
        access.response = Tv("ACCESS_RESTRICTED_SETTINGS: deny")::answer
        assertTrue(shell().allowRestrictedSettings().isSuccess)
        assertEquals(listOf(READ_BLOCK, LIFT_BLOCK, SAVE, READ_BLOCK), access.commands)
        assertEquals(OTHER, services)
    }

    @Test fun malformedAccessibilityListCannotInjectCommands() = runTest {
        services = "another.accessibility/.Service';id"
        assertTrue(shell().enableAccessibility().isFailure)
        assertTrue(access.commands.isEmpty())
    }

    @Test fun aServiceInTheListWithAccessibilityOffIsAFailure() = runTest {
        val tv = Tv()
        access.response = { command -> if (command.endsWith("accessibility_enabled 1")) Result.success("") else tv.answer(command) }
        assertTrue(shell().enableAccessibility().isFailure)
        assertEquals(SygixHomeService, services)
    }

    @Test fun overlayIsFlushedAndReadBackBeforeSuccess() = runTest {
        val read = "appops get --user 12 fr.sygix.sygixos SYSTEM_ALERT_WINDOW"
        val allow = "appops set --user 12 fr.sygix.sygixos SYSTEM_ALERT_WINDOW allow"
        access.response = { command -> Result.success(if (command != read) "" else if (allow in access.commands) "SYSTEM_ALERT_WINDOW: allow" else "SYSTEM_ALERT_WINDOW: ignore") }
        assertTrue(shell().grantOverlay().isFailure)
        assertEquals(listOf(read, allow, SAVE, read), access.commands)
        access.commands.clear()
        snapshot = snapshot.copy(overlay = true)
        assertTrue(shell().grantOverlay().isSuccess)
        assertTrue(access.commands.isEmpty())
    }

    @Test fun noVendorOperationIsNotAnError() = runTest {
        access.response = { Result.failure(ShellOperationFailure("Unknown operation")) }
        assertEquals(VendorBootOutcome(false), shell().grantVendorBoot().getOrThrow())
        assertEquals(2, access.commands.size)
        assertTrue(access.commands.all { it.startsWith("appops get --user 12 fr.sygix.sygixos ") })
    }

    @Test fun alreadyAllowedVendorBootDoesNotWrite() = runTest {
        access.response = { Result.success("AUTO_START: allow") }
        assertEquals(VendorBootOutcome(true, false), shell().grantVendorBoot().getOrThrow())
        assertTrue(access.commands.none { it.startsWith("appops set") })
    }

    @Test fun aVendorBootLeftToItsDefaultIsWritten() = runTest {
        access.response = { command -> Result.success(if (!command.startsWith("appops get")) "" else if (SAVE in access.commands) "AUTO_START: allow" else "No operations.\nDefault mode: allow") }
        assertEquals(VendorBootOutcome(true, true), shell().grantVendorBoot().getOrThrow())
    }

    @Test fun aVendorBootThatStaysRefusedIsAFailure() = runTest {
        access.response = { Result.success("AUTO_START: ignore") }
        assertTrue(shell().grantVendorBoot().isFailure)
    }

    @Test fun vendorReadFailureIsNotAbsence() = runTest {
        access.response = { Result.failure(ShellOperationFailure("Permission denied")) }
        assertTrue(shell().grantVendorBoot().isFailure)
    }

    @Test fun previousHomeMustBeRecordedAndEnabled() = runTest {
        val component = "another.home/.Home"
        snapshot = snapshot.copy(enabledHomes = setOf(component))
        assertTrue(shell().setHome(component).isFailure)
        assertTrue(access.commands.isEmpty())
        access.response = { if (it.startsWith("cmd role")) Result.success("another.home") else Result.success("Success") }
        assertTrue(shell(component).setHome(component).isSuccess)
    }

    @Test fun theGoogleTvHomeNeedsNoRecordButMustBeEnabled() = runTest {
        val googleTv = "com.google.android.apps.tv.launcherx"
        val component = "$googleTv/.home.HomeActivity"
        assertTrue(shell().setHome(component).isFailure)
        assertTrue(access.commands.isEmpty())
        snapshot = snapshot.copy(enabledHomes = setOf("another.home/.Home", component))
        access.response = { if (it.startsWith("cmd role")) Result.success(googleTv) else Result.success("Success") }
        assertTrue(shell("removed.home/.Home").setHome(component).isSuccess)
        assertTrue("cmd package set-home-activity --user 12 $component" in access.commands)
    }

    @Test fun effectiveHomeRequiresResolutionAndHighestPriority() {
        val own = "fr.sygix.sygixos"
        assertFalse(isEffectiveHome(SygixHomeComponent, listOf(own to 0, "stock.home" to 2), own))
        assertFalse(isEffectiveHome("android/.ResolverActivity", listOf(own to 0), own))
        assertTrue(isEffectiveHome(SygixHomeComponent, listOf(own to 0, "settings.home" to -1000), own))
    }

    private companion object {
        const val OTHER = "another.accessibility/.Service"
        const val SAVE = "cmd appops write-settings"
        const val READ_BLOCK = "appops get --user 12 fr.sygix.sygixos ACCESS_RESTRICTED_SETTINGS"
        const val LIFT_BLOCK = "appops set --user 12 fr.sygix.sygixos ACCESS_RESTRICTED_SETTINGS allow"
    }
}
