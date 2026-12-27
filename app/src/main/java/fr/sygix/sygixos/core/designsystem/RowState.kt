/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addSvg
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp

enum class RowStateKind(internal val outline: String?, internal val stroke: Dp = Dimens.RowStateStroke) {
    DONE("M5.83 14.58L11.08 19.83L22.17 8.75"),
    RUNNING("M14 6.4A7.6 7.6 0 1 1 6.4 14"),
    PROBLEM("M14 6L22.6 20.8H5.4ZM14 11.6V15.2M14 17.9H14.01", Dimens.RowStateProblemStroke),
    NEUTRAL(null),
}

@Composable
fun RowState(label: String, kind: RowStateKind, color: ColorProducer, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.RowStateGap)) {
        kind.outline?.let { StateIcon(it, kind.stroke, color, Modifier.testTag("$tag-icon-${kind.name.lowercase()}")) }
        FocusText(label, style = TextStyles.RowState, color = color, modifier = Modifier.testTag("$tag-state"))
    }
}

@Composable
private fun StateIcon(outline: String, stroke: Dp, color: ColorProducer, modifier: Modifier) {
    Spacer(
        modifier.size(Dimens.RowStateIcon).drawWithCache {
            val unit = size.minDimension / Viewport
            val path = Path().apply {
                addSvg(outline)
                transform(Matrix().apply { scale(unit, unit) })
            }
            val line = Stroke(stroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind { drawPath(path, color(), style = line) }
        },
    )
}

private const val Viewport = 28f
