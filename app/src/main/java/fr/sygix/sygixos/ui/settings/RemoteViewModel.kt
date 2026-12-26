/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.sygixos.AppGraph
import fr.sygix.sygixos.data.KeyApp
import fr.sygix.sygixos.data.TvSourcesState
import fr.sygix.sygixos.domain.KeyCapture
import fr.sygix.sygixos.domain.KeyCaptureState
import fr.sygix.sygixos.domain.KeyOrigin
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteButton
import fr.sygix.sygixos.domain.RemoteButtonsState
import fr.sygix.sygixos.domain.RemoteChoices
import fr.sygix.sygixos.domain.RemoteDecision
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.domain.TvSource
import fr.sygix.sygixos.domain.attempt
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.home.SetupAction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RemoteSignals(
    val system: StateFlow<LauncherSystemState>,
    val buttons: StateFlow<RemoteButtonsState?>,
    val helper: StateFlow<RemoteKeysState>,
    val otherApps: StateFlow<List<KeyApp>?>,
    val gamepads: StateFlow<Set<Int>>,
    val apps: Flow<List<TvApp>>,
    val upNextVisible: Flow<Boolean>,
    val tvSources: Flow<TvSourcesState>,
)

class RemoteViewModel(
    private val signals: RemoteSignals,
    private val choices: RemoteChoices,
    private val capture: KeyCapture,
    private val labels: () -> RemoteLabels,
    private val systemActions: LauncherSystemActions,
    private val tvFunctions: (List<TvSource>) -> List<RemoteAction>,
    private val activateService: suspend () -> Boolean,
    io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private class Access(val system: LauncherSystemState, val setup: RemoteSetup?, val paused: Boolean)
    private class Content(val access: Access, val pane: RemoteKeysPane, val labels: RemoteLabels, val targets: RemoteTargets, val visit: Long)
    private class Write(val row: String, val run: suspend RemoteChoices.() -> Unit)

    private sealed interface Open {
        data object Capture : Open
        data object Reset : Open
        data class Key(val key: RemoteKey, val page: RemotePage = RemotePage.ACTIONS, val from: RemotePage? = null) : Open
    }

    private val activation = MutableStateFlow(ServiceActivation.IDLE)
    private val visit = MutableStateFlow(0L)
    private val open = MutableStateFlow<Open?>(null)
    private val failedWrite = MutableStateFlow<Write?>(null)
    private val focus = RemoteFocus()
    private var capturing: Job? = null

    private val access = combine(signals.system, signals.helper, signals.gamepads, activation) { system, helper, gamepads, activation ->
        val filtered = system.defaultLauncher.snapshot?.effective == true
        Access(system, remoteSetup(system, helper, activation), paused = filtered && gamepads.isNotEmpty())
    }

    private val targets = combine(
        flow { emit(labels()) },
        signals.apps.onStart { emit(emptyList()) },
        signals.upNextVisible.onStart { emit(true) },
        signals.tvSources.onStart { emit(TvSourcesState.Loading) },
        signals.system.map { it.accessibility }.distinctUntilChanged(),
    ) { labels, apps, upNext, inputs, _ ->
        val sources = (inputs as? TvSourcesState.Ready)?.sources.orEmpty()
        labels to RemoteTargets(apps.distinctBy { it.packageName }.sortedWith(compareBy(labels.alphabetical) { it.label }), upNext, sources, tvFunctions(sources))
    }

    private val content = combine(access, signals.buttons, signals.otherApps, targets, visit) { access, buttons, otherApps, (labels, targets), visit ->
        val otherApp = otherApps?.firstOrNull()?.label
        val pane = RemoteKeysPane(
            setup = access.setup,
            paused = access.paused,
            otherApp = otherApp?.takeIf { buttons?.buttons.orEmpty().values.any { it.origin is KeyOrigin.LeftToOtherApp } },
            rows = buttons?.let { rows(labels, it.buttons, otherApp, targets.sources) },
            readFailed = buttons?.choicesRead == false,
        )
        Content(access, pane, labels, targets, visit)
    }.flowOn(io)

    val state: StateFlow<RemoteState> = combine(content, open, capture.state, failedWrite) { content, open, step, failed ->
        val system = content.access.system
        val shown = RemoteState(
            items = content.pane.items(writeFailed = failed != null),
            panel = open?.let { panel(it, step, content) },
            covered = system.guideShown,
        )
        shown.copy(refocus = focus.follow(shown.focusOrder, content.visit, system.settingsFocus, free = shown.panel == null))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), RemoteState())

    val actions = RemoteSettingsActions(
        onEnter = ::enter,
        onLeave = ::leave,
        onFocused = focus::onFocused,
        onSetup = ::setUp,
        onRetry = ::retry,
        onAdd = ::startCapture,
        onKey = { open.value = Open.Key(it) },
        onReset = { open.value = Open.Reset },
        onResetAccepted = { close(); save(RemoteItem.Reset.key) { restoreAll() } },
        onStep = ::step,
        onBack = ::back,
    )

    private fun enter() {
        focus.clear()
        activation.value = ServiceActivation.IDLE
        failedWrite.value = null
        visit.update { it + 1 }
    }

    private fun leave() {
        capturing?.cancel()
        if (open.value == Open.Capture) capture.stop()
        open.value = null
    }

    private fun setUp(step: RemoteSetupStep) = when (step) {
        RemoteSetupStep.SET_UP_TSUYU -> systemActions.setUpTsuyu()
        RemoteSetupStep.OPEN_ACCESSIBILITY -> systemActions.setup(SetupAction.HOME_KEY)
        RemoteSetupStep.ENABLE_SERVICE -> enableService()
        RemoteSetupStep.NONE -> Unit
    }

    private fun enableService() {
        if (activation.value == ServiceActivation.RUNNING) return
        activation.value = ServiceActivation.RUNNING
        viewModelScope.launch {
            val enabled = attempt { activateService() }.getOrDefault(false)
            activation.value = if (enabled) ServiceActivation.IDLE else ServiceActivation.FAILED
        }
    }

    private fun retry() {
        val write = failedWrite.value ?: return choices.readAgain()
        save(write.row, write.run)
    }

    private fun startCapture() {
        capturing?.cancel()
        open.value = Open.Capture
        capturing = viewModelScope.launch {
            capture.start()
            when (val end = capture.state.first { it is KeyCaptureState.Captured || it == KeyCaptureState.Off }) {
                is KeyCaptureState.Captured -> {
                    val current = signals.buttons.filterNotNull().first()
                    val key = current.lineOf(end.key)
                    open.value = Open.Key(key)
                    capture.stop()
                    if (key !in current.buttons) save(RemoteItem.keyOf(key)) { add(key) }
                }
                else -> close()
            }
        }
    }

    private fun step(step: RemoteStep) {
        val current = open.value as? Open.Key ?: return
        val row = RemoteItem.keyOf(current.key)
        when (step) {
            is RemoteStep.Open -> open.value = Open.Key(current.key, step.page)
            is RemoteStep.Choose -> { close(); save(row) { choose(current.key, step.action) } }
            RemoteStep.Forget -> { close(); save(row) { remove(current.key) } }
        }
    }

    private fun back() {
        val current = open.value
        if (current is Open.Key && current.page != RemotePage.ACTIONS) open.value = Open.Key(current.key, from = current.page) else close()
    }

    private fun close() {
        val current = open.value ?: return
        capturing?.cancel()
        if (current == Open.Capture) capture.stop()
        focus.ask(
            when (current) {
                Open.Capture -> RemoteItem.Add.key
                Open.Reset -> RemoteItem.Reset.key
                is Open.Key -> RemoteItem.keyOf(current.key)
            },
        )
        open.value = null
    }

    private fun save(row: String, run: suspend RemoteChoices.() -> Unit) {
        viewModelScope.launch {
            val saved = attempt { choices.run() }.isSuccess
            if (saved && failedWrite.value == null) return@launch
            focus.ask(if (saved) row else RemoteItem.Retry.key)
            failedWrite.value = if (saved) null else Write(row, run)
        }
    }

    private fun rows(labels: RemoteLabels, buttons: Map<RemoteKey, RemoteButton>, otherApp: String?, sources: List<TvSource>): List<RemoteKeyRow> = buttons
        .map { (key, button) -> RemoteKeyRow(key, labels.name(key), labels.detail(button, otherApp, sources), labels.originalName(button.origin), button) }
        .sortedWith(compareByDescending<RemoteKeyRow> { it.button.targetMissing || it.button.decision == RemoteDecision.NoEffect }
            .thenBy(labels.alphabetical) { it.name.text }.thenBy { it.key.keyCode })

    private fun panel(open: Open, step: KeyCaptureState, content: Content): RemotePanel? = when (open) {
        Open.Capture -> RemotePanel.Capture(step).takeUnless { step == KeyCaptureState.Off || step is KeyCaptureState.Captured }
        Open.Reset -> RemotePanel.Reset
        is Open.Key -> {
            val row = content.pane.rows?.firstOrNull { it.key == open.key } ?: RemoteKeyRow(open.key, content.labels.name(open.key), detail = "", original = null, NewButton)
            RemoteActionPanels(content.labels).panel(row, open.page, open.from, content.targets)
        }
    }

    private companion object {
        val NewButton = RemoteButton(null, KeyOrigin.Original(null), RemoteDecision.LeaveToTv, targetMissing = false, removable = false)
    }
}

fun remoteViewModel(graph: AppGraph, system: StateFlow<LauncherSystemState>, systemActions: LauncherSystemActions) = RemoteViewModel(
    signals = RemoteSignals(
        system = system,
        buttons = graph.remoteButtons.state,
        helper = graph.remoteKeysLink.state,
        otherApps = graph.otherKeyApps,
        gamepads = graph.gamepads,
        apps = graph.appCatalogRepository.allApps,
        upNextVisible = graph.appCatalogRepository.upNextVisible,
        tvSources = graph.tvSources.state,
    ),
    choices = graph.remoteButtonStore,
    capture = graph.keyCapture,
    labels = { RemoteLabels(graph.context, graph.knownKeys) },
    systemActions = systemActions,
    tvFunctions = graph.remoteActions::functions,
    activateService = graph.defaultLauncherController::activateService,
)
