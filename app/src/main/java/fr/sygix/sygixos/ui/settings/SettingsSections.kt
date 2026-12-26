/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.FocusRequester
import fr.sygix.sygixos.R
import fr.sygix.sygixos.domain.LanguageState

internal fun settingsSections(
    state: SettingsState = SettingsState(),
    counts: State<Map<String, Int>?> = mutableStateOf(null),
    actions: SettingsActions = SettingsActions(),
    hidden: HiddenAppsState = HiddenAppsState(),
    hiddenActions: HiddenAppsActions = HiddenAppsActions(),
    contents: HiddenContentsState = HiddenContentsState(),
    contentsActions: HiddenContentsActions = HiddenContentsActions(),
    homeScreenRows: @Composable ColumnScope.(Boolean) -> Unit = {},
    remote: RemoteState = RemoteState(),
    remoteActions: RemoteSettingsActions = RemoteSettingsActions(),
    trackingContent: @Composable (Boolean, FocusRequester) -> Unit = { _, _ -> },
): List<SettingsSection> = listOf(
    sourcesSection(state.sources, counts, actions),
    hiddenSection(hidden, hiddenActions),
    homeScreenSection(state, actions.homeScreen, contents, contentsActions, homeScreenRows),
    remoteSection(remote, remoteActions),
    trackingSection(trackingContent),
    languageSection(state.language, actions),
    aboutSection(state, actions.update),
)

private fun sourcesSection(rows: List<SourceRow>, counts: State<Map<String, Int>?>, actions: SettingsActions) = SettingsSection(
    id = "SOURCES",
    title = R.string.settings_category_sources,
    available = rows.isNotEmpty(),
    onEnter = actions.onSourcesEntered,
) { pane ->
    SourcesContent(
        rows = rows,
        counts = counts,
        listState = pane.listState,
        focusEnabled = pane.focusEnabled,
        contentFocus = pane.contentFocus,
        onToggle = actions.onToggleSource,
    )
}

internal fun hiddenSection(state: HiddenAppsState, actions: HiddenAppsActions) = SettingsSection(
    id = "HIDDEN",
    title = R.string.settings_category_hidden,
    available = state.rows.isNotEmpty(),
    onEnter = actions.onEnter,
) { pane ->
    HiddenContent(
        entries = state.entries,
        listState = pane.listState,
        focusEnabled = pane.focusEnabled,
        contentFocus = pane.contentFocus,
        onToggle = actions.onToggle,
        onUnhideAll = actions.onUnhideAll,
        onExpand = actions.onExpand,
        initialFocus = state.initialFocus,
        refocus = state.refocus,
        onFocused = actions.onFocused,
    )
}

private fun homeScreenSection(
    state: SettingsState,
    actions: HomeScreenActions,
    contents: HiddenContentsState,
    contentsActions: HiddenContentsActions,
    additionalRows: @Composable ColumnScope.(Boolean) -> Unit,
) = SettingsSection(
    id = "HOME_SCREEN",
    title = R.string.settings_category_home_screen,
    onEnter = contentsActions.onEnter,
) { pane ->
    HomeScreenContent(
        visible = state.upNextVisible,
        position = state.upNextPosition,
        visualMotion = state.visualMotion,
        actions = actions,
        contents = contents,
        contentsActions = contentsActions,
        listState = pane.listState,
        focusEnabled = pane.focusEnabled,
        contentFocus = pane.contentFocus,
        additionalRows = additionalRows,
    )
}

private fun trackingSection(content: @Composable (Boolean, FocusRequester) -> Unit) = SettingsSection(
    id = "TRACKING",
    title = R.string.tracking_title,
) { pane -> content(pane.focusEnabled, pane.contentFocus) }

private fun languageSection(state: LanguageState, actions: SettingsActions) = SettingsSection(
    id = "LANGUAGE",
    title = R.string.settings_category_language,
    onEnter = actions.onLanguageEntered,
) { pane ->
    LanguageContent(
        state = state,
        focusEnabled = pane.focusEnabled,
        contentFocus = pane.contentFocus,
        onSelect = actions.onSelectLanguage,
    )
}

private fun aboutSection(state: SettingsState, actions: UpdateActions) = SettingsSection(
    id = "ABOUT",
    title = R.string.settings_category_about,
    badgeTag = "update-badge-about".takeIf { state.update.badge },
) { pane ->
    AboutContent(
        version = state.version,
        update = state.update,
        actions = actions,
        listState = pane.listState,
        focusEnabled = pane.focusEnabled,
        contentFocus = pane.contentFocus,
    )
}
