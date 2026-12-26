/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.AppCatalog
import fr.sygix.sygixos.domain.RemovedUpNextContent
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.model.UpNextPosition
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class Catalog(val dock: List<TvApp>, val grid: List<TvApp>)

class AppCatalogRepository(
    private val appsSource: InstalledAppsSource,
    private val prefs: LauncherPrefs,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val installed = MutableStateFlow<List<TvApp>?>(null)

    val hidden: Flow<Set<String>> = prefs.hidden.retryingReads()

    val hiddenWithDates: Flow<Map<String, Long?>> = prefs.hiddenWithDates.retryingReads()

    val disabledSources: Flow<Set<String>> = prefs.disabledSources.retryingReads()
    val upNextVisible: Flow<Boolean> = prefs.upNextVisible.retryingReads()
    val upNextPosition: Flow<UpNextPosition> = prefs.upNextPosition.retryingReads()
    val visualMotion: Flow<Boolean> = prefs.visualMotion.retryingReads()

    val upNextRemoved: Flow<List<RemovedUpNextContent>> = prefs.removed.retryingReads()

    suspend fun restoreUpNext(key: UpNextContentKey) = prefs.restoreRemoved(key)

    suspend fun setUpNextVisible(visible: Boolean) = prefs.setUpNextVisible(visible)
    suspend fun setUpNextPosition(position: UpNextPosition) = prefs.setUpNextPosition(position)
    suspend fun setVisualMotion(enabled: Boolean) = prefs.setVisualMotion(enabled)

    val allApps: Flow<List<TvApp>> = installed.filterNotNull()

    val catalog: Flow<Catalog> = combine(prefs.pinned.retryingReads(), prefs.gridOrder.retryingReads(), hidden, installed.filterNotNull()) { pinned, order, hidden, apps ->
        val visible = apps.filter { it.packageName !in hidden }
        Catalog(
            dock = AppCatalog.dock(visible, pinned.toList()),
            grid = AppCatalog.grid(visible, order),
        )
    }.distinctUntilChanged()

    suspend fun refreshApps() {
        if (installed.value == null) {
            prefs.cachedApps.retryingReads().first().takeIf { it.isNotEmpty() }?.let { installed.value = it }
        }
        val fresh = withContext(io) { runCatching { appsSource.load() }.getOrDefault(emptyList()) }
        if (fresh != installed.value && (fresh.isNotEmpty() || installed.value == null)) {
            installed.value = fresh
            prefs.setCachedApps(fresh)
        }
    }

    suspend fun togglePin(packageName: String) {
        val hidden = prefs.hidden.first()
        val visible = installed.value.orEmpty().filter { it.packageName !in hidden }
        prefs.updatePinned { pinned ->
            val dock = AppCatalog.dock(visible, pinned.toList()).map { it.packageName }
            AppCatalog.togglePinned(pinned.toList(), dock, packageName).toSet()
        }
    }

    suspend fun moveInGrid(packageName: String, delta: Int) {
        val apps = installed.value ?: return
        prefs.updateGridOrder { current, hidden ->
            val visibleOrder = AppCatalog.grid(apps.filter { it.packageName !in hidden }, current).map { it.packageName }
            withHiddenKept(apps, current, hidden, AppCatalog.move(visibleOrder, packageName, delta))
        }
    }

    suspend fun setGridOrder(order: List<String>) {
        val apps = installed.value ?: return prefs.setGridOrder(order)
        prefs.updateGridOrder { current, hidden -> withHiddenKept(apps, current, hidden, order) }
    }

    private fun withHiddenKept(apps: List<TvApp>, current: List<String>, hidden: Set<String>, visibleOrder: List<String>): List<String> {
        if (hidden.isEmpty()) return visibleOrder
        val oldFull = AppCatalog.grid(apps, current).map { it.packageName }
        val remaining = visibleOrder.toMutableList()
        return oldFull.map { pkg -> if (pkg in hidden) pkg else remaining.removeFirstOrNull() }
            .filterNotNull() + remaining
    }

    suspend fun hideApp(packageName: String) {
        prefs.hideApps(packageName)
    }

    suspend fun toggleHidden(packageName: String) {
        prefs.toggleHidden(packageName)
    }

    suspend fun unhideApps(packages: Collection<String>) {
        prefs.unhideApps(*packages.toTypedArray())
    }

    suspend fun toggleSource(packageName: String) {
        prefs.updateDisabledSources { disabled ->
            if (packageName in disabled) disabled - packageName else disabled + packageName
        }
    }
}
