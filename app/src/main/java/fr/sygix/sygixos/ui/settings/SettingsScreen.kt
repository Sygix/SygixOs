/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import fr.sygix.sygixos.core.designsystem.FocusText
import androidx.compose.foundation.layout.Arrangement
import fr.sygix.sygixos.core.designsystem.Badge
import fr.sygix.sygixos.core.designsystem.BadgePlacement
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.LocalFastNavigation
import fr.sygix.sygixos.core.designsystem.Motion
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.rememberPillPaint
import fr.sygix.sygixos.core.designsystem.focusPill
import fr.sygix.sygixos.core.designsystem.tvFocusable
import fr.sygix.sygixos.ui.hero.AmbientGradient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.tryRequestFocus
import fr.sygix.sygixos.ui.search.rememberDictation

enum class SettingsPane { CATEGORIES, CONTENT }

@Composable
fun SettingsScreen(
    sections: List<SettingsSection>,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    homeHandlesBack: Boolean = true,
) {
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    var pane by rememberSaveable { mutableStateOf(SettingsPane.CATEGORIES) }
    val categoryFocusers = remember(sections.size) { sections.map { FocusRequester() } }
    val contentFocus = remember { FocusRequester() }
    val contentListState = remember(categoryIndex) { LazyListState() }
    val search = remember(categoryIndex) { SearchState() }
    val dictation = rememberDictation(search)
    val scope = rememberCoroutineScope()
    val section = sections[categoryIndex]
    val navigation = LocalFastNavigation.current
    var pendingCategory by remember { mutableStateOf<Int?>(null) }

    val latestSections by rememberUpdatedState(sections)

    fun selectCategory(index: Int) {
        pendingCategory = null
        if (index == categoryIndex) return
        categoryIndex = index
        latestSections[index].onEnter()
    }

    fun enterContent() {
        pendingCategory?.let(::selectCategory)
        if (sections[categoryIndex].available) pane = SettingsPane.CONTENT
    }

    fun stepCategory(delta: Int) {
        val from = pendingCategory ?: categoryIndex
        val next = (from + delta).coerceIn(sections.indices)
        if (next == from) return
        categoryFocusers[next].tryRequestFocus()
        if (navigation.active) pendingCategory = next else selectCategory(next)
    }

    LaunchedEffect(Unit) {
        snapshotFlow { pendingCategory }.collectLatest { index ->
            if (index == null) return@collectLatest
            delay(Motion.FOCUS_MS.toLong())
            selectCategory(index)
        }
    }

    fun clearSearch(): Boolean {
        if (pane != SettingsPane.CONTENT || !search.onBack()) return false
        scope.launch {
            contentListState.scrollToItem(0)
            search.requestFocus()
        }
        return true
    }

    LaunchedEffect(section.available) {
        if (!section.available && pane == SettingsPane.CONTENT) pane = SettingsPane.CATEGORIES
    }
    LaunchedEffect(pane, categoryIndex) {
        when (pane) {
            SettingsPane.CATEGORIES -> categoryFocusers[categoryIndex].tryRequestFocus()
            SettingsPane.CONTENT -> {
                if (dictation?.onMic == true) return@LaunchedEffect
                contentListState.scrollToItem(0)
                if (!contentFocus.tryRequestFocus()) pane = SettingsPane.CATEGORIES
            }
        }
    }

    Box(
        modifier
            .testTag("settings-screen")
            .fillMaxSize()
            .zIndex(20f)
            .onPreviewKeyEvent { e ->
                if (dictation?.onKey(e) == true) {
                    pane = SettingsPane.CONTENT
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionUp, Key.DirectionDown -> if (pane == SettingsPane.CATEGORIES) {
                        stepCategory(if (e.key == Key.DirectionUp) -1 else 1)
                        true
                    } else {
                        false
                    }
                    Key.DirectionRight -> if (pane == SettingsPane.CATEGORIES) { enterContent(); true } else false
                    Key.DirectionLeft -> if (pane == SettingsPane.CONTENT && dictation?.onMic != true) { pane = SettingsPane.CATEGORIES; true } else false
                    Key.Back -> when {
                        dictation?.stop() == true || clearSearch() -> true
                        homeHandlesBack -> { onBack(); true }
                        else -> false
                    }
                    else -> false
                }
            },
    ) {
        AmbientGradient(Modifier.matchParentSize())
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .width(CategoryPaneWidth)
                    .fillMaxHeight()
                    .padding(start = Dimens.ScreenMarginH, top = PaneMargin, end = PaneGap),
                verticalArrangement = Arrangement.spacedBy(CategoryGap),
            ) {
                Text(
                    stringResource(R.string.settings_title),
                    style = TextStyles.SettingsTitle,
                    color = SygixColors.OnDark,
                    modifier = Modifier.padding(bottom = TitleGap),
                )
                sections.forEachIndexed { index, entry ->
                    SettingsCategoryRow(
                        label = stringResource(entry.title),
                        badgeTag = entry.badgeTag,
                        selected = index == categoryIndex,
                        focusEnabled = pane == SettingsPane.CATEGORIES,
                        focusRequester = categoryFocusers[index],
                        onClick = {
                            selectCategory(index)
                            enterContent()
                        },
                        modifier = Modifier.testTag("settings-category-${entry.id}"),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().padding(start = PaneGap, end = ContentEnd, top = PaneMargin)) {
                key(section.id) { section.content(SettingsPaneState(pane == SettingsPane.CONTENT, contentFocus, contentListState, search, dictation)) }
            }
        }
    }
}
@Composable
private fun SettingsCategoryRow(
    label: String,
    badgeTag: String?,
    selected: Boolean,
    focusEnabled: Boolean,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = rememberPillPaint(focused, selected, restContent = SygixColors.OnDarkRest)
    Box(
        modifier
            .fillMaxWidth()
            .tvFocusable(
                focusRequester = focusRequester,
                enabled = focusEnabled,
                onFocused = { focused = it },
            )
            .tvClickable(onClick = onClick)
            .focusPill(colors, RoundedCornerShape(Dimens.SettingsRowCorner))
            .height(CategoryHeight)
            .padding(horizontal = RowPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        FocusText(
            label,
            style = if (colors.emphasized) TextStyles.RowFocused else TextStyles.Row,
            color = colors.content,
            maxLines = 1,
        )
        if (badgeTag != null) Badge(BadgePlacement.ROW_END, tag = badgeTag)
    }
}

private val CategoryPaneWidth = 340.dp
internal val PaneMargin = 48.dp
private val PaneGap = 24.dp
private val ContentEnd = 60.dp
private val CategoryGap = 6.dp
private val TitleGap = 14.dp
private val CategoryHeight = 38.dp
internal val RowPadding = Dimens.SettingsRowPadding
