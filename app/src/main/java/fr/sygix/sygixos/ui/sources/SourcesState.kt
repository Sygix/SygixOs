/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import fr.sygix.sygixos.data.TvSourcesState
import fr.sygix.sygixos.domain.FocusFallback
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.domain.TvSource

sealed interface SourceEntry {
    val key: String
    val action: RemoteAction

    data object LiveTv : SourceEntry {
        override val key get() = "live"
        override val action get() = RemoteAction.UseTv(TvFunction.LIVE_TV)
    }

    data class Input(val source: TvSource) : SourceEntry {
        override val key get() = source.portId
        override val action get() = RemoteAction.OpenInput(source.id)
    }
}

sealed interface SourcesState {
    data object Loading : SourcesState
    data object Failed : SourcesState
    data object Empty : SourcesState
    data object Opened : SourcesState
    data class Listed(
        val entries: List<SourceEntry>,
        val focused: String,
        val refocus: Int = 0,
        val refused: Boolean = false,
    ) : SourcesState
}

internal fun SourcesState.after(read: TvSourcesState): SourcesState = when {
    this == SourcesState.Opened -> this
    read is TvSourcesState.Ready -> list(read)
    read == TvSourcesState.Failed -> SourcesState.Failed
    else -> SourcesState.Loading
}

private fun SourcesState.list(read: TvSourcesState.Ready): SourcesState {
    val entries = listOfNotNull(SourceEntry.LiveTv.takeIf { read.liveTv }) + read.sources.map(SourceEntry::Input)
    val previous = this as? SourcesState.Listed
    val position = previous?.run { this.entries.indexOfFirst { it.key == focused } } ?: 0
    val focused = FocusFallback.entry(entries.map { it.key }, previous?.focused, position) ?: return SourcesState.Empty
    if (previous == null) return SourcesState.Listed(entries, focused)
    return previous.copy(entries = entries, focused = focused, refocus = if (focused == previous.focused) previous.refocus else previous.refocus + 1)
}
