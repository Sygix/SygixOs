/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.*
import fr.sygix.sygixos.tracking.*

internal fun trackingFailureLabel(failure: TrackingFailure): Int = when (failure) {
    TrackingFailure.NETWORK -> R.string.tracking_error_network
    TrackingFailure.CONFIGURATION -> R.string.tracking_error_configuration
    TrackingFailure.ACCESS -> R.string.tracking_error_access
    TrackingFailure.RECONNECT -> R.string.tracking_error_reconnect
    TrackingFailure.STORAGE -> R.string.tracking_error_storage
    TrackingFailure.INCOMPLETE -> R.string.tracking_error_incomplete
    TrackingFailure.PROTOCOL -> R.string.tracking_error_protocol
}

internal fun trackingStateLabel(state: TrackingState): Int = when {
    state.failure.requiresReconnection -> R.string.tracking_reconnect
    state.failure == TrackingFailure.STORAGE -> R.string.tracking_error_storage
    state.pendingCount > 0 -> R.string.tracking_saved_pending
    state.loading -> R.string.tracking_loading
    state.failure != null -> trackingFailureLabel(state.failure)
    state.reserveIncomplete -> R.string.tracking_error_incomplete
    state.contents.isEmpty() -> R.string.tracking_empty
    else -> R.string.tracking_ready
}

internal fun trackingIndicatorLabel(failure: TrackingFailure): Int =
    if (failure.requiresReconnection) R.string.tracking_reconnect else trackingFailureLabel(failure)

internal fun trackingStatusDetailLabel(state: TrackingState): Int? = state.failure?.let(::trackingFailureLabel)
    ?.takeUnless { it == trackingStateLabel(state) }

@Composable
internal fun TrackingSettingsContent(state: TrackingUiState, viewModel: TrackingViewModel, enabled: Boolean, first: FocusRequester) {
    var choosingProvider by remember { mutableStateOf(false) }
    var returnToConnect by remember { mutableStateOf(false) }
    val connectFocus = remember { FocusRequester() }
    val lockedProviderFocus = remember { FocusRequester() }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    LaunchedEffect(locale) { viewModel.displayLocale(locale) }
    LaunchedEffect(state.tracking.hasSession) { if (state.tracking.hasSession) returnToConnect = false }
    LaunchedEffect(state.tracking.hasSession, enabled, state.providerSaving) {
        if (enabled && !state.providerSaving) requestAfterFrames { (if (!state.tracking.hasSession && returnToConnect) connectFocus else first).tryRequestFocus() }
    }
    SettingsPaneScaffold("tracking-settings", { SettingsHeader(R.string.tracking_title, R.string.tracking_description) }) {
        val provider = TrackingProviderKind.fromId(state.providerId) ?: TrackingProviderKind.BETASERIES
        ChoicePreferenceRow(
            label = stringResource(R.string.tracking_provider),
            value = if (state.providerSaving) stringResource(R.string.tracking_loading) else provider.displayName,
            tag = "tracking-provider",
            enabled = enabled,
            open = choosingProvider,
            onOpenChange = { choosingProvider = it && !state.providerSaving },
            onSelect = { viewModel.selectProvider(it.id) },
            focusRequester = if (state.tracking.hasSession) lockedProviderFocus else first,
            detail = if (state.tracking.hasSession) stringResource(R.string.tracking_provider_locked) else null,
            locked = state.tracking.hasSession,
            closeOnStop = true,
            onFocused = { if (it) returnToConnect = false },
        ) { close, select ->
            SettingsChoiceDropdown(TrackingProviderKind.entries, provider, "tracking-provider", { it.id }, { it.displayName }, close, select)
        }
        if (!state.tracking.hasSession) {
            TrackingRow(stringResource(R.string.tracking_connect), "tracking-connect", enabled && !state.providerSaving, connectFocus,
                onFocused = { if (it) returnToConnect = true }, onClick = viewModel::connect)
            state.tracking.failure?.let { Text(stringResource(trackingFailureLabel(it)), style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary) }
        } else {
            state.tracking.account?.let { Text(it.name, style = TextStyles.MenuTitle, color = SygixColors.OnDark) }
            val status = trackingStateLabel(state.tracking)
            Text(stringResource(status), style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary)
            trackingStatusDetailLabel(state.tracking)?.let { Text(stringResource(it), style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary) }
            if (state.tracking.account == null && state.tracking.failure != null && state.tracking.failure != TrackingFailure.ACCESS) {
                Text(stringResource(R.string.tracking_session_retained), style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary)
            }
            val action = when {
                state.tracking.failure.requiresReconnection -> R.string.tracking_reconnect
                state.tracking.failure != null -> R.string.tracking_retry
                else -> R.string.tracking_sync
            }
            TrackingRow(stringResource(action), "tracking-sync", enabled, first) {
                viewModel.synchronize()
            }
            var choosingCountry by remember { mutableStateOf(false) }
            ChoicePreferenceRow(
                label = stringResource(R.string.tracking_country),
                value = state.countries.firstOrNull { it.code == (state.country ?: state.countryProposed) }?.label ?: stringResource(R.string.tracking_country_proposed),
                tag = "tracking-country",
                enabled = enabled,
                open = choosingCountry,
                onOpenChange = { choosingCountry = it },
                onSelect = viewModel::confirmCountry,
                closeOnStop = true,
            ) { close, select -> TrackingCountryDropdown(state, close, select) }
            TrackingRow(stringResource(R.string.tracking_disconnect), "tracking-disconnect", enabled, onClick = viewModel::disconnect)
        }
        if (state.tracking.revocationUnconfirmed) Text(stringResource(R.string.tracking_revocation_unconfirmed), style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary)
        Text(stringResource(if (provider == TrackingProviderKind.TRAKT) R.string.tracking_attribution_trakt else R.string.tracking_attribution), style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary, modifier = Modifier.padding(top = Dimens.MenuPadding).testTag("tracking-attribution"))
    }
}

