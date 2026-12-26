/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.apps

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.sygixos.data.Catalog
import fr.sygix.sygixos.domain.attempt
import fr.sygix.sygixos.model.TvApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddAppsState(
    val open: Boolean = false,
    val chosen: List<String> = emptyList(),
    val failed: Boolean = false,
) {
    fun adding(catalog: Catalog): Boolean = chosen.isNotEmpty() && catalog.addable.holds(chosen.last())

    fun toFocus(catalog: Catalog): String? =
        if (open || adding(catalog)) null else chosen.lastOrNull { catalog.grid.holds(it) }

    private fun List<TvApp>.holds(packageName: String) = any { it.packageName == packageName }
}

class AddAppsActions(
    val onOpen: () -> Unit = {},
    val onAdd: (String) -> Unit = {},
    val onClose: () -> Unit = {},
    val onReset: () -> Unit = {},
)

class AddAppsViewModel(private val addToGrid: suspend (String) -> Unit) : ViewModel() {
    private val mutableState = MutableStateFlow(AddAppsState())
    val state: StateFlow<AddAppsState> = mutableState.asStateFlow()

    val actions = AddAppsActions(
        onOpen = { mutableState.value = AddAppsState(open = true) },
        onAdd = ::add,
        onClose = { mutableState.update { it.copy(open = false) } },
        onReset = { mutableState.value = AddAppsState() },
    )

    private fun add(packageName: String) {
        mutableState.update { it.copy(chosen = it.chosen + packageName) }
        viewModelScope.launch {
            val saved = attempt { addToGrid(packageName) }.onFailure { Log.w("SygixOs", "cause=storage-failed", it) }
            mutableState.update { it.copy(chosen = if (saved.isFailure) it.chosen - packageName else it.chosen, failed = saved.isFailure) }
        }
    }
}
