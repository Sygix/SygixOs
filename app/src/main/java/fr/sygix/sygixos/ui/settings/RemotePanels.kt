/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.os.SystemClock
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.FocusText
import fr.sygix.sygixos.core.designsystem.InitialFocus
import fr.sygix.sygixos.core.designsystem.PanelButton
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.SygixTypography
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.TvDialog
import fr.sygix.sygixos.core.designsystem.focusPill
import fr.sygix.sygixos.core.designsystem.rememberPillPaint
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.core.designsystem.tvFocusable
import fr.sygix.sygixos.domain.CaptureNotice
import fr.sygix.sygixos.domain.KeyCaptureState
import fr.sygix.sygixos.ui.home.SetupMascot

@Composable
internal fun RemotePanels(panel: RemotePanel, actions: RemoteSettingsActions) {
    when (panel) {
        is RemotePanel.Actions -> RemoteDialog("remote-action-panel", actions.onBack) { ActionPanel(panel, actions.onStep) }
        is RemotePanel.Capture -> RemoteDialog("remote-capture", actions.onBack) { CapturePanel(panel.step, actions) }
        RemotePanel.Reset -> RemoteDialog("remote-reset-dialog", actions.onBack) { ResetPanel(actions) }
    }
}

@Composable
private fun RemoteDialog(tag: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    TvDialog(tag, onClose, Dimens.OnboardingWidth, Dimens.OnboardingCorner, content)

@Composable
private fun ActionPanel(panel: RemotePanel.Actions, onStep: (RemoteStep) -> Unit) {
    val list = panel.page != RemotePage.ACTIONS
    RemotePanelHeader(panel.title, panel.description)
    key(panel.page) {
        val requester = remember { FocusRequester() }
        val initial = remember { panel.focus }
        val state = rememberLazyListState(panel.entries.indexOfFirst { it.tag == initial }.coerceAtLeast(0))
        InitialFocus(requester)
        LazyColumn(
            Modifier
                .testTag(if (list) "remote-action-list" else "remote-action-entries")
                .fillMaxWidth()
                .heightIn(max = if (list) ListHeight else ActionsHeight)
                .focusGroup(),
            state,
            verticalArrangement = Arrangement.spacedBy(if (list) Dimens.DropdownOptionGap else Dimens.OnboardingSpacing),
        ) {
            items(panel.entries, key = { it.tag }) { entry ->
                EntryRow(entry, requester.takeIf { entry.tag == initial }) { onStep(entry.step) }
            }
        }
    }
    RemotePanelFooter(stringResource(if (list) R.string.remote_panel_back else R.string.setup_hint_close)) {
        if (!list) {
            Text(
                panel.code,
                style = TextStyles.RowSecondary,
                color = SygixColors.OnDarkSecondary,
                modifier = Modifier.testTag("remote-key-code").padding(end = Dimens.OnboardingHeaderInsetH),
            )
        }
    }
}

@Composable
private fun EntryRow(entry: RemoteEntry, requester: FocusRequester?, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val colors = rememberPillPaint(focused)
    Row(
        Modifier
            .testTag(entry.tag)
            .fillMaxWidth()
            .tvFocusable(focusRequester = requester, onFocused = { focused = it })
            .tvClickable(onClick = onClick)
            .semantics { selected = entry.checked }
            .focusPill(colors, RoundedCornerShape(Dimens.PillCorner))
            .height(if (entry.app != null) AppRowHeight else Dimens.MenuActionHeight)
            .padding(horizontal = RowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Dimens.DropdownCheck)) {
            if (entry.checked) CheckGlyph(colors.content, Modifier.fillMaxSize().testTag("${entry.tag}-check"))
        }
        Spacer(Modifier.width(Dimens.DropdownCheckGap))
        entry.app?.let {
            AppThumbnail(it)
            Spacer(Modifier.width(AppGap))
        }
        FocusText(
            entry.label,
            style = if (colors.emphasized) TextStyles.RowFocused else TextStyles.Row,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        entry.detail?.let {
            FocusText(it, style = TextStyles.RowState, color = colors.tertiary, maxLines = 1, modifier = Modifier.padding(start = RowGap).testTag("${entry.tag}-detail"))
        }
        if (entry.step is RemoteStep.Open) Chevron(up = false, color = colors.tertiary, modifier = Modifier.size(Dimens.SettingsChevron).rotate(-90f))
    }
}

@Composable
private fun CapturePanel(step: KeyCaptureState, actions: RemoteSettingsActions) {
    if (step is KeyCaptureState.Waiting) {
        RemotePanelHeader(stringResource(R.string.remote_capture_title), stringResource(R.string.remote_capture_description), mascot = true)
        step.notice?.let { RemoteMessage(stringResource(it.title()), stringResource(it.detail()), "remote-capture-message", background = SygixColors.PillRest) }
        Countdown(step.endsAtMs)
        RemotePanelFooter(stringResource(R.string.setup_hint_cancel))
        return
    }
    val kept = step == KeyCaptureState.KeptByTv
    val requester = remember { FocusRequester() }
    InitialFocus(requester)
    RemotePanelHeader(
        stringResource(if (kept) R.string.remote_capture_kept else R.string.remote_capture_none),
        stringResource(if (kept) R.string.remote_capture_kept_detail else R.string.remote_capture_none_detail),
        mascot = true,
    )
    RemotePanelFooter(stringResource(R.string.setup_hint_close)) {
        PanelButtons {
            PanelButton(stringResource(R.string.setup_close), "remote-capture-close", onClick = actions.onBack)
            PanelButton(stringResource(R.string.setup_retry), "remote-capture-retry", requester, onClick = actions.onAdd)
        }
    }
}

@Composable
private fun Countdown(endsAtMs: Long) {
    var left by remember(endsAtMs) { mutableLongStateOf(endsAtMs - SystemClock.uptimeMillis()) }
    val seconds by remember(endsAtMs) { derivedStateOf { ((left + 999) / 1_000).coerceAtLeast(0).toInt() } }
    val requester = remember { FocusRequester() }
    InitialFocus(requester)
    LaunchedEffect(endsAtMs) {
        while (left > 0) withInfiniteAnimationFrameMillis { left = endsAtMs - SystemClock.uptimeMillis() }
    }
    Row(
        Modifier
            .testTag("remote-capture-countdown")
            .tvFocusable(focusRequester = requester)
            .focusable()
            .fillMaxWidth()
            .padding(horizontal = Dimens.OnboardingHeaderInsetH, vertical = CountdownPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).height(CountdownHeight).drawBehind {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(SygixColors.PillSelected, cornerRadius = radius)
                drawRoundRect(SygixColors.OnDark, size = Size(size.width * (left / CaptureMs).coerceIn(0f, 1f), size.height), cornerRadius = radius)
            },
        )
        Text(
            stringResource(R.string.remote_capture_seconds, seconds),
            style = TextStyles.RowState,
            color = SygixColors.OnDark,
            textAlign = TextAlign.End,
            modifier = Modifier.testTag("remote-capture-seconds").width(SecondsWidth),
        )
    }
}

