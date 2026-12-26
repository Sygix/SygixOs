/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag

@Composable
fun PanelButton(label: String, tag: String, focusRequester: FocusRequester? = null, onFocused: () -> Unit = {}, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val colors = rememberPillPaint(focused, rest = SygixColors.PillRest)
    Box(
        Modifier
            .testTag(tag)
            .tvFocusable(focusRequester = focusRequester, onFocused = { focused = it; if (it) onFocused() })
            .tvClickable(onClick = onClick)
            .focusPill(colors, RoundedCornerShape(Dimens.PillCorner))
            .height(Dimens.MenuActionHeight)
            .padding(horizontal = Dimens.OnboardingButtonPaddingH),
        contentAlignment = Alignment.Center,
    ) {
        FocusText(label, style = if (colors.emphasized) TextStyles.RowFocused else TextStyles.Row, color = colors.content)
    }
}
