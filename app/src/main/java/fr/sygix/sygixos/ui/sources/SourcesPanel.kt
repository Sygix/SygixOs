/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.core.designsystem.FocusText
import fr.sygix.sygixos.core.designsystem.InitialFocus
import fr.sygix.sygixos.core.designsystem.MenuPanel
import fr.sygix.sygixos.core.designsystem.PanelButton
import fr.sygix.sygixos.core.designsystem.PanelFooter
import fr.sygix.sygixos.core.designsystem.PanelHeader
import fr.sygix.sygixos.core.designsystem.PanelMessage
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.focusEdges
import fr.sygix.sygixos.core.designsystem.focusPill
import fr.sygix.sygixos.core.designsystem.panelKeys
import fr.sygix.sygixos.core.designsystem.rememberPillPaint
import fr.sygix.sygixos.core.designsystem.requestAfterFrames
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.core.designsystem.tvFocusable
import fr.sygix.sygixos.data.label
import fr.sygix.sygixos.data.port

class SourcesActions(
    val onFocused: (SourceEntry) -> Unit = {},
    val onOpen: (SourceEntry) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onClose: () -> Unit = {},
)

@Composable
internal fun SourcesPanel(state: SourcesState, actions: SourcesActions) {
    if (state == SourcesState.Opened) {
        LaunchedEffect(Unit) { actions.onClose() }
        return
    }
    MenuPanel(Modifier.testTag(Tag).panelKeys(actions.onClose), PanelWidth, Dimens.OnboardingCorner) {
        when (state) {
            is SourcesState.Listed -> SourceList(state, actions)
            SourcesState.Failed -> ReadFailure(actions)
            SourcesState.Empty -> NoSource(actions.onClose)
            else -> Reading()
        }
    }
}

@Composable
private fun SourceList(state: SourcesState.Listed, actions: SourcesActions) {
    val list = rememberLazyListState()
    val targets = remember { FocusTargets() }
    LaunchedEffect(state.refocus) {
        val position = state.entries.indexOfFirst { it.key == state.focused }
        if (list.layoutInfo.visibleItemsInfo.none { it.index == position }) list.scrollToItem(position)
        requestAfterFrames { targets.focus(state.focused) }
    }
    PanelHeader(Tag, stringResource(R.string.tv_function_sources))
    if (state.refused) PanelMessage(stringResource(R.string.source_refused), stringResource(R.string.source_refused_detail), "source-error", error = true)
    LazyColumn(Modifier.heightIn(max = ListHeight).focusGroup(), list, verticalArrangement = Arrangement.spacedBy(Dimens.DropdownOptionGap)) {
        itemsIndexed(state.entries, key = { _, entry -> entry.key }) { index, entry ->
            SourceRow(
                entry = entry,
                requester = targets.bind(entry.key),
                onFocused = { actions.onFocused(entry) },
                onClick = { actions.onOpen(entry) },
                modifier = Modifier.testTag("source-input-${index + 1}").focusEdges(index == 0, index == state.entries.lastIndex),
            )
        }
    }
    PanelFooter(Tag, stringResource(R.string.setup_hint_close))
}

@Composable
private fun SourceRow(entry: SourceEntry, requester: FocusRequester, onFocused: () -> Unit, onClick: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val colors = rememberPillPaint(focused)
    Row(
        modifier
            .fillMaxWidth()
            .tvFocusable(focusRequester = requester, onFocused = { focused = it; if (it) onFocused() })
            .tvClickable(onClick = onClick)
            .focusPill(colors, RoundedCornerShape(Dimens.PillCorner))
            .height(Dimens.MenuActionHeight)
            .padding(horizontal = Dimens.MenuPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PortGap),
    ) {
        FocusText(
            when (entry) {
                SourceEntry.LiveTv -> stringResource(R.string.tv_function_live_tv)
                is SourceEntry.Input -> entry.source.label(LocalResources.current)
            },
            style = if (colors.emphasized) TextStyles.RowFocused else TextStyles.Row,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        (entry as? SourceEntry.Input)?.source?.port(LocalResources.current)?.let {
            FocusText(it, style = TextStyles.RowState, color = colors.tertiary, maxLines = 1)
        }
    }
}

@Composable
private fun Reading() {
    val requester = remember { FocusRequester() }
    InitialFocus(requester)
    PanelHeader(
        Tag,
        stringResource(R.string.tv_function_sources),
        stringResource(R.string.source_loading),
        Modifier.testTag("source-loading").tvFocusable(focusRequester = requester).focusable(),
    )
    PanelFooter(Tag, stringResource(R.string.setup_hint_close))
}

@Composable
private fun NoSource(onClose: () -> Unit) {
    val requester = remember { FocusRequester() }
    InitialFocus(requester)
    PanelHeader(Tag, stringResource(R.string.source_empty), stringResource(R.string.source_empty_detail), Modifier.testTag("source-empty"))
    PanelFooter(Tag, stringResource(R.string.setup_hint_close)) {
        PanelButton(stringResource(R.string.setup_close), "source-close", requester, onClick = onClose)
    }
}

@Composable
private fun ReadFailure(actions: SourcesActions) {
    val close = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    InitialFocus(retry)
    PanelHeader(Tag, stringResource(R.string.tv_function_sources), stringResource(R.string.source_read_error))
    PanelFooter(Tag, stringResource(R.string.setup_hint_close)) {
        PanelButton(stringResource(R.string.setup_close), "source-close", close, onClick = actions.onClose)
        PanelButton(stringResource(R.string.setup_retry), "source-retry", retry, onClick = actions.onRetry)
    }
}

private const val Tag = "source-panel"
private val PanelWidth = 500.dp
private val ListHeight = 318.dp
private val PortGap = 12.dp
