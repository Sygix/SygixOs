/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.data.TvSourcesState
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.domain.TvInput
import fr.sygix.sygixos.domain.tvSources
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SourcesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val hdmi1 = TvInput("tv/.Hdmi/HW1", hdmi = true, name = "HDMI 1")
    private val hdmi2 = TvInput("tv/.Hdmi/HW2", hdmi = true, name = "HDMI 2")
    private val hdmi3 = TvInput("tv/.Hdmi/HW3", hdmi = true, name = "HDMI 3")
    private val console = TvInput("tv/.Hdmi/HDMI200008", hdmi = true, portId = hdmi1.id, name = "Console")
    private val read = MutableStateFlow<TvSourcesState>(TvSourcesState.Loading)
    private val tried = mutableListOf<RemoteAction>()
    private var answer = CompletableDeferred<Boolean>()

    private fun viewModel() = main.track(SourcesViewModel(read) { tried += it; answer.await() })

    private fun show(vararg inputs: TvInput, liveTv: Boolean = false) {
        read.value = TvSourcesState.Ready(liveTv, tvSources(inputs.toList()))
    }

    private val SourcesViewModel.list get() = state.value as SourcesState.Listed

    private fun SourcesViewModel.focus(key: String) = onFocused(list.entries.single { it.key == key })

    @Test
    fun `the panel follows the reading, live TV first`() {
        val viewModel = viewModel()
        assertEquals(SourcesState.Loading, viewModel.state.value)
        read.value = TvSourcesState.Failed
        assertEquals(SourcesState.Failed, viewModel.state.value)
        show(hdmi2, hdmi1, liveTv = true)
        assertEquals(listOf("live", hdmi1.id, hdmi2.id), viewModel.list.entries.map { it.key })
        assertEquals("live", viewModel.list.focused)
        show()
        assertEquals(SourcesState.Empty, viewModel.state.value)
        show(liveTv = true)
        assertEquals(listOf<SourceEntry>(SourceEntry.LiveTv), viewModel.list.entries)
    }

    @Test
    fun `only the loss of the focused source asks for the focus of the closest one`() {
        val viewModel = viewModel()
        show(hdmi1, hdmi3, liveTv = true)
        viewModel.focus(hdmi3.id)
        show(hdmi1, console, hdmi2, hdmi3)
        assertEquals(hdmi3.id to 0, viewModel.list.run { focused to refocus })
        viewModel.focus(hdmi1.id)
        show(hdmi2, hdmi3)
        assertEquals(hdmi2.id to 1, viewModel.list.run { focused to refocus })
        viewModel.focus(hdmi3.id)
        show(hdmi2)
        assertEquals(hdmi2.id to 2, viewModel.list.run { focused to refocus })
    }

    @Test
    fun `a source opens once and the panel is done when the TV accepts`() {
        val viewModel = viewModel()
        show(hdmi1, console, liveTv = true)
        viewModel.open(viewModel.list.entries.last())
        viewModel.open(viewModel.list.entries.first())
        assertEquals(listOf<RemoteAction>(RemoteAction.OpenInput(console.id)), tried)
        answer.complete(true)
        assertEquals(SourcesState.Opened, viewModel.state.value)
        show(hdmi1)
        assertEquals(SourcesState.Opened, viewModel.state.value)
    }

    @Test
    fun `a refusal stays beside the list until the TV accepts another source`() {
        val viewModel = viewModel()
        show(hdmi1, liveTv = true)
        viewModel.focus(hdmi1.id)
        viewModel.open(viewModel.list.entries.last())
        assertEquals(false, viewModel.list.refused)
        answer.complete(false)
        assertEquals(hdmi1.id to true, viewModel.list.run { focused to refused })
        show(hdmi1, hdmi2, liveTv = true)
        assertEquals(hdmi1.id to true, viewModel.list.run { focused to refused })
        answer = CompletableDeferred(true)
        viewModel.open(SourceEntry.LiveTv)
        assertEquals(RemoteAction.UseTv(TvFunction.LIVE_TV), tried.last())
        assertEquals(SourcesState.Opened, viewModel.state.value)
    }
}
