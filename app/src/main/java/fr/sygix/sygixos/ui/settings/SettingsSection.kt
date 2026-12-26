/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.ui.search.Dictation

class SettingsSection(
    val id: String,
    @StringRes val title: Int,
    val available: Boolean = true,
    val badgeTag: String? = null,
    val onEnter: () -> Unit = {},
    val content: @Composable (SettingsPaneState) -> Unit,
)

class SettingsPaneState(
    val focusEnabled: Boolean,
    val contentFocus: FocusRequester,
    val listState: LazyListState,
    val search: SearchState,
    val dictation: Dictation?,
)
