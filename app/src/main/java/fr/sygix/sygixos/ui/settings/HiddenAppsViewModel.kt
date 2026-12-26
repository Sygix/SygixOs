/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.sygixos.AppGraph
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.domain.HiddenPaneLayout
import fr.sygix.sygixos.domain.SettingsOrdering
import fr.sygix.sygixos.model.TvApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HiddenRow(val app: TvApp, val hidden: Boolean, val hiddenAt: Long?)

sealed interface HiddenEntry {
    val key: String

    data object UnhideAll : HiddenEntry {
        override val key: String = "unhide-all"
    }

    data class App(val row: HiddenRow) : HiddenEntry {
        override val key: String get() = "app:${row.app.packageName}"
    }

    data class More(val count: Int) : HiddenEntry {
        override val key: String get() = "more"
    }
}

internal fun buildHiddenEntries(apps: List<HiddenRow>, expanded: Boolean): List<HiddenEntry> = buildList {
    if (apps.isEmpty()) return@buildList
    add(HiddenEntry.UnhideAll)
    apps.take(HiddenPaneLayout.shown(apps.size, expanded)).forEach { add(HiddenEntry.App(it)) }
    HiddenPaneLayout.more(apps.size, expanded).takeIf { it > 0 }?.let { add(HiddenEntry.More(it)) }
}

data class HiddenAppsState(
    val rows: List<HiddenRow> = emptyList(),
    val expanded: Boolean = false,
    val refocus: PaneRefocus? = null,
) {
    val entries: List<HiddenEntry> by lazy { buildHiddenEntries(rows, expanded) }

    val focusOrder: List<String> by lazy { entries.map { it.key } }

    val initialFocus: String? by lazy { entries.firstOrNull { it is HiddenEntry.App }?.key }
}

class HiddenAppsActions(
    val onEnter: () -> Unit = {},
    val onToggle: (String) -> Unit = {},
    val onUnhideAll: () -> Unit = {},
    val onExpand: () -> Unit = {},
    val onFocused: (String) -> Unit = {},
)

class HiddenAppsViewModel(
    private val apps: AppCatalogRepository,
) : ViewModel() {

    private val library: StateFlow<Library?> = combine(apps.allApps, apps.hiddenWithDates) { installed, dates ->
        Library(installed.distinctBy { it.packageName }, dates)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val order = MutableStateFlow<List<String>?>(null)
    private val expanded = MutableStateFlow(false)
    private val visit = MutableStateFlow(0L)

    private val focus = PaneFocus()

    private val rows: Flow<List<HiddenRow>> = combine(library, order) { current, order ->
        val byPackage = current?.apps.orEmpty().associateBy { it.packageName }
        val dates = current?.hiddenDates.orEmpty()
        order.orEmpty().mapNotNull { pkg ->
            byPackage[pkg]?.let { HiddenRow(app = it, hidden = pkg in dates, hiddenAt = dates[pkg]) }
        }
    }

    val state: StateFlow<HiddenAppsState> = combine(rows, expanded, visit) { rows, expanded, visit ->
        val shown = HiddenAppsState(rows, expanded)
        shown.copy(refocus = focus.follow(shown.focusOrder, visit))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HiddenAppsState())

    val actions = HiddenAppsActions(
        onEnter = ::enter,
        onToggle = ::toggle,
        onUnhideAll = ::unhideAll,
        onExpand = ::expand,
        onFocused = focus::onFocused,
    )

    init {
        viewModelScope.launch {
            val loaded = library.filterNotNull().first()
            order.update { it ?: snapshot(loaded) }
        }
    }

    fun enter() {
        focus.clear()
        expanded.value = false
        refreshRows()
        visit.update { it + 1 }
    }

    fun refreshRows() {
        order.value = library.value?.let(::snapshot)
    }

    fun expand() {
        expanded.value = true
    }

    fun toggle(packageName: String) {
        viewModelScope.launch { apps.toggleHidden(packageName) }
    }

    fun unhideAll() {
        val listed = order.value.orEmpty()
        viewModelScope.launch { apps.unhideApps(listed) }
    }

    private fun snapshot(library: Library): List<String> =
        SettingsOrdering.hidden(library.apps.filter { it.packageName in library.hiddenDates }, library.hiddenDates)
            .map { it.packageName }

    private data class Library(val apps: List<TvApp>, val hiddenDates: Map<String, Long?>)
}

fun hiddenAppsViewModel(graph: AppGraph) = HiddenAppsViewModel(graph.appCatalogRepository)
