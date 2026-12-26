/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.core.designsystem.SearchField
import fr.sygix.sygixos.core.designsystem.SearchNoResult
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.TextStyles

@Composable
internal fun AppsContent(
    state: AppsState,
    actions: AppsActions,
    pane: SettingsPaneState,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = pane.listState
    val query = pane.search.text
    val entries = remember(state, query) { state.entries(query) }
    val order = remember(entries) { entries.filter { it.focusable }.map { it.key } }
    val targets = remember { FocusTargets() }
    val focus = remember { PaneFocus() }
    val held = remember(entries) { focus.focused }
    val refocus = remember(entries) {
        if (entries.lastOrNull() == AppsEntry.NoResult && held != null && held !in order) focus.ask(AppsEntry.Search.key)
        focus.follow(order, visit = 0)
    }
    DisposableEffect(entries) {
        list.keepInPlace(held, entries.indexOfFirst { it.key == held })
        onDispose { }
    }
    targets.Follow(refocus, list, pane.focusEnabled) { target -> entries.indexOfFirst { it.key == target } }
    SettingsPaneScaffold("apps-pane", { AppsHeader(state.noApp) }, list, modifier) {
        itemsIndexed(entries, key = { _, entry -> entry.key }, contentType = { _, entry -> entry::class }) { index, entry ->
            Column(Modifier.lineOf(targets, entry.key)) {
                AppsEntryLine(
                    entry = entry,
                    search = pane.search,
                    actions = actions,
                    onAdd = onAdd,
                    enabled = pane.focusEnabled,
                    focusRequester = targets.bind(entry.key, pane.contentFocus.takeIf { entry.key == order.firstOrNull() }),
                    onFocused = { if (it) focus.onFocused(entry.key) },
                )
                val next = entries.getOrNull(index + 1)
                if (entry !is AppsEntry.Title && next != null && next !is AppsEntry.Title) Spacer(Modifier.height(RowSpacing))
            }
        }
    }
}

private fun LazyListState.keepInPlace(key: String?, position: Int) {
    val line = layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
    val index = position + HeaderItems
    if (position >= 0 && index != line.index) requestScrollToItem(index, -line.offset)
}

@Composable
private fun AppsHeader(noApp: Boolean) {
    SettingsHeader(R.string.settings_category_apps, R.string.apps_description)
    if (noApp) Text(stringResource(R.string.no_tv_apps), style = TextStyles.Row, color = SygixColors.OnDarkSecondary, modifier = Modifier.testTag("apps-empty"))
}

@Composable
private fun AppsEntryLine(
    entry: AppsEntry,
    search: SearchState,
    actions: AppsActions,
    onAdd: () -> Unit,
    enabled: Boolean,
    focusRequester: FocusRequester,
    onFocused: (Boolean) -> Unit,
) {
    when (entry) {
        AppsEntry.Search -> SearchField(search, stringResource(R.string.search_apps), Modifier.focusRequester(focusRequester).focusProperties { canFocus = enabled }, onFocused)
        AppsEntry.Add -> SettingsEntryButton(stringResource(R.string.add_app_title), enabled, focusRequester, onAdd, onFocused, Modifier.testTag("apps-add"))
        is AppsEntry.Title -> when (entry.group) {
            AppsGroup.HIDDEN -> SettingsGroupTitle(stringResource(R.string.apps_hidden), "apps-group-hidden")
            AppsGroup.GRID -> SettingsGroupTitle(stringResource(R.string.apps_in_grid), "apps-group-grid")
        }
        AppsEntry.UnhideAll ->
            SettingsEntryButton(stringResource(R.string.apps_unhide_all), enabled, focusRequester, actions.onUnhideAll, onFocused, Modifier.testTag("apps-unhide-all"))
        is AppsEntry.App -> AppLine(entry, enabled, focusRequester, onFocused, onSwitch = { actions.onSwitch(entry.app.packageName) })
        is AppsEntry.More -> ShowMoreRow(entry.count, "apps-show-more", enabled, focusRequester, { onFocused(true) }, actions.onExpand)
        AppsEntry.NoResult -> SearchNoResult(stringResource(R.string.search_apps_none, search.text))
    }
}

@Composable
internal fun AppLine(line: AppsEntry.App, enabled: Boolean, focusRequester: FocusRequester, onFocused: (Boolean) -> Unit, onSwitch: () -> Unit) {
    val app = line.app
    PreferenceRow(
        label = app.label,
        enabled = enabled,
        onClick = onSwitch,
        modifier = Modifier.testTag("apps-row-${app.packageName}").switchSemantics(line.inGrid, onSwitch),
        focusRequester = focusRequester,
        detail = if (app.forTv) null else stringResource(R.string.add_app_not_for_tv),
        onFocused = onFocused,
        leading = { AppThumbnail(app); Spacer(Modifier.width(RowGap)) },
    ) {
        AppleSwitch(checked = line.inGrid, tag = "apps-switch-${app.packageName}")
    }
}
