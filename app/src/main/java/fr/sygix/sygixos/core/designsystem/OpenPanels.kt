/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent

class OpenPanels {
    var count = 0
        private set

    @Composable
    fun Add() = DisposableEffect(this) {
        count++
        onDispose { count-- }
    }
}

val LocalOpenPanels = staticCompositionLocalOf { OpenPanels() }

private val ScreenKeys = setOf(
    Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight,
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Tab, Key.Back, Key.Escape, Key.Menu,
)

fun Modifier.keysHeldBehind(panels: OpenPanels): Modifier = onPreviewKeyEvent { panels.count > 0 && it.key in ScreenKeys }
