/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.model.UpNextPosition

class HomeScreenActions(
    val onToggleUpNext: () -> Unit = {},
    val onUpNextPosition: (UpNextPosition) -> Unit = {},
    val onToggleVisualMotion: () -> Unit = {},
)

@Composable
internal fun HomeScreenContent(
    visible: Boolean,
    position: UpNextPosition,
    visualMotion: Boolean,
    actions: HomeScreenActions,
    contents: HiddenContentsState,
    contentsActions: HiddenContentsActions,
    listState: LazyListState,
    focusEnabled: Boolean,
    contentFocus: FocusRequester,
    modifier: Modifier = Modifier,
    additionalRows: @Composable ColumnScope.(focusEnabled: Boolean) -> Unit = {},
) {
    var choosing by remember { mutableStateOf(false) }
    val enabled = focusEnabled && !choosing
    val focus = remember { FocusTargets() }
    LaunchedEffect(contents.refocus) {
        val target = contents.refocus?.key ?: return@LaunchedEffect
        if (enabled) focus.revealRow(listState, target, (LinesAboveContents + contents.lines).indexOf(target))
    }
    fun LazyListScope.line(key: String, content: @Composable ColumnScope.() -> Unit) = item(key = key) {
        Column(Modifier.onFocusChanged { if (it.hasFocus) contentsActions.onFocused(key) }, content = content)
    }
    SettingsPaneScaffold("settings-home-screen", { SettingsHeader(R.string.settings_category_home_screen, R.string.home_screen_description) }, listState, modifier) {
        line(UpNextVisibleLine) {
            SwitchPreferenceRow(
                label = stringResource(R.string.upnext_visible),
                checked = visible,
                enabled = focusEnabled,
                onToggle = actions.onToggleUpNext,
                tag = "setting-upnext-visible",
                focusRequester = contentFocus,
            )
            Spacer(Modifier.height(RowSpacing))
        }
        line(UpNextPositionLine) {
            ChoicePreferenceRow(
                label = stringResource(R.string.upnext_position),
                value = stringResource(position.label()),
                tag = "setting-upnext-position",
                enabled = focusEnabled,
                open = choosing,
                onOpenChange = { choosing = it },
                onSelect = actions.onUpNextPosition,
                closeOnStop = true,
            ) { close, select ->
                SettingsChoiceDropdown(UpNextPosition.entries, position, "setting-upnext-position", { it.name }, { stringResource(it.label()) }, close, select)
            }
            Spacer(Modifier.height(RowSpacing))
        }
        line(VisualMotionLine) {
            SwitchPreferenceRow(
                label = stringResource(R.string.visual_motion),
                detail = stringResource(R.string.visual_motion_detail),
                checked = visualMotion,
                enabled = enabled,
                onToggle = actions.onToggleVisualMotion,
                tag = "setting-visual-motion",
                focusRequester = focus.bind(VisualMotionLine),
            )
        }
        hiddenContents(contents, contentsActions, enabled, focus)
        line(AdditionalLine) { additionalRows(enabled) }
    }
}

private fun UpNextPosition.label() = when (this) {
    UpNextPosition.BEFORE_APPS -> R.string.upnext_position_before
    UpNextPosition.AFTER_APPS -> R.string.upnext_position_after
}

@Composable
internal fun Chevron(up: Boolean, color: ColorProducer, modifier: Modifier) {
    Canvas(modifier) {
        val tint = color()
        val top = if (up) size.height * .65f else size.height * .35f
        val bottom = size.height - top
        drawLine(tint, Offset(size.width * .2f, top), Offset(size.width * .5f, bottom), GlyphStroke.toPx(), StrokeCap.Round)
        drawLine(tint, Offset(size.width * .5f, bottom), Offset(size.width * .8f, top), GlyphStroke.toPx(), StrokeCap.Round)
    }
}

@Composable
internal fun CheckGlyph(color: ColorProducer, modifier: Modifier) {
    Canvas(modifier) {
        val tint = color()
        val stroke = GlyphStroke.toPx()
        drawLine(tint, Offset(size.width * .15f, size.height * .55f), Offset(size.width * .4f, size.height * .8f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(size.width * .4f, size.height * .8f), Offset(size.width * .85f, size.height * .25f), stroke, StrokeCap.Round)
    }
}

private const val UpNextVisibleLine = "upnext-visible"
private const val UpNextPositionLine = "upnext-position"
internal const val VisualMotionLine = "visual-motion"
private const val AdditionalLine = "additional"
private val LinesAboveContents = listOf(UpNextVisibleLine, UpNextPositionLine, VisualMotionLine)
private val GlyphStroke = 2.dp
