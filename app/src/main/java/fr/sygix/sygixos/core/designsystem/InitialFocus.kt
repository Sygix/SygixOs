/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties

suspend fun requestAfterFrames(frames: Int = 1, request: () -> Boolean): Boolean {
    repeat(frames) {
        withFrameNanos { }
        if (request()) return true
    }
    return false
}

suspend fun FocusRequester.requestAfterFrames(frames: Int = 1): Boolean = requestAfterFrames(frames) { tryRequestFocus() }

@Composable
fun InitialFocus(requester: FocusRequester, key: Any? = Unit) {
    LaunchedEffect(key) { requester.requestAfterFrames() }
}

fun Modifier.focusEntry(entry: FocusRequester): Modifier = focusProperties {
    onEnter = { if (requestedFocusDirection != FocusDirection.Enter && !entry.tryRequestFocus()) cancelFocusChange() }
}.focusGroup()

fun Modifier.focusEdges(first: Boolean, last: Boolean): Modifier = focusProperties {
    if (first) up = FocusRequester.Cancel
    if (last) down = FocusRequester.Cancel
}
