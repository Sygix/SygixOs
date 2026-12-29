/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.sygixos.AppGraph
import fr.sygix.sygixos.R
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.data.Catalog
import fr.sygix.sygixos.data.inAppLanguage
import fr.sygix.sygixos.data.inAppLocale
import fr.sygix.sygixos.domain.AppSearch
import fr.sygix.sygixos.domain.GridPlace
import fr.sygix.sygixos.domain.HiddenPaneLayout
import fr.sygix.sygixos.domain.SettingsOrdering
import fr.sygix.sygixos.domain.alphabetical
import fr.sygix.sygixos.domain.attempt
import fr.sygix.sygixos.model.TvApp
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class AppsGroup { HIDDEN, GRID }

sealed interface AppsEntry {
    val key: String
    val focusable: Boolean get() = true

    data object Search : AppsEntry {
        override val key = "search"
    }

    data object Add : AppsEntry {
        override val key = "add"
    }

    data class Title(val group: AppsGroup) : AppsEntry {
        override val key get() = "title:$group"
        override val focusable get() = false
    }

    data object UnhideAll : AppsEntry {
        override val key = "unhide-all"
    }

    data class App(val app: TvApp, val inGrid: Boolean) : AppsEntry {
        override val key get() = "app:${app.packageName}"
    }

    data class More(val count: Int) : AppsEntry {
        override val key get() = "more"
    }

    data object NoResult : AppsEntry {
        override val key = "no-result"
        override val focusable get() = false
    }
}

data class AppsState(
    val hidden: List<AppsEntry.App> = emptyList(),
    val grid: List<AppsEntry.App> = emptyList(),
    val searchable: Boolean = false,
    val addable: Boolean = false,
    val unhideAll: Boolean = false,
    val expanded: Boolean = false,
    val noApp: Boolean = false,
    val dock: List<TvApp> = emptyList(),
) {
    val available: Boolean get() = searchable || addable || hidden.isNotEmpty() || grid.isNotEmpty()

    fun line(packageName: String): AppsEntry.App? = (hidden + grid).firstOrNull { it.app.packageName == packageName }

    fun entries(query: String): List<AppsEntry> = buildList {
        if (searchable) add(AppsEntry.Search)
        if (addable) add(AppsEntry.Add)
        val top = size
        if (query.isBlank()) {
            addGroup(AppsGroup.HIDDEN, listOfNotNull(AppsEntry.UnhideAll.takeIf { unhideAll }), hidden, HiddenPaneLayout.shown(hidden.size, expanded))
            addGroup(AppsGroup.GRID, emptyList(), grid)
        } else {
            val search = AppSearch(query)
            addGroup(AppsGroup.HIDDEN, emptyList(), hidden.filter { search.matches(it.app.label) })
            addGroup(AppsGroup.GRID, emptyList(), grid.filter { search.matches(it.app.label) })
            if (size == top) add(AppsEntry.NoResult)
        }
    }

    private fun MutableList<AppsEntry>.addGroup(group: AppsGroup, controls: List<AppsEntry>, apps: List<AppsEntry.App>, shown: Int = apps.size) {
        if (apps.isEmpty()) return
        add(AppsEntry.Title(group))
        addAll(controls)
        addAll(apps.take(shown))
        if (shown < apps.size) add(AppsEntry.More(apps.size - shown))
    }
}

class AppsActions(
    val onEnter: () -> Unit = {},
    val onSwitch: (String) -> Unit = {},
    val onUnhideAll: () -> Unit = {},
    val onExpand: () -> Unit = {},
    val onTogglePin: (String) -> Unit = {},
)

