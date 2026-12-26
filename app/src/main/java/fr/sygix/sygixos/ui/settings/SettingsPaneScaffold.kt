/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.core.designsystem.InitialFocus
import fr.sygix.sygixos.core.designsystem.SygixColors

internal const val HeaderItems = 1

@Composable
internal fun SettingsPaneScaffold(
    tag: String,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    initialFocus: FocusRequester? = null,
    rows: @Composable ColumnScope.() -> Unit,
) {
    if (initialFocus != null) InitialFocus(initialFocus)
    Column(modifier.fillMaxWidth().testTag(tag)) {
        header()
        rows()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsPaneScaffold(
    tag: String,
    header: @Composable () -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    messages: Int = 0,
    rows: LazyListScope.() -> Unit,
) {
    val system = LocalBringIntoViewSpec.current
    val scroll = remember(listState, messages, system) { if (messages == 0) system else ScrollBelowMessages(listState, messages, system) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides scroll) {
        LazyColumn(modifier.testTag(tag).fillMaxSize(), listState) {
            item(key = "header") { header() }
            rows()
        }
    }
}

private class ScrollBelowMessages(
    private val list: LazyListState,
    private val messages: Int,
    private val system: BringIntoViewSpec,
) : BringIntoViewSpec {
    private var height = 0f

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val visible = list.layoutInfo.visibleItemsInfo
        val message = visible.firstOrNull { it.index == HeaderItems }
        val row = visible.firstOrNull { it.index == HeaderItems + messages }
        if (message != null && row != null) height = (row.offset - message.offset).toFloat()
        return maxOf(system.calculateScrollDistance(offset - height, size, containerSize), offset + size - containerSize)
    }
}

@Composable
internal fun SettingsHeader(@StringRes title: Int, @StringRes description: Int) {
    Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, color = SygixColors.OnDark)
    Spacer(Modifier.height(12.dp))
    Text(stringResource(description), style = MaterialTheme.typography.bodyMedium, color = SygixColors.OnDarkSecondary)
    Spacer(Modifier.height(Dimens.SettingsHeaderGap))
}

@Composable
internal fun FocusTargets.Follow(refocus: PaneRefocus?, list: LazyListState, enabled: Boolean, position: (String) -> Int) {
    val expected = remember(refocus) { expect(refocus?.key) }
    LaunchedEffect(refocus) {
        try {
            if (enabled && refocus != null) revealRow(list, refocus.key, position(refocus.key))
        } finally {
            release(expected)
        }
    }
}

internal fun Modifier.lineOf(focus: FocusTargets, key: String): Modifier = focusProperties { if (!focus.accepts(key)) canFocus = false }

internal suspend fun FocusTargets.revealRow(list: LazyListState, key: String, position: Int): Boolean =
    position >= 0 && reveal(key) {
        val index = position + HeaderItems
        if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) list.scrollToItem(index)
    }
