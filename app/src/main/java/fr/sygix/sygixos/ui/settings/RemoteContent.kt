/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.TextStyles

internal fun remoteSection(state: RemoteState, actions: RemoteSettingsActions) = SettingsSection(
    id = "REMOTE",
    title = R.string.remote_title,
    onEnter = actions.onEnter,
) { pane -> RemoteContent(state, actions, pane) }

@Composable
private fun RemoteContent(state: RemoteState, actions: RemoteSettingsActions, pane: SettingsPaneState) {
    val focus = remember { FocusTargets() }
    val enabled = pane.focusEnabled && !state.covered
    val leave by rememberUpdatedState(actions.onLeave)
    DisposableEffect(Unit) { onDispose { leave() } }
    LaunchedEffect(state.refocus) {
        val target = state.refocus?.key ?: return@LaunchedEffect
        if (enabled) focus.revealRow(pane.listState, target, state.items.indexOfFirst { it.key == target })
    }
    SettingsPaneScaffold(
        tag = "remote-settings",
        header = { SettingsHeader(R.string.remote_title, R.string.remote_description) },
        listState = pane.listState,
        messages = state.messages,
    ) {
        items(state.items, key = { it.key }) { item ->
            val requester = if (item.focusable) focus.bind(item.key, pane.contentFocus.takeIf { item.key == state.focusOrder.first() }) else null
            RemoteItemContent(item, actions, enabled, requester)
        }
    }
    state.panel?.let { RemotePanels(it, actions) }
}

@Composable
private fun RemoteItemContent(item: RemoteItem, actions: RemoteSettingsActions, enabled: Boolean, requester: FocusRequester?) {
    val onFocused = { focused: Boolean -> if (focused) actions.onFocused(item.key) }
    when (item) {
        RemoteItem.Paused -> RemoteMessage(
            title = stringResource(R.string.remote_paused),
            detail = stringResource(R.string.remote_paused_detail),
            tag = "remote-paused",
            modifier = Modifier.padding(bottom = MessageGap),
        )
        is RemoteItem.OtherApp -> RemoteMessage(
            title = stringResource(R.string.remote_other_app, item.name),
            detail = stringResource(R.string.remote_other_app_detail),
            tag = "remote-other-app",
            modifier = Modifier.padding(bottom = MessageGap),
        )
        is RemoteItem.Setup -> SetupLine(item.setup, enabled, requester, onFocused) { actions.onSetup(item.setup.step) }
        is RemoteItem.SetupText -> RemoteText(stringResource(if (item.needsTsuyu) R.string.remote_tsuyu_text else R.string.remote_enable_text), "remote-enable-text")
        RemoteItem.AddLocked -> LockedAdd()
        is RemoteItem.Failure -> RemoteMessage(
            title = stringResource(if (item.reading) R.string.remote_error_read else R.string.remote_error_write),
            detail = if (item.reading) stringResource(R.string.remote_error_read_detail) else null,
            tag = "remote-error",
            modifier = Modifier.padding(bottom = MessageGap),
            error = true,
        )
        RemoteItem.Retry -> RemoteButtonRow(stringResource(R.string.setup_retry), "remote-error-retry", enabled, requester, onFocused, actions.onRetry)
        RemoteItem.Add -> RemoteButtonRow(stringResource(R.string.remote_add), "remote-add", enabled, requester, onFocused, actions.onAdd)
        is RemoteItem.Hint ->
            if (item.loading) RemoteText(stringResource(R.string.remote_loading), "remote-loading")
            else RemoteText(stringResource(R.string.remote_empty), "remote-empty")
        is RemoteItem.Key -> KeyLine(item.row, enabled, requester, onFocused) { actions.onKey(item.row.key) }
        RemoteItem.Reset -> RemoteButtonRow(stringResource(R.string.remote_reset), "remote-reset", enabled, requester, onFocused, actions.onReset)
        RemoteItem.Reserved -> RemoteText(stringResource(R.string.remote_reserved), "remote-reserved")
    }
}

@Composable
private fun KeyLine(row: RemoteKeyRow, enabled: Boolean, requester: FocusRequester?, onFocused: (Boolean) -> Unit, onClick: () -> Unit) {
    PreferenceRow(
        label = row.name.text,
        detail = row.detail,
        enabled = enabled,
        onClick = onClick,
        focusRequester = requester,
        onFocused = onFocused,
        modifier = Modifier.testTag("remote-key-${row.key.id}"),
    ) {}
    Spacer(Modifier.height(RowSpacing))
}

@Composable
private fun SetupLine(setup: RemoteSetup, enabled: Boolean, requester: FocusRequester?, onFocused: (Boolean) -> Unit, onClick: () -> Unit) {
    PreferenceRow(
        label = stringResource(setup.label),
        detail = setup.detail?.let { stringResource(it) },
        enabled = enabled,
        onClick = onClick,
        focusRequester = requester,
        onFocused = onFocused,
        modifier = Modifier.testTag("remote-enable"),
    ) { colors ->
        Spacer(Modifier.width(RowGap))
        StateLabel(stringResource(setup.state), null, if (setup.state == R.string.setup_state_failed) FailedState else colors.tertiary, "remote-enable")
    }
    Spacer(Modifier.height(RowSpacing))
}

@Composable
private fun RemoteButtonRow(label: String, tag: String, enabled: Boolean, requester: FocusRequester?, onFocused: (Boolean) -> Unit, onClick: () -> Unit) {
    SettingsEntryButton(label, enabled, requester, onClick, onFocused, Modifier.testTag(tag))
    Spacer(Modifier.height(RowSpacing))
}

@Composable
private fun LockedAdd() {
    Column(
        Modifier
            .testTag("remote-add")
            .semantics(mergeDescendants = true) { disabled() }
            .alpha(LockedAlpha)
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .padding(horizontal = RowPadding, vertical = RowVerticalPadding),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.remote_add), style = TextStyles.Row, color = SygixColors.OnDark)
        Text(stringResource(R.string.remote_needs_tsuyu), style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary)
    }
}

@Composable
private fun RemoteText(text: String, tag: String) {
    Text(
        text,
        style = TextStyles.HeroDetails,
        color = SygixColors.OnDarkSecondary,
        modifier = Modifier.testTag(tag).padding(start = RowPadding, end = RowPadding, top = TextTopPadding, bottom = TextBottomPadding),
    )
}

@Composable
internal fun RemoteMessage(
    title: String,
    detail: String?,
    tag: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    background: Color = if (error) ErrorBackground else Color.Transparent,
) {
    Row(
        modifier
            .testTag(tag)
            .semantics(mergeDescendants = true) {}
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .background(background, RowShape)
            .padding(horizontal = RowPadding, vertical = RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MessageIconGap),
    ) {
        Box(Modifier.size(MessageIcon).background(if (error) SygixColors.Error else SygixColors.PillSelected, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (error) "!" else "i", style = MessageTitle, color = SygixColors.OnDark)
        }
        Column {
            Text(title, style = MessageTitle, color = SygixColors.OnDark)
            if (detail != null) Text(detail, style = TextStyles.RowSecondary, color = SygixColors.OnDarkDetails)
        }
    }
}

private val FailedState = ColorProducer { SygixColors.Error }
private val ErrorBackground = SygixColors.Error.copy(alpha = .18f)
private val MessageTitle = TextStyles.HeroSource.copy(fontWeight = FontWeight.Bold)
private val MessageIcon = 22.dp
private val MessageIconGap = 10.dp
private val MessageGap = 10.dp
private val TextTopPadding = 9.dp
private val TextBottomPadding = 4.dp
private const val LockedAlpha = .5f
