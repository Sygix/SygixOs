/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.apps

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.FocusText
import fr.sygix.sygixos.core.designsystem.PanelFooter
import fr.sygix.sygixos.core.designsystem.PanelHeader
import fr.sygix.sygixos.core.designsystem.PanelMessage
import fr.sygix.sygixos.core.designsystem.SearchNoResult
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.TvDialog
import fr.sygix.sygixos.domain.AppSearch
import fr.sygix.sygixos.domain.alphabetical
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.home.TileFocus
import fr.sygix.sygixos.ui.search.DictationField
import fr.sygix.sygixos.ui.search.dictationKeys
import fr.sygix.sygixos.ui.search.rememberDictation
import fr.sygix.sygixos.ui.settings.AppThumbnail
import fr.sygix.sygixos.ui.settings.PreferenceRow
import fr.sygix.sygixos.ui.settings.RowGap

@Composable
internal fun AddAppsPanel(
    addable: List<TvApp>,
    failed: Boolean,
    onAdd: (String) -> Unit,
    onClose: () -> Unit,
) {
    if (addable.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val apps = remember(addable, locale) { addable.sortedWith(compareBy(alphabetical(locale)) { it.label }) }
    val searchable = remember { addable.size >= AppSearch.MIN_APPS }
    val search = remember { SearchState() }
    val dictation = if (searchable) rememberDictation(search) else null
    var onField by remember { mutableStateOf(false) }
    var onMic by remember { mutableStateOf(false) }
    val found = remember(apps, search.text) { AppSearch(search.text).let { wanted -> apps.filter { wanted.matches(it.label) } } }
    TvDialog("add-app-panel", { if (!(dictation?.onBack() ?: search.onBack())) onClose() }, Dimens.OnboardingWidth, Dimens.OnboardingCorner, Modifier.dictationKeys(dictation)) {
        PanelHeader("add-app", stringResource(R.string.add_app_title), stringResource(R.string.add_app_description))
        if (searchable) DictationField(search, dictation, stringResource(R.string.search_apps), onFieldFocused = { onField = it }, onMicFocused = { onMic = it })
        AppsToAdd(found, failed, onAdd, search, onField || onMic, if (searchable) Modifier.height(ListHeight) else Modifier.heightIn(max = ListHeight))
        PanelFooter("add-app", stringResource(help(onField, onMic, search.text.isNotEmpty(), dictation?.listening == true)), hintTag = "add-app-help")
    }
}

@StringRes
private fun help(onField: Boolean, onMic: Boolean, searched: Boolean, listening: Boolean): Int = when {
    listening -> R.string.dictation_help_stop
    onMic -> if (searched) R.string.dictation_help_clear else R.string.dictation_help_close
    onField -> if (searched) R.string.search_help_write_clear else R.string.search_help_write_close
    else -> if (searched) R.string.search_help_add_clear else R.string.add_app_help
}

@Composable
private fun AppsToAdd(apps: List<TvApp>, failed: Boolean, onAdd: (String) -> Unit, search: SearchState, onSearch: Boolean, modifier: Modifier) {
    val order = remember(apps) { apps.map { it.packageName } }
    val focus = remember { TileFocus() }
    val list = remember(search.text) { LazyListState() }
    val kept = remember(order, failed) { onSearch }
    val target = remember(order, failed) { Snapshot.withoutReadObservation { focus.entry(order) } }
    LaunchedEffect(order, failed) {
        if (kept) return@LaunchedEffect
        if (target == null) {
            search.requestFocus()
            return@LaunchedEffect
        }
        focus.onFocused(target, order.indexOf(target))
        focus.focus(target)
        withFrameNanos { }
        focus.reveal(target) { list.showWhole(order.indexOf(target)) }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.DropdownOptionGap)) {
        if (failed) PanelMessage(stringResource(R.string.remote_error_write), stringResource(R.string.add_app_error_detail), "add-app-write-error", error = true)
        if (apps.isEmpty()) SearchNoResult(stringResource(R.string.search_apps_none, search.text))
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), list, verticalArrangement = Arrangement.spacedBy(Dimens.DropdownOptionGap)) {
            itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
                AppToAdd(app, focus.bind(app.packageName), { focus.onFocused(app.packageName, index) }) { onAdd(app.packageName) }
            }
        }
    }
}

@Composable
private fun AppToAdd(app: TvApp, requester: FocusRequester, onFocused: () -> Unit, onAdd: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    PreferenceRow(
        label = app.label,
        detail = stringResource(if (app.forTv) R.string.hidden_state_hidden else R.string.add_app_not_for_tv),
        enabled = true,
        onClick = onAdd,
        modifier = Modifier.testTag("add-app-row-${app.packageName}"),
        focusRequester = requester,
        onFocused = { focused = it; if (it) onFocused() },
        leading = { AppThumbnail(app); Spacer(Modifier.width(RowGap)) },
    ) { colors ->
        if (focused) {
            Spacer(Modifier.width(RowGap))
            FocusText(stringResource(R.string.add_app_action), style = TextStyles.RowState, color = colors.tertiary, modifier = Modifier.testTag("add-app-action-${app.packageName}"))
        }
    }
}

private suspend fun LazyListState.showWhole(index: Int) {
    val row = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return scrollToItem(index)
    val below = row.offset + row.size - layoutInfo.viewportEndOffset
    if (row.offset < 0) scrollBy(row.offset.toFloat()) else if (below > 0) scrollBy(below.toFloat())
}

private const val ShownRows = 4
private val ListHeight = Dimens.SettingsRowHeight * ShownRows + Dimens.DropdownOptionGap * (ShownRows - 1)
