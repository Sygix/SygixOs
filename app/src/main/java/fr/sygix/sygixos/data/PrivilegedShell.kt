/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.AdbAccess
import fr.sygix.sygixos.domain.HomeOperations
import fr.sygix.sygixos.domain.HomeStateReader
import fr.sygix.sygixos.domain.StockHomePackages
import fr.sygix.sygixos.domain.SygixHomeComponent
import fr.sygix.sygixos.domain.SygixHomeService
import fr.sygix.sygixos.domain.VendorBootOutcome
import fr.sygix.sygixos.domain.attempt
import fr.sygix.sygixos.model.StockHomeState
import kotlinx.coroutines.delay

class PrivilegedShell(
    private val access: AdbAccess,
    private val reader: HomeStateReader,
    private val user: Int,
    private val readServices: () -> String?,
    private val accessibilityEnabled: () -> Boolean,
    private val recordedPreviousHome: suspend () -> String? = { null },
) : HomeOperations {
    init { require(user >= 0) }

    private suspend fun send(value: String): Result<String> {
        require(PrivilegedCommands.allowed(value))
        return access.execute(value)
    }
    private suspend fun command(value: String): String = send(value).getOrThrow()
    private fun services(): List<String> = readServices().orEmpty().split(':').filter { it.isNotBlank() && it != "null" }
    private suspend fun snapshot() = reader.read().getOrThrow()

    override suspend fun grantVendorBoot(): Result<VendorBootOutcome> = attempt {
        val op = PrivilegedCommands.VendorBootOps.firstOrNull { candidate ->
            val response = send(PrivilegedCommands.appopsGet(user, candidate))
            val failure = response.exceptionOrNull()
            if (failure != null && !(failure is ShellOperationFailure && failure.output.contains("Unknown operation", ignoreCase = true))) throw failure
            response.isSuccess && !response.getOrThrow().contains("Unknown operation", ignoreCase = true)
        } ?: return@attempt VendorBootOutcome(false)
        val before = command(PrivilegedCommands.appopsGet(user, op))
        val modified = !Regex("\\b$op: allow\\b").containsMatchIn(before)
        if (modified) {
            command(PrivilegedCommands.appopsAllow(user, op))
            command(PrivilegedCommands.WriteSettings)
            check(Regex("\\b$op: allow\\b").containsMatchIn(command(PrivilegedCommands.appopsGet(user, op))))
        }
        VendorBootOutcome(true, modified)
    }

    override suspend fun previousHome(): Result<String?> = attempt {
        val holders = command(PrivilegedCommands.homeHolders(user)).lines().filter { it.isNotBlank() }
        if (holders.isEmpty() || holders.singleOrNull() == "fr.sygix.sygixos") return@attempt null
        check(holders.size == 1)
        val candidates = snapshot().enabledHomes.filter { it.substringBefore('/') == holders.single().trim() }
        snapshot().resolvedHome?.takeIf { it in candidates } ?: candidates.singleOrNull()
    }

    override suspend fun setHome(component: String): Result<Unit> = attempt {
        require(validComponent(component))
        val allowed = component == SygixHomeComponent || component in snapshot().enabledHomes
        require(allowed && (component == SygixHomeComponent || component == recordedPreviousHome()))
        command(PrivilegedCommands.setHome(user, component))
        val holder = command(PrivilegedCommands.homeHolders(user))
        check(holder.lines().any { it.trim() == component.substringBefore('/') })
    }

    override suspend fun disable(packageName: String): Result<Unit> = attempt {
        require(packageName in StockHomePackages)
        val before = snapshot()
        check(before.canDisable && before.stock[packageName] == StockHomeState.ACTIVE)
        command(PrivilegedCommands.disable(user, packageName))
        check(snapshot().stock[packageName] == StockHomeState.DISABLED_USER)
    }

    override suspend fun restore(packageName: String): Result<Unit> = attempt {
        require(packageName in StockHomePackages)
        command(PrivilegedCommands.restore(user, packageName))
        check(snapshot().stock[packageName] == StockHomeState.ACTIVE)
    }

    override suspend fun grantOverlay(): Result<Unit> = attempt {
        if (!snapshot().overlay) {
            command(PrivilegedCommands.overlayAllow(user))
            command(PrivilegedCommands.WriteSettings)
            check(snapshot().overlay)
        }
    }

    override suspend fun enableAccessibility(): Result<Unit> = attempt {
        val before = services()
        require(before.all(::validComponent))
        val ownPresent = before.any(::ownService)
        val next = if (ownPresent) before else before + SygixHomeService
        allowRestrictedSettings()
        if (!ownPresent) command(PrivilegedCommands.accessibilityServices(user, next))
        if (!accessibilityEnabled()) command(PrivilegedCommands.accessibilityOn(user))
        delay(SETTLE_MS)
        val after = readServices().orEmpty().split(':')
        check(after.containsAll(before) && snapshot().accessibilityEnabled && accessibilityEnabled())
    }

    override suspend fun rebindAccessibility(): Result<Unit> = attempt {
        val before = services()
        require(before.all(::validComponent) && before.any(::ownService))
        allowRestrictedSettings()
        command(PrivilegedCommands.accessibilityServices(user, before.filterNot(::ownService)))
        command(PrivilegedCommands.accessibilityServices(user, before))
        delay(SETTLE_MS)
        check(services().containsAll(before))
    }

    private suspend fun allowRestrictedSettings() {
        val op = PrivilegedCommands.RestrictedSettingsOp
        val mode = send(PrivilegedCommands.appopsGet(user, op)).getOrNull() ?: return
        if (!Regex("\\b(?:$op|Default mode): (?!allow\\b)\\w").containsMatchIn(mode)) return
        if (send(PrivilegedCommands.appopsAllow(user, op)).isSuccess) send(PrivilegedCommands.WriteSettings)
    }

    override suspend fun removeAccessibility(): Result<Unit> = attempt {
        val others = services().filterNot(::ownService)
        require(others.all(::validComponent))
        command(PrivilegedCommands.accessibilityServices(user, others))
        check(services() == others)
    }

    companion object {
        const val SETTLE_MS = 1_000L
        private val component = Regex(PrivilegedCommands.ComponentPattern)
        fun validComponent(value: String): Boolean = component.matches(value)
        fun ownService(value: String): Boolean = value == SygixHomeService || value == "fr.sygix.sygixos/fr.sygix.sygixos.data.HomeAccessibilityService"
    }
}
