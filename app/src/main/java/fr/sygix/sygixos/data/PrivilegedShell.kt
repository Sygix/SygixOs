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
import fr.sygix.sygixos.domain.googleTvHome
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

    private suspend fun allow(op: String, refused: (String) -> Boolean = { !Regex("\\b$op: allow\\b").containsMatchIn(it) }): Boolean {
        if (!refused(command(PrivilegedCommands.appopsGet(user, op)))) return false
        command(PrivilegedCommands.appopsAllow(user, op))
        command(PrivilegedCommands.WriteSettings)
        check(!refused(command(PrivilegedCommands.appopsGet(user, op))))
        return true
    }

    override suspend fun grantVendorBoot(): Result<VendorBootOutcome> = attempt {
        val op = PrivilegedCommands.VendorBootOps.firstOrNull { candidate ->
            val response = send(PrivilegedCommands.appopsGet(user, candidate))
            val failure = response.exceptionOrNull()
            if (failure != null && !(failure is ShellOperationFailure && failure.output.contains("Unknown operation", ignoreCase = true))) throw failure
            response.isSuccess && !response.getOrThrow().contains("Unknown operation", ignoreCase = true)
        } ?: return@attempt VendorBootOutcome(false)
        VendorBootOutcome(true, modified = allow(op))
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
        if (component != SygixHomeComponent) {
            val snapshot = snapshot()
            require(component in snapshot.enabledHomes && (component == snapshot.googleTvHome || component == recordedPreviousHome()))
        }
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
            allow(PrivilegedCommands.OverlayOp)
            check(snapshot().overlay)
        }
    }

    override suspend fun settingsRestricted(): Result<Boolean> = attempt {
        explicitRestriction.containsMatchIn(command(PrivilegedCommands.appopsGet(user, PrivilegedCommands.RestrictedSettingsOp)))
    }

    override suspend fun allowRestrictedSettings(): Result<Unit> = attempt {
        allow(PrivilegedCommands.RestrictedSettingsOp) { restriction.containsMatchIn(it) }
    }

    override suspend fun enableAccessibility(): Result<Unit> = attempt {
        val before = services()
        val wanted = if (before.any(::ownService)) before else before + SygixHomeService
        writeOwnService(wanted) {
            if (wanted != before) command(PrivilegedCommands.accessibilityServices(user, wanted))
            if (!accessibilityEnabled()) command(PrivilegedCommands.accessibilityOn(user))
        }
        check(accessibilityEnabled())
    }

    override suspend fun rebindAccessibility(): Result<Unit> = attempt {
        val before = services()
        require(before.any(::ownService))
        writeOwnService(before) {
            command(PrivilegedCommands.accessibilityServices(user, before.filterNot(::ownService)))
            command(PrivilegedCommands.accessibilityServices(user, before))
        }
    }

    private suspend fun writeOwnService(wanted: List<String>, write: suspend () -> Unit) {
        require(wanted.all(::validComponent))
        allowRestrictedSettings()
        write()
        delay(SETTLE_MS)
        check(services().containsAll(wanted))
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
        private val explicitRestriction = Regex("\\b${PrivilegedCommands.RestrictedSettingsOp}: (?:deny|ignore)\\b")
        private val restriction = Regex("\\b(?:${PrivilegedCommands.RestrictedSettingsOp}|Default mode): (?!allow\\b)\\w")
        fun validComponent(value: String): Boolean = component.matches(value)
        fun ownService(value: String): Boolean = value == SygixHomeService || value == "fr.sygix.sygixos/fr.sygix.sygixos.data.HomeAccessibilityService"
    }
}
