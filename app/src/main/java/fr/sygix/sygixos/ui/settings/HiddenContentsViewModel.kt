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
import fr.sygix.sygixos.domain.HiddenPaneLayout
import fr.sygix.sygixos.domain.UpNextContentKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HiddenContentRow(
    val key: UpNextContentKey,
    val title: String,
    val apps: List<String>,
    val imageUrl: String?,
    val sourcePackage: String? = null,
) {
    val line: String get() = "content:${key.serialized}"
}

data class HiddenContentsState(
    val rows: List<HiddenContentRow> = emptyList(),
    val expanded: Boolean = false,
    val refocus: PaneRefocus? = null,
) {
    val shown: List<HiddenContentRow> by lazy { rows.take(HiddenPaneLayout.shown(rows.size, expanded)) }

    val more: Int get() = HiddenPaneLayout.more(rows.size, expanded)

    val lines: List<String> by lazy {
        if (rows.isEmpty()) emptyList() else listOf(TITLE) + shown.map { it.line } + listOfNotNull(MORE.takeIf { more > 0 })
    }

    companion object {
        const val TITLE = "contents-title"
        const val MORE = "contents-more"
    }
}

class HiddenContentsActions(
    val onEnter: () -> Unit = {},
    val onRestore: (UpNextContentKey) -> Unit = {},
    val onExpand: () -> Unit = {},
    val onFocused: (String) -> Unit = {},
)

class HiddenContentsViewModel(
    private val apps: AppCatalogRepository,
    private val pm: PackageManager,
    io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val expanded = MutableStateFlow(false)
    private val visit = MutableStateFlow(0L)
    private val focus = PaneFocus()

    private val rows: Flow<List<HiddenContentRow>> = combine(
        apps.upNextRemoved.catch { emit(emptyList()) },
        apps.allApps.onStart { emit(emptyList()) },
    ) { removed, installed ->
        val labels = installed.associate { it.packageName to it.label }
        removed.sortedByDescending { it.removedAt }.map { content ->
            HiddenContentRow(
                key = content.key,
                title = content.title,
                apps = content.packages.mapNotNull { labels[it] ?: labelOf(it) },
                imageUrl = content.imageUrl,
                sourcePackage = content.packages.firstOrNull(),
            )
        }
    }.flowOn(io)

    val state: StateFlow<HiddenContentsState> = combine(rows, expanded, visit) { rows, expanded, visit ->
        val shown = HiddenContentsState(rows, expanded)
        shown.copy(refocus = focus.follow(listOf(VisualMotionLine) + (shown.lines - HiddenContentsState.TITLE), visit))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HiddenContentsState())

    val actions = HiddenContentsActions(
        onEnter = ::enter,
        onRestore = { key -> viewModelScope.launch { apps.restoreUpNext(key) } },
        onExpand = { expanded.value = true },
        onFocused = focus::onFocused,
    )

    private fun enter() {
        focus.clear()
        expanded.value = false
        visit.update { it + 1 }
    }

    private fun labelOf(packageName: String): String? =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString() }.getOrNull()
}

fun hiddenContentsViewModel(graph: AppGraph) = HiddenContentsViewModel(graph.appCatalogRepository, graph.context.packageManager)
