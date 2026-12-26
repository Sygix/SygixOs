/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.sygixos.AppGraph
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.domain.HiddenGroup
import fr.sygix.sygixos.domain.HiddenPaneLayout
import fr.sygix.sygixos.domain.SettingsOrdering
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.model.TvApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HiddenRow(val app: TvApp, val hidden: Boolean, val hiddenAt: Long?)

data class HiddenContentRow(
    val key: UpNextContentKey,
    val title: String,
    val apps: List<String>,
    val imageUrl: String?,
    val removedAt: Long,
    val sourcePackage: String? = null,
)

sealed interface HiddenEntry {
    val key: String

    data object UnhideAll : HiddenEntry {
        override val key: String = "unhide-all"
    }

    data class App(val row: HiddenRow) : HiddenEntry {
        override val key: String get() = "app:${row.app.packageName}"
    }

    data class More(val group: HiddenGroup, val count: Int) : HiddenEntry {
        override val key: String get() = "more:${group.name}"
    }

    data object ContentsTitle : HiddenEntry {
        override val key: String = "contents-title"
    }

    data class Content(val row: HiddenContentRow) : HiddenEntry {
        override val key: String get() = "content:${row.key.serialized}"
    }
}

internal fun buildHiddenEntries(apps: List<HiddenRow>, contents: List<HiddenContentRow>, expanded: Set<HiddenGroup>): List<HiddenEntry> = buildList {
    if (apps.isNotEmpty()) {
        val open = HiddenGroup.APPS in expanded
        add(HiddenEntry.UnhideAll)
        apps.take(HiddenPaneLayout.shown(apps.size, open)).forEach { add(HiddenEntry.App(it)) }
        HiddenPaneLayout.more(apps.size, open).takeIf { it > 0 }?.let { add(HiddenEntry.More(HiddenGroup.APPS, it)) }
    }
    if (contents.isNotEmpty()) {
        val open = HiddenGroup.UPNEXT in expanded
        add(HiddenEntry.ContentsTitle)
        contents.take(HiddenPaneLayout.shown(contents.size, open)).forEach { add(HiddenEntry.Content(it)) }
        HiddenPaneLayout.more(contents.size, open).takeIf { it > 0 }?.let { add(HiddenEntry.More(HiddenGroup.UPNEXT, it)) }
    }
}

data class HiddenRefocus(val key: String, val request: Long)

data class HiddenAppsState(
    val rows: List<HiddenRow> = emptyList(),
    val contents: List<HiddenContentRow> = emptyList(),
    val expanded: Set<HiddenGroup> = emptySet(),
    val refocus: HiddenRefocus? = null,
) {
    val entries: List<HiddenEntry> by lazy { buildHiddenEntries(rows, contents, expanded) }

    val focusOrder: List<String> by lazy { entries.filter { it != HiddenEntry.ContentsTitle }.map { it.key } }

    val initialFocus: String? by lazy { entries.firstOrNull { it is HiddenEntry.App || it is HiddenEntry.Content }?.key }
}

class HiddenAppsActions(
    val onEnter: () -> Unit = {},
    val onToggle: (String) -> Unit = {},
    val onUnhideAll: () -> Unit = {},
    val onRestore: (UpNextContentKey) -> Unit = {},
    val onExpand: (HiddenGroup) -> Unit = {},
    val onFocused: (String) -> Unit = {},
)

class HiddenAppsViewModel(
    private val apps: AppCatalogRepository,
    private val pm: PackageManager,
    io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val library: StateFlow<Library?> = combine(apps.allApps, apps.hiddenWithDates) { installed, dates ->
        Library(installed.distinctBy { it.packageName }, dates)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val order = MutableStateFlow<List<String>?>(null)
    private val expanded = MutableStateFlow<Set<HiddenGroup>>(emptySet())
    private val visit = MutableStateFlow(0L)

    private var focused: String? = null
    private var focusedIndex = 0
    private var shownOrder: List<String>? = null
    private var shownVisit = -1L
    private var refocus: HiddenRefocus? = null
    private var refocusRequests = 0L

    private val rows: Flow<List<HiddenRow>> = combine(library, order) { current, order ->
        val byPackage = current?.apps.orEmpty().associateBy { it.packageName }
        val dates = current?.hiddenDates.orEmpty()
        order.orEmpty().mapNotNull { pkg ->
            byPackage[pkg]?.let { HiddenRow(app = it, hidden = pkg in dates, hiddenAt = dates[pkg]) }
        }
    }

    private val contents: Flow<List<HiddenContentRow>> = combine(apps.upNextRemoved.catch { emit(emptyList()) }, library) { removed, current ->
        val labels = current?.apps.orEmpty().associate { it.packageName to it.label }
        removed.sortedByDescending { it.removedAt }.map { content ->
            HiddenContentRow(
                key = content.key,
                title = content.title,
                apps = content.packages.mapNotNull { labels[it] ?: labelOf(it) },
                imageUrl = content.imageUrl,
                removedAt = content.removedAt,
                sourcePackage = content.packages.firstOrNull(),
            )
        }
    }.flowOn(io)

    val state: StateFlow<HiddenAppsState> = combine(rows, contents, expanded, visit) { rows, contents, expanded, visit ->
        withRefocus(HiddenAppsState(rows, contents, expanded), visit)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HiddenAppsState())

    val actions = HiddenAppsActions(
        onEnter = ::enter,
        onToggle = ::toggle,
        onUnhideAll = ::unhideAll,
        onRestore = ::restore,
        onExpand = ::expand,
        onFocused = ::onFocused,
    )

    init {
        viewModelScope.launch {
            val loaded = library.filterNotNull().first()
            order.update { it ?: snapshot(loaded) }
        }
    }

    fun enter() {
        expanded.value = emptySet()
        refreshRows()
        focused = null
        focusedIndex = 0
        visit.update { it + 1 }
    }

    fun refreshRows() {
        order.value = library.value?.let(::snapshot)
    }

    fun onFocused(key: String) {
        focused = key
        focusedIndex = shownOrder.orEmpty().indexOf(key).coerceAtLeast(0)
    }

    fun expand(group: HiddenGroup) {
        expanded.update { it + group }
    }

    fun toggle(packageName: String) {
        viewModelScope.launch { apps.toggleHidden(packageName) }
    }

    fun unhideAll() {
        val listed = order.value.orEmpty()
        viewModelScope.launch { apps.unhideApps(listed) }
    }

    fun restore(key: UpNextContentKey) {
        viewModelScope.launch { apps.restoreUpNext(key) }
    }

    private fun labelOf(packageName: String): String? =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString() }.getOrNull()

    private fun snapshot(library: Library): List<String> =
        SettingsOrdering.hidden(library.apps.filter { it.packageName in library.hiddenDates }, library.hiddenDates)
            .map { it.packageName }

    private fun withRefocus(state: HiddenAppsState, visit: Long): HiddenAppsState {
        val order = state.focusOrder
        if (visit != shownVisit) {
            shownVisit = visit
            refocus = null
        } else if (order != shownOrder) {
            refocus = HiddenPaneLayout.refocus(order, focused, focusedIndex)?.let { HiddenRefocus(it, ++refocusRequests) }
        }
        shownOrder = order
        return state.copy(refocus = refocus)
    }

    private data class Library(val apps: List<TvApp>, val hiddenDates: Map<String, Long?>)
}

fun hiddenAppsViewModel(graph: AppGraph) = HiddenAppsViewModel(graph.appCatalogRepository, graph.context.packageManager)
