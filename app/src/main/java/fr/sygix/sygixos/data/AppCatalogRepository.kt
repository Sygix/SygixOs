/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.util.Log
import fr.sygix.sygixos.domain.AppCatalog
import fr.sygix.sygixos.domain.GridChoices
import fr.sygix.sygixos.domain.GridPlace
import fr.sygix.sygixos.domain.InstalledApps
import fr.sygix.sygixos.domain.PackageChange
import fr.sygix.sygixos.domain.RemovedUpNextContent
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.domain.alphabetical
import fr.sygix.sygixos.domain.attempt
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.model.UpNextPosition
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class Catalog(val dock: List<TvApp>, val grid: List<TvApp>, val addable: List<TvApp> = emptyList())

class AppCatalogRepository(
    private val reader: InstalledAppsReader,
    private val prefs: LauncherPrefs,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val changes: SharedFlow<PackageChange> = MutableSharedFlow(),
) {
    private val installed = MutableStateFlow<InstalledApps?>(null)
    private val locale = MutableStateFlow(Locale.ROOT)
    val names: Flow<Comparator<String>> = locale.map(::alphabetical)
    val languageChanges: Flow<Unit> = changes.filter { it == PackageChange.All }.map { }
    private val alphabet get() = alphabetical(locale.value)
    private val reading = Mutex()

    private val choices: Flow<GridChoices> = prefs.gridChoices.retryingReads()

    val hiddenWithDates: Flow<Map<String, Long?>> = prefs.hiddenWithDates.retryingReads()

    val disabledSources: Flow<Set<String>> = prefs.disabledSources.retryingReads()
    val upNextVisible: Flow<Boolean> = prefs.upNextVisible.retryingReads()
    val upNextPosition: Flow<UpNextPosition> = prefs.upNextPosition.retryingReads()
    val visualMotion: Flow<Boolean> = prefs.visualMotion.retryingReads()

    val upNextRemoved: Flow<List<RemovedUpNextContent>> = prefs.removed

    suspend fun restoreUpNext(key: UpNextContentKey) = prefs.restoreRemoved(key)

    suspend fun setUpNextVisible(visible: Boolean) = prefs.setUpNextVisible(visible)
    suspend fun setUpNextPosition(position: UpNextPosition) = prefs.setUpNextPosition(position)
    suspend fun setVisualMotion(enabled: Boolean) = prefs.setVisualMotion(enabled)

    val allApps: Flow<List<TvApp>> = combine(installed.filterNotNull(), choices.map { it.added }.distinctUntilChanged(), InstalledApps::ofLauncher)
        .distinctUntilChanged()

    val catalog: Flow<Catalog> = combine(installed.filterNotNull(), choices, names) { apps, choices, names ->
        val shown = apps.shown(choices)
        Catalog(
            dock = AppCatalog.dock(shown, choices.pinned),
            grid = AppCatalog.grid(shown, names, choices.order),
            addable = apps.addable(choices),
        )
    }.distinctUntilChanged()

    suspend fun follow() {
        changes.onSubscription { emit(PackageChange.All) }.collect { change ->
            when (change) {
                is PackageChange.One -> refreshApp(change.packageName)
                PackageChange.All -> refreshApps()
            }
        }
    }

    suspend fun refreshApps() = reading.withLock {
        locale.value = withContext(io) { reader.language() }
        val known = installed.value ?: prefs.cachedApps.retryingReads().first()
        installed.value = known
        val tv = read { reader.tvApps() }.getOrNull()?.takeIf { it.isNotEmpty() || known?.tv.isNullOrEmpty() }
        if (tv == null) {
            installed.value = known ?: InstalledApps()
            return@withLock
        }
        if (known == null) installed.value = InstalledApps(tv)
        val tvPackages = tv.mapTo(HashSet()) { it.packageName }
        val ordinary = read { reader.ordinaryApps(tvPackages) }
            .getOrElse { known?.ordinary.orEmpty().filter { it.packageName !in tvPackages } }
        publish(InstalledApps(tv, ordinary), known)
    }

    private suspend fun read(apps: () -> Result<List<TvApp>>): Result<List<TvApp>> =
        withContext(io) { apps().map { found -> found.sortedBy { it.packageName } } }

    suspend fun refreshApp(packageName: String) = reading.withLock {
        val known = installed.value ?: return@withLock
        withContext(io) { reader.app(packageName) }.onSuccess { publish(known.with(packageName, it), known) }
    }

    private suspend fun publish(apps: InstalledApps, known: InstalledApps?) {
        if (apps == known) return
        installed.value = apps
        attempt { prefs.setCachedApps(apps) }.onFailure { Log.w("SygixOs", "cause=storage-failed", it) }
    }

    private suspend fun choose(transform: (GridChoices, InstalledApps) -> GridChoices): GridChoices {
        val apps = installed.filterNotNull().first()
        return prefs.updateGrid { transform(it, apps) }
    }

    suspend fun addToGrid(packageName: String) {
        choose { choices, apps -> choices.add(packageName, apps, alphabet) }
    }

    suspend fun removeFromGrid(packageName: String): GridPlace =
        choose { choices, apps -> choices.remove(packageName, apps) }.placeOf(packageName)

    suspend fun restoreToGrid(packageName: String, place: GridPlace) {
        choose { choices, apps -> choices.restore(packageName, place, apps, alphabet) }
    }

    suspend fun togglePin(packageName: String) {
        choose { choices, apps ->
            val dock = AppCatalog.dock(apps.shown(choices), choices.pinned).map { it.packageName }
            choices.copy(pinned = AppCatalog.togglePinned(choices.pinned, dock, packageName))
        }
    }

    suspend fun moveInGrid(packageName: String, delta: Int) {
        choose { choices, apps ->
            val order = AppCatalog.grid(apps.shown(choices), alphabet, choices.order).map { it.packageName }
            choices.copy(order = withHiddenKept(choices, apps, AppCatalog.move(order, packageName, delta)))
        }
    }

    suspend fun setGridOrder(order: List<String>) {
        choose { choices, apps -> choices.copy(order = withHiddenKept(choices, apps, order)) }
    }

    private fun withHiddenKept(choices: GridChoices, apps: InstalledApps, visibleOrder: List<String>): List<String> {
        if (choices.hidden.isEmpty()) return visibleOrder
        val oldFull = AppCatalog.grid(apps.ofLauncher(choices.added), alphabet, choices.order).map { it.packageName }
        val remaining = visibleOrder.toMutableList()
        return oldFull.map { pkg -> if (pkg in choices.hidden) pkg else remaining.removeFirstOrNull() }
            .filterNotNull() + remaining
    }

    suspend fun unhideApps(packages: Collection<String>) {
        prefs.updateGrid { it.unhide(packages) }
    }

    suspend fun toggleSource(packageName: String) {
        prefs.updateDisabledSources { disabled ->
            if (packageName in disabled) disabled - packageName else disabled + packageName
        }
    }
}
