/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.RowState
import fr.sygix.sygixos.core.designsystem.requestAfterFrames
import fr.sygix.sygixos.model.LauncherRequest
import fr.sygix.sygixos.model.LauncherSystemState

class LauncherSystemActions(
    val openGuide: () -> Unit = {},
    val setUpTsuyu: () -> Unit = {},
    val focusReturned: () -> Unit = {},
    val setup: (fr.sygix.sygixos.ui.home.SetupAction) -> Unit = {},
    val requestPending: (LauncherRequest) -> Boolean = { true },
    val requestHandled: (LauncherRequest) -> Unit = {},
)

@Composable
internal fun ColumnScope.LauncherSystemControls(
    state: LauncherSystemState,
    actions: LauncherSystemActions,
    focusEnabled: Boolean,
) {
    SettingsGroupTitle(stringResource(R.string.launcher_system_group), "setting-launcher-group")
    val requester = remember { FocusRequester() }
    var handled by remember { mutableLongStateOf(state.settingsFocus) }
    LaunchedEffect(state.settingsFocus, focusEnabled) {
        if (handled == state.settingsFocus || !focusEnabled) return@LaunchedEffect
        handled = state.settingsFocus
        requester.requestAfterFrames()
    }
    val tag = "setting-launcher-guide"
    PreferenceRow(
        label = stringResource(R.string.launcher_guide_row),
        enabled = focusEnabled,
        onClick = actions.openGuide,
        focusRequester = requester,
        detail = launcherSummaryDetail(state.defaultLauncher, state),
        modifier = Modifier
            .testTag(tag)
            .onPreviewKeyEvent { it.type == KeyEventType.KeyDown && (it.key == Key.DirectionRight || it.key == Key.DirectionDown) },
    ) { colors ->
        Spacer(Modifier.width(RowGap))
        val summary = launcherSummaryLabel(state.defaultLauncher, state)
        RowState(stringResource(summary), rowStateKind(summary), colors.tertiary, tag)
    }
}
