/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import fr.sygix.sygixos.core.designsystem.*
import fr.sygix.sygixos.domain.FocusFallback

@Composable
internal fun <T> SettingsChoiceDropdown(options: List<T>, selected: T, tag: String, key: (T) -> String,
    label: @Composable (T) -> String, onClose: () -> Unit, onSelect: (T) -> Unit,
) {
    val keys = options.map(key)
    val requesters = remember(keys) { options.map { FocusRequester() } }
    var focusedIndex by remember { mutableIntStateOf(options.indexOf(selected).coerceAtLeast(0)) }
    var focusedKey by remember { mutableStateOf(key(selected)) }
    var initialized by remember { mutableStateOf(false) }
    TvPopup("$tag-list", onClose) {
        Column(Modifier.onPreviewKeyEvent {
            val step = when (it.key) { Key.DirectionUp -> -1; Key.DirectionDown -> 1; else -> return@onPreviewKeyEvent false }
            if (it.type == KeyEventType.KeyDown && keys.isNotEmpty()) requesters[(focusedIndex + step).coerceIn(keys.indices)].tryRequestFocus()
            true
        }.padding(Dimens.DropdownPadding), verticalArrangement = Arrangement.spacedBy(Dimens.DropdownOptionGap)) {
            options.forEachIndexed { index, option ->
                var focused by remember(keys[index]) { mutableStateOf(false) }
                val colors = rememberPillPaint(focused)
                Row(Modifier.fillMaxWidth().height(Dimens.DropdownOptionHeight).testTag("$tag-${keys[index]}")
                    .tvFocusable(focusRequester = requesters[index], onFocused = {
                        focused = it
                        if (it) { focusedIndex = index; focusedKey = keys[index] }
                    }).tvClickable(onClick = { onSelect(option) }).semantics { this.selected = option == selected }
                    .focusPill(colors, RoundedCornerShape(Dimens.DropdownOptionCorner))
                    .padding(start = Dimens.DropdownOptionPaddingStart, end = Dimens.DropdownOptionPaddingEnd),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(Dimens.DropdownCheck), contentAlignment = Alignment.Center) {
                        if (option == selected) CheckGlyph(colors.content, Modifier.fillMaxSize().testTag("$tag-check"))
                    }
                    Spacer(Modifier.width(Dimens.DropdownCheckGap))
                    FocusText(label(option), style = if (colors.emphasized) TextStyles.RowFocused else TextStyles.Row, color = colors.content)
                }
            }
        }
        LaunchedEffect(keys) {
            val target = if (!initialized) key(selected).takeIf { it in keys } ?: FocusFallback.entry(keys, null, focusedIndex)
                else FocusFallback.entry(keys, focusedKey, focusedIndex)
            initialized = true
            val index = keys.indexOf(target)
            if (index < 0) onClose() else requesters[index].tryRequestFocus()
        }
    }
}
