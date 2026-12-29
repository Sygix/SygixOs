/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

private val MenuActionGap = 4.dp

@Composable
fun TvPopup(
    tag: String,
    onClose: () -> Unit,
    width: Dp = Dimens.DropdownWidth,
    offset: Dp = Dimens.DropdownOffset,
    insetEnd: Dp = Dimens.DropdownInsetEnd,
    content: @Composable BoxScope.() -> Unit,
) {
    LocalOpenPanels.current.Add()
    val position = with(LocalDensity.current) { BelowAnchor(offset.roundToPx(), insetEnd.roundToPx()) }
    Popup(popupPositionProvider = position, onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        GlassSurface(
            Modifier.width(width).testTag(tag).windowKeys(LocalFastNavigation.current, onClose),
            shape = RoundedCornerShape(Dimens.DropdownCorner),
            look = GlassLook.Menu,
            content = content,
        )
    }
}

@Composable
fun TvDialog(
    tag: String,
    onClose: () -> Unit,
    width: Dp = Dimens.MenuWidth,
    corner: Dp = Dimens.MenuCorner,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    LocalOpenPanels.current.Add()
    Popup(onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        MenuPanel(modifier.testTag(tag).windowKeys(LocalFastNavigation.current, onClose), width, corner, content)
    }
}

@Composable
fun MenuPanel(
    modifier: Modifier = Modifier,
    width: Dp = Dimens.MenuWidth,
    corner: Dp = Dimens.MenuCorner,
    content: @Composable ColumnScope.() -> Unit,
) {
    var shadow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos { }; withFrameNanos { }; shadow = true }
    Box(modifier.fillMaxSize().background(SygixColors.Scrim), contentAlignment = Alignment.Center) {
        GlassSurface(
            modifier = Modifier.testTag("menu-glass").width(width),
            shape = RoundedCornerShape(corner),
            look = GlassLook.Menu,
            shadow = shadow,
        ) {
            Column(Modifier.padding(Dimens.MenuPadding).focusGroup(), verticalArrangement = Arrangement.spacedBy(MenuActionGap), content = content)
        }
    }
}

private fun Modifier.windowKeys(navigation: FastNavigation, onClose: () -> Unit): Modifier = fastNavigationKeys(navigation).panelKeys(onClose)

fun Modifier.panelKeys(onClose: () -> Unit): Modifier = this
    .onPreviewKeyEvent {
        val back = it.key == Key.Back || it.key == Key.Escape
        if (back && it.type == KeyEventType.KeyUp) onClose()
        back
    }
    .onKeyEvent { it.key == Key.DirectionLeft || it.key == Key.DirectionRight }

private data class BelowAnchor(private val offset: Int, private val insetEnd: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset(
        x = anchorBounds.right - popupContentSize.width - insetEnd,
        y = minOf(anchorBounds.bottom + offset, windowSize.height - popupContentSize.height),
    )
}
