/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.annotation.StringRes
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.core.designsystem.InitialFocus
import fr.sygix.sygixos.core.designsystem.SygixColors

private const val HeaderItems = 1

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

@Composable
internal fun SettingsPaneScaffold(
    tag: String,
    header: @Composable () -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    rows: LazyListScope.() -> Unit,
) {
    LazyColumn(modifier.testTag(tag).fillMaxSize(), listState) {
        item(key = "header") { header() }
        rows()
    }
}

@Composable
internal fun SettingsHeader(@StringRes title: Int, @StringRes description: Int) {
    Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, color = SygixColors.OnDark)
    Spacer(Modifier.height(12.dp))
    Text(stringResource(description), style = MaterialTheme.typography.bodyMedium, color = SygixColors.OnDarkSecondary)
    Spacer(Modifier.height(Dimens.SettingsHeaderGap))
}

internal suspend fun FocusTargets.revealRow(list: LazyListState, key: String, position: Int): Boolean =
    position >= 0 && reveal(key) {
        val index = position + HeaderItems
        if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) list.scrollToItem(index)
    }
