/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

data class RemoteButton(
    val choice: RemoteAction?,
    val origin: KeyOrigin,
    val decision: RemoteDecision,
    val targetMissing: Boolean,
    val removable: Boolean,
)

data class RemoteButtonsState(val buttons: Map<RemoteKey, RemoteButton>, val known: Set<RemoteKey>, val choicesRead: Boolean) {
    val decisions: Map<RemoteKey, RemoteDecision> = buttons.mapValues { it.value.decision }

    fun lineOf(pressed: RemoteKey): RemoteKey {
        val shared = RemoteKey.of(pressed.keyCode)
        val listed = buttons.keys.filter { it.keyCode == pressed.keyCode }
        return when {
            shared == null || pressed in listed -> pressed
            shared in known || listed == listOf(shared) -> shared
            else -> pressed
        }
    }
}

class RemoteButtons(
    private val firmware: suspend () -> FirmwareKeys,
    private val knownKeys: Map<Int, KnownKey>,
    private val choices: Flow<Map<RemoteKey, RemoteAction?>?>,
    private val otherKeyApp: Flow<Boolean>,
    private val packageChanges: Flow<PackageChange>,
    private val packageState: (String) -> PackageState,
    private val actions: RemoteActions,
) {
    private sealed interface Change {
        class Choices(val value: Map<RemoteKey, RemoteAction?>?) : Change
        class OtherKeyApp(val active: Boolean) : Change
        class Package(val change: PackageChange) : Change
        class Target(val action: RemoteAction) : Change
    }

    private class Resolved(val button: RemoteButton, val packages: Set<String>, val targets: Set<RemoteAction>)

    private val mutableState = MutableStateFlow<RemoteButtonsState?>(null)
    val state: StateFlow<RemoteButtonsState?> = mutableState.asStateFlow()

    private val resolved = mutableMapOf<RemoteKey, Resolved>()
    private val packages = mutableMapOf<String, PackageState>()
    private val targets = mutableMapOf<RemoteAction, Boolean>()
    private val usedPackages = mutableSetOf<String>()
    private val usedTargets = mutableSetOf<RemoteAction>()
    private lateinit var resolver: OriginResolver
    private var firmwareKeys = emptySet<RemoteKey>()
    private var defaultKeys = emptySet<RemoteKey>()
    private var stored: Map<RemoteKey, RemoteAction?>? = null
    private var choicesRead = false
    private var otherActive: Boolean? = null
    private var stockHomeDisabled = false

    fun start(scope: CoroutineScope, worker: CoroutineDispatcher): Job = scope.launch(worker) {
        val table = firmware()
        resolver = OriginResolver(table, knownKeys, ::stateOf, ::canRun)
        firmwareKeys = (table as? FirmwareKeys.Table)?.packages?.keys.orEmpty()
        defaultKeys = firmwareKeys + knownKeys.keys.mapNotNull { RemoteKey.of(it) }
        merge(
            packageChanges.map(Change::Package),
            actions.changes.map(Change::Target),
            otherKeyApp.map(Change::OtherKeyApp),
            choices.map(Change::Choices),
        ).collect { change ->
            val affected = affectedBy(change)
            if (stored != null && otherActive != null) publish(affected)
        }
    }

    private fun affectedBy(change: Change): Set<RemoteKey> = when (change) {
        is Change.Choices -> {
            val before = stored
            choicesRead = change.value != null
            stored = change.value ?: before.orEmpty()
            val keys = before.orEmpty().keys + stored.orEmpty().keys
            if (before == null) defaultKeys + keys else keys.filterTo(mutableSetOf()) { changed(it, before) }
        }
        is Change.OtherKeyApp -> {
            val before = otherActive
            otherActive = change.active
            if (before == change.active) emptySet() else defaultKeys + stored.orEmpty().keys
        }
        is Change.Package -> when (val changed = change.change) {
            is PackageChange.One -> affectedBy(
                packages = packages.refresh(packageState) { it == changed.packageName },
                targets = targets.refresh(actions::available) { it is RemoteAction.UseTv || it == RemoteAction.OpenApp(changed.packageName) },
            )
            PackageChange.All -> affectedBy(packages.refresh(packageState) { true }, targets.refresh(actions::available) { true })
        }
        is Change.Target -> affectedBy(emptySet(), targets.refresh(actions::available) { it == change.action })
    }

    private fun changed(key: RemoteKey, before: Map<RemoteKey, RemoteAction?>): Boolean {
        val now = stored.orEmpty()
        return (key in before) != (key in now) || before[key] != now[key]
    }

    private fun affectedBy(packages: Set<String>, targets: Set<RemoteAction>): Set<RemoteKey> =
        resolved.filterValues { it.packages.any(packages::contains) || it.targets.any(targets::contains) }.keys

    private fun <K, V> MutableMap<K, V>.refresh(read: (K) -> V, concerned: (K) -> Boolean): Set<K> =
        keys.filter(concerned).filterTo(mutableSetOf()) { key -> read(key).let { it != put(key, it) } }

    private fun publish(affected: Set<RemoteKey>) {
        val stockHome = StockHomePackages.map(::stateOf)
        val disabled = PackageState.ACTIVE !in stockHome && PackageState.DISABLED in stockHome
        val keys = if (disabled != stockHomeDisabled) defaultKeys + stored.orEmpty().keys else affected
        stockHomeDisabled = disabled
        for (key in keys) {
            if (key in defaultKeys || key in stored.orEmpty()) resolved[key] = resolve(key) else resolved -= key
        }
        mutableState.value = RemoteButtonsState(resolved.filter(::listed).mapValues { it.value.button }, defaultKeys, choicesRead)
    }

    private fun listed(entry: Map.Entry<RemoteKey, Resolved>): Boolean =
        entry.key in stored.orEmpty() || listedByDefault(entry.key, entry.value.button.origin)

    private fun listedByDefault(key: RemoteKey, origin: KeyOrigin) = key in firmwareKeys || origin !is KeyOrigin.Original

    private fun resolve(key: RemoteKey): Resolved {
        usedPackages.clear()
        usedTargets.clear()
        val choice = stored.orEmpty()[key]
        val origin = resolver.resolve(key, stockHomeDisabled, otherActive == true)
        val button = RemoteButton(
            choice = choice,
            origin = origin,
            decision = resolver.decide(choice, origin),
            targetMissing = choice != null && !canRun(choice),
            removable = key in stored.orEmpty() && !listedByDefault(key, origin),
        )
        return Resolved(button, usedPackages.toSet(), usedTargets.toSet())
    }

    private fun stateOf(name: String): PackageState {
        usedPackages += name
        return packages.getOrPut(name) { packageState(name) }
    }

    private fun canRun(action: RemoteAction): Boolean {
        if (action == RemoteAction.KeepOriginal || action == RemoteAction.DoNothing) return true
        usedTargets += action
        return targets.getOrPut(action) { actions.available(action) }
    }
}
