/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.FocusText
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.requestAfterFrames
import fr.sygix.sygixos.core.designsystem.tryRequestFocus

@Composable
internal fun <T> ChoicePreferenceRow(
    label: String,
    value: String,
    tag: String,
    enabled: Boolean,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onSelect: (T) -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() },
    detail: String? = null,
    locked: Boolean = false,
    closeOnStop: Boolean = false,
    onFocused: (Boolean) -> Unit = {},
    menu: @Composable (onClose: () -> Unit, onSelect: (T) -> Unit) -> Unit,
) {
    fun close() {
        onOpenChange(false)
        focusRequester.tryRequestFocus()
    }
    val usable = enabled && !locked
    LaunchedEffect(usable) { if (!usable) onOpenChange(false) }
    if (closeOnStop) CloseOnStop(open, focusRequester) { onOpenChange(false) }
    Box {
        PreferenceRow(
            label = label,
            enabled = usable,
            onClick = { onOpenChange(true) },
            modifier = Modifier.testTag(tag).semantics { if (locked) disabled() },
            focusRequester = focusRequester,
            selected = open,
            detail = detail,
            dimmed = locked,
            onFocused = onFocused,
        ) { colors ->
            Spacer(Modifier.width(RowGap))
            FocusText(value, style = TextStyles.RowState, color = colors.tertiary, modifier = Modifier.testTag("$tag-value"))
            if (!locked) {
                Spacer(Modifier.width(Dimens.SettingsChevronGap))
                Chevron(up = open, color = colors.tertiary, modifier = Modifier.size(Dimens.SettingsChevron).testTag("$tag-chevron"))
            }
        }
        if (open) menu(::close) { onSelect(it); close() }
    }
}

@Composable
private fun CloseOnStop(open: Boolean, focusRequester: FocusRequester, onClose: () -> Unit) {
    var refocus by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (open) {
            onClose()
            refocus = true
        }
    }
    LaunchedEffect(refocus) {
        if (!refocus) return@LaunchedEffect
        focusRequester.requestAfterFrames()
        refocus = false
    }
}
