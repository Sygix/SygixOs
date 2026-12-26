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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.core.designsystem.SearchNoResult
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.TvDialog
import fr.sygix.sygixos.domain.AppCatalog
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.apps.AddAppsState
import fr.sygix.sygixos.ui.home.AppMenu
import fr.sygix.sygixos.ui.search.Dictation
import fr.sygix.sygixos.ui.search.DictationField

@Composable
internal fun AppsContent(
    state: AppsState,
    actions: AppsActions,
    pane: SettingsPaneState,
    adding: AddAppsState,
    onAdd: () -> Unit,
    onUninstall: (TvApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = pane.listState
    val query = pane.search.text
    val entries = remember(state, query) { state.entries(query) }
    val order = remember(entries) { entries.filter { it.focusable }.map { it.key } }
    val targets = remember { FocusTargets() }
    val focus = remember { PaneFocus() }
    val panel = remember { AddPanelReturn() }
    var menu by remember { mutableStateOf<String?>(null) }
    remember(adding) { if (adding.open) panel.onOpen(adding.chosen) }
    val held = remember(entries) { focus.focused }
    val refocus = remember(entries, adding.open) {
        if (entries.lastOrNull() == AppsEntry.NoResult && held != null && held !in order) focus.ask(AppsEntry.Search.key)
        if (!adding.open) panel.target(entries)?.let(focus::ask)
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
                    dictation = pane.dictation,
                    actions = actions,
                    onAdd = onAdd,
                    onMenu = { menu = it },
                    enabled = pane.focusEnabled,
                    focusRequester = targets.bind(entry.key, pane.contentFocus.takeIf { entry.key == order.firstOrNull() }),
                    onFocused = {
                        if (it) {
                            focus.onFocused(entry.key)
                            if (!adding.open && entry != AppsEntry.Add) panel.forget()
                        }
                    },
                    onMicFocused = {
                        if (it) {
                            focus.clear()
                            panel.forget()
                        }
                    },
                )
                val next = entries.getOrNull(index + 1)
                if (entry !is AppsEntry.Title && next != null && next !is AppsEntry.Title) Spacer(Modifier.height(RowSpacing))
            }
        }
    }
    val line = menu?.let(state::line)
    LaunchedEffect(line == null) { if (line == null) menu = null }
    if (line != null) AppLineMenu(line, state.dock, actions, onUninstall, onClose = { menu = null })
}

@Composable
private fun AppLineMenu(line: AppsEntry.App, dock: List<TvApp>, actions: AppsActions, onUninstall: (TvApp) -> Unit, onClose: () -> Unit) {
    val app = line.app
    TvDialog("app-menu", onClose) {
        AppMenu(
            app = app,
            pinState = AppCatalog.pinState(dock, app.packageName),
            onTogglePin = { actions.onTogglePin(app.packageName); onClose() },
            onHide = { actions.onSwitch(app.packageName); onClose() },
            onUninstall = { onUninstall(app); onClose() },
            inGrid = line.inGrid,
        )
    }
}

private class AddPanelReturn {
    private var expected = false
    private var chosen = emptyList<String>()

    fun onOpen(chosen: List<String>) {
        expected = true
        this.chosen = chosen
    }

    fun forget() { expected = false }

    fun target(entries: List<AppsEntry>): String? {
        if (!expected) return null
        if (AppsEntry.Add in entries) return AppsEntry.Add.key
        val apps = entries.filterIsInstance<AppsEntry.App>()
        val line = chosen.asReversed().firstNotNullOfOrNull { chosen -> apps.firstOrNull { it.app.packageName == chosen } }
        return (line ?: apps.firstOrNull() ?: AppsEntry.Search).key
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
    dictation: Dictation?,
    actions: AppsActions,
    onAdd: () -> Unit,
    onMenu: (String) -> Unit,
    enabled: Boolean,
    focusRequester: FocusRequester,
    onFocused: (Boolean) -> Unit,
    onMicFocused: (Boolean) -> Unit,
) {
    when (entry) {
        AppsEntry.Search -> DictationField(
            search,
            dictation,
            stringResource(R.string.search_apps),
            fieldModifier = Modifier.focusRequester(focusRequester),
            enabled = enabled,
            onFieldFocused = onFocused,
            onMicFocused = onMicFocused,
        )
        AppsEntry.Add -> SettingsEntryButton(stringResource(R.string.add_app_title), enabled, focusRequester, onAdd, onFocused, Modifier.testTag("apps-add"))
        is AppsEntry.Title -> when (entry.group) {
            AppsGroup.HIDDEN -> SettingsGroupTitle(stringResource(R.string.apps_hidden), "apps-group-hidden")
            AppsGroup.GRID -> SettingsGroupTitle(stringResource(R.string.apps_in_grid), "apps-group-grid")
        }
        AppsEntry.UnhideAll ->
            SettingsEntryButton(stringResource(R.string.apps_unhide_all), enabled, focusRequester, actions.onUnhideAll, onFocused, Modifier.testTag("apps-unhide-all"))
        is AppsEntry.App -> AppLine(entry, enabled, focusRequester, onFocused, onSwitch = { actions.onSwitch(entry.app.packageName) }, onMenu = { onMenu(entry.app.packageName) })
        is AppsEntry.More -> ShowMoreRow(entry.count, "apps-show-more", enabled, focusRequester, { onFocused(true) }, actions.onExpand)
        AppsEntry.NoResult -> SearchNoResult(stringResource(R.string.search_apps_none, search.text))
    }
}

@Composable
internal fun AppLine(line: AppsEntry.App, enabled: Boolean, focusRequester: FocusRequester, onFocused: (Boolean) -> Unit, onSwitch: () -> Unit, onMenu: () -> Unit) {
    val app = line.app
    PreferenceRow(
        label = app.label,
        enabled = enabled,
        onClick = onSwitch,
        modifier = Modifier.testTag("apps-row-${app.packageName}").switchSemantics(line.inGrid, onSwitch),
        focusRequester = focusRequester,
        detail = if (app.forTv) null else stringResource(R.string.add_app_not_for_tv),
        onFocused = onFocused,
        onLongClick = onMenu,
        leading = { AppThumbnail(app); Spacer(Modifier.width(RowGap)) },
    ) {
        AppleSwitch(checked = line.inGrid, tag = "apps-switch-${app.packageName}")
    }
}