@Composable
internal fun TrackingRow(label: String, tag: String, enabled: Boolean = true, requester: FocusRequester? = null, onFocused: (Boolean) -> Unit = {}, onClick: () -> Unit) {
    PreferenceRow(label, enabled, onClick, Modifier.testTag(tag), focusRequester = requester, onFocused = onFocused, trailing = {})
}

@Composable
private fun TrackingCountryDropdown(state: TrackingUiState, onClose: () -> Unit, onSelect: (String) -> Unit) {
    val countries = state.countries
    val selected = countries.indexOfFirst { it.code == (state.country ?: state.countryProposed) }.coerceAtLeast(0)
    val list = rememberLazyListState(selected)
    val requesters = remember(countries) { countries.map { FocusRequester() } }
    TvPopup("tracking-country-list", onClose, width = Dimens.TrackingCountryWidth, offset = 0.dp, insetEnd = 0.dp) {
        LazyColumn(Modifier.heightIn(max = Dimens.TrackingCountryHeight).padding(Dimens.DropdownPadding), state = list) {
            itemsIndexed(countries, key = { _, country -> country.code }) { index, country ->
                Box(Modifier.focusEdges(index == 0, index == countries.lastIndex)) {
                    TrackingRow(country.label, "tracking-country-${country.code}", requester = requesters[index]) { onSelect(country.code) }
                }
            }
        }
        requesters.getOrNull(selected)?.let { InitialFocus(it) }
    }
}

internal data class TrackingModalAction(val key: String, val label: String, val click: () -> Unit)

@Composable
internal fun TrackingModal(title: String, tag: String, actions: List<TrackingModalAction>, onClose: () -> Unit, initial: Int = 0, onFocusedAction: (String) -> Unit = {}, focusFallbackKey: String? = null, focusModel: TrackingFocusViewModel, loading: Boolean = false,
    header: (@Composable () -> Unit)? = null, body: @Composable ColumnScope.() -> Unit = {}) {
    val index = initial.coerceIn(0, actions.lastIndex.coerceAtLeast(0))
    val list = rememberLazyListState(index)
    val keys = actions.map { it.key }
    val requesters = remember(tag, keys) { keys.associateWith { FocusRequester() } }
    val focusedKey by focusModel.panelFocus.collectAsState()
    LaunchedEffect(tag, keys, loading) { focusModel.panelActions(tag, keys, index, focusFallbackKey, loading) }
    TvDialog(tag, onClose) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.OnboardingSpacing)) {
            if (header != null) header() else Text(title, style = TextStyles.MenuTitle, color = SygixColors.OnDark)
            body()
            LazyColumn(Modifier.heightIn(max = Dimens.TrackingListHeight), state = list) {
                itemsIndexed(actions, key = { _, action -> action.key }) { i, action ->
                    Box(Modifier.focusEdges(i == 0, i == actions.lastIndex)) {
                        TrackingRow(action.label, action.key, requester = requesters[action.key], onFocused = { if (it && focusModel.panelFocused(action.key, keys)) onFocusedAction(action.key) }, onClick = action.click)
                    }
                }
            }
        }
        LaunchedEffect(tag, keys, focusedKey) {
            val targetIndex = keys.indexOf(focusedKey)
            if (targetIndex >= 0) {
                list.scrollToItem(targetIndex)
                if (requestAfterFrames { requesters[focusedKey]?.tryRequestFocus() == true }) focusModel.panelRestored(focusedKey)
            }
        }
    }
}
