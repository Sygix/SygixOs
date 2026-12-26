/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.sygixos.AppGraph
import fr.sygix.sygixos.data.TvSourcesState
import fr.sygix.sygixos.domain.RemoteAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SourcesViewModel(
    private val sources: Flow<TvSourcesState>,
    private val tryRun: suspend (RemoteAction) -> Boolean,
) : ViewModel() {
    private val mutableState = MutableStateFlow<SourcesState>(SourcesState.Loading)
    val state: StateFlow<SourcesState> = mutableState.asStateFlow()
    private var reading: Job? = null
    private var opening: Job? = null

    init {
        read()
    }

    fun read() {
        reading?.cancel()
        reading = viewModelScope.launch {
            sources.collect { read -> mutableState.update { it.after(read) } }
        }
    }

    fun onFocused(entry: SourceEntry) = updateList { it.copy(focused = entry.key) }

    fun open(entry: SourceEntry) {
        if (opening?.isActive == true) return
        opening = viewModelScope.launch {
            if (tryRun(entry.action)) mutableState.value = SourcesState.Opened else updateList { it.copy(refused = true) }
        }
    }

    private fun updateList(change: (SourcesState.Listed) -> SourcesState) =
        mutableState.update { if (it is SourcesState.Listed) change(it) else it }
}

fun sourcesViewModel(graph: AppGraph) = SourcesViewModel(graph.tvSources.state, graph.remoteActions::tryRun)