@Composable
private fun ResetPanel(actions: RemoteSettingsActions) {
    val requester = remember { FocusRequester() }
    InitialFocus(requester)
    RemotePanelHeader(stringResource(R.string.remote_reset_title), stringResource(R.string.remote_reset_description))
    RemotePanelFooter(stringResource(R.string.setup_hint_cancel)) {
        PanelButtons {
            PanelButton(stringResource(R.string.setup_cancel), "remote-reset-cancel", requester, onClick = actions.onBack)
            PanelButton(stringResource(R.string.remote_reset_accept), "remote-reset-accept", onClick = actions.onResetAccepted)
        }
    }
}

@Composable
private fun RemotePanelHeader(title: String, description: String, mascot: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.OnboardingHeaderInsetH, vertical = HeaderPadding),
        verticalArrangement = Arrangement.spacedBy(HeaderGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mascot) {
                SetupMascot()
                Spacer(Modifier.width(Dimens.GuideMascotGap))
            }
            Text(title, style = TextStyles.SettingsTitle, color = SygixColors.OnDark, modifier = Modifier.testTag("remote-panel-title"))
        }
        Text(description, style = SygixTypography.bodyMedium, color = SygixColors.OnDarkSecondary, modifier = Modifier.testTag("remote-panel-description"))
    }
}

@Composable
private fun RemotePanelFooter(hint: String, content: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = FooterHeight).padding(start = Dimens.OnboardingHeaderInsetH, top = Dimens.OnboardingFooterTop),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FooterGap),
    ) {
        Text(hint, style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary, modifier = Modifier.weight(1f).testTag("remote-panel-hint"))
        content()
    }
}

@Composable
private fun PanelButtons(content: @Composable RowScope.() -> Unit) {
    val focus = LocalFocusManager.current
    Row(
        Modifier.onKeyEvent { event ->
            val direction = when (event.key) {
                Key.DirectionLeft -> FocusDirection.Left
                Key.DirectionRight -> FocusDirection.Right
                else -> return@onKeyEvent false
            }
            if (event.type == KeyEventType.KeyDown) focus.moveFocus(direction)
            true
        },
        horizontalArrangement = Arrangement.spacedBy(FooterGap),
        content = content,
    )
}

private fun CaptureNotice.title(): Int = when (this) {
    CaptureNotice.VOLUME -> R.string.remote_capture_volume
    CaptureNotice.NAVIGATION -> R.string.remote_capture_navigation
    CaptureNotice.INDISTINCT -> R.string.remote_capture_indistinct
}

private fun CaptureNotice.detail(): Int = when (this) {
    CaptureNotice.VOLUME -> R.string.remote_capture_volume_detail
    CaptureNotice.NAVIGATION -> R.string.remote_capture_navigation_detail
    CaptureNotice.INDISTINCT -> R.string.remote_capture_indistinct_detail
}

private const val CaptureMs = 10_000f
private val ListHeight = 278.dp
private val ActionsHeight = 290.dp
private val AppRowHeight = 44.dp
private val AppGap = 10.dp
private val HeaderPadding = 14.dp
private val HeaderGap = 8.dp
private val FooterHeight = 28.dp
private val FooterGap = 12.dp
private val CountdownPadding = 12.dp
private val CountdownHeight = 4.dp
private val SecondsWidth = 40.dp