class AppsViewModel(
    private val apps: AppCatalogRepository,
    private val language: () -> Locale,
    private val onNotSaved: () -> Unit,
) : ViewModel() {
    private var library: Library? = null
    private var visit: Visit? = null
    private var places = mutableMapOf<String, GridPlace>()
    private val saving = Mutex()
    private val shown = MutableStateFlow(AppsState())
    val state: StateFlow<AppsState> = shown.asStateFlow()

    val actions = AppsActions(
        onEnter = ::enter,
        onSwitch = ::switch,
        onUnhideAll = ::unhideAll,
        onExpand = ::expand,
        onTogglePin = { packageName -> save { apps.togglePin(packageName) } },
    )

    init {
        viewModelScope.launch {
            combine(apps.catalog, apps.hiddenWithDates, ::Library).collect { read ->
                library = read
                val current = visit
                if (current == null) enter() else show(read, current.with(read))
            }
        }
    }

    private fun enter() {
        val library = library ?: return
        places = mutableMapOf()
        show(library, Visit(library, alphabetical(language())))
    }

    private fun expand() {
        show(library ?: return, visit?.copy(expanded = true) ?: return)
    }

    private fun show(library: Library, visit: Visit) {
        this.visit = visit
        shown.value = AppsState(
            hidden = visit.hidden.mapNotNull(library.lines::get),
            grid = visit.grid.mapNotNull(library.lines::get),
            searchable = visit.searchable && library.lines.isNotEmpty(),
            addable = visit.addable,
            unhideAll = visit.hidden.size > 1,
            expanded = visit.expanded,
            noApp = library.lines.isEmpty(),
            dock = library.catalog.dock,
        )
    }

    private fun switch(packageName: String) = save { places ->
        val place = places[packageName]
        when {
            apps.catalog.first().grid.any { it.packageName == packageName } -> places[packageName] = apps.removeFromGrid(packageName)
            place != null -> apps.restoreToGrid(packageName, place)
            else -> apps.addToGrid(packageName)
        }
    }

    private fun unhideAll() {
        val hidden = shown.value.hidden.map { it.app.packageName }
        save { apps.unhideApps(hidden) }
    }

    private fun save(change: suspend (MutableMap<String, GridPlace>) -> Unit) {
        val places = places
        viewModelScope.launch {
            saving.withLock { attempt { change(places) } }.onFailure {
                Log.w("SygixOs", "cause=storage-failed", it)
                onNotSaved()
            }
        }
    }

    private class Library(val catalog: Catalog, val hiddenDates: Map<String, Long?>) {
        val lines: Map<String, AppsEntry.App> =
            (catalog.grid.map { AppsEntry.App(it, inGrid = true) } + catalog.addable.map { AppsEntry.App(it, inGrid = false) })
                .associateBy { it.app.packageName }
    }

    private data class Visit(
        val names: Comparator<String>,
        val hidden: List<String>,
        val grid: List<String>,
        val searchable: Boolean,
        val addable: Boolean,
        val expanded: Boolean = false,
    ) {
        constructor(library: Library, names: Comparator<String>) : this(
            names = names,
            hidden = SettingsOrdering.hidden(library.catalog.addable.filter { it.forTv }, library.hiddenDates, names).map { it.packageName },
            grid = library.catalog.grid.sortedWith(compareBy(names) { it.label }).map { it.packageName },
            searchable = library.catalog.run { grid.size + addable.count { it.forTv } } >= AppSearch.MIN_APPS,
            addable = library.catalog.addable.isNotEmpty(),
        )

        fun with(library: Library): Visit {
            val known = (hidden + grid).toSet()
            val arrived = library.catalog.grid.filter { it.packageName !in known }
            return copy(
                grid = arrived.fold(grid) { listed, app -> listed.insert(app, library.lines) },
                addable = addable && library.catalog.addable.isNotEmpty(),
            )
        }

        private fun List<String>.insert(app: TvApp, lines: Map<String, AppsEntry.App>): List<String> {
            val next = indexOfFirst { listed -> lines[listed]?.let { names.compare(it.app.label, app.label) > 0 } == true }
            val index = if (next < 0) size else next
            return take(index) + app.packageName + drop(index)
        }
    }
}

fun appsViewModel(graph: AppGraph) = AppsViewModel(
    apps = graph.appCatalogRepository,
    language = graph.context::inAppLocale,
    onNotSaved = { showChoiceNotSaved(graph.context) },
)

internal fun showChoiceNotSaved(context: Context) =
    Toast.makeText(context, context.inAppLanguage().getString(R.string.remote_error_write), Toast.LENGTH_SHORT).show()
