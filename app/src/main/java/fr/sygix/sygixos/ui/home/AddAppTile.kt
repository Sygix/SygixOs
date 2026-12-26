/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.TileShape
import fr.sygix.sygixos.core.designsystem.rememberFocusProgress
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.core.designsystem.tvFocus
import fr.sygix.sygixos.domain.GridSections

@Composable
internal fun AddAppTile(
    index: Int,
    focus: TileFocus,
    entry: () -> String?,
    entryFocus: FocusRequester,
    focusEnabled: Boolean,
    isFocusEnabled: () -> Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val isEntry by remember(entry) { derivedStateOf { entry() == GridSections.ADD_KEY } }
    val progress = rememberFocusProgress(focused)
    val color = if (focused) SygixColors.OnDark else SygixColors.OnDarkSecondary
    Column(
        modifier
            .testTag("add-app-tile")
            .semantics(mergeDescendants = true) {}
            .tvFocus(
                onFocused = {
                    focused = it
                    if (it && isFocusEnabled()) focus.onFocused(GridSections.ADD_KEY, index)
                },
                focusRequester = focus.bind(GridSections.ADD_KEY, entryFocus.takeIf { isEntry }),
                enabled = focusEnabled,
            )
            .tvClickable(onClick = onClick, onLongClick = {})
            .aspectRatio(16f / 9f)
            .background(SygixColors.GearRest, TileShape)
            .drawBehind { drawRoundRect(FocusedBackground, cornerRadius = CornerRadius(Dimens.TileCorner.toPx()), alpha = progress.value) }
            .padding(top = ContentTop),
        verticalArrangement = Arrangement.spacedBy(ContentGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(PlusSize)) {
            val stroke = PlusStroke.toPx()
            val start = stroke / 2
            val end = size.width - start
            drawLine(color, Offset(start, center.y), Offset(end, center.y), stroke, StrokeCap.Round)
            drawLine(color, Offset(center.x, start), Offset(center.x, end), stroke, StrokeCap.Round)
        }
        Text(stringResource(R.string.add_app_title), Modifier.fillMaxWidth(), color, textAlign = TextAlign.Center, style = TextStyles.RowSecondary)
    }
}

private val FocusedBackground = Color(0xFF39393C)
private val ContentTop = 8.dp
private val ContentGap = 13.dp
private val PlusSize = 24.dp
private val PlusStroke = 2.5.dp
