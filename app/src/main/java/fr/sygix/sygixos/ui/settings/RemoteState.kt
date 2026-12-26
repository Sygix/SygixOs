/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.annotation.StringRes
import fr.sygix.sygixos.R
import fr.sygix.sygixos.domain.KeyCaptureState
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteButton
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.model.SystemControlState
import fr.sygix.sygixos.model.TsuyuState
import fr.sygix.sygixos.model.TvApp

val RemoteKey.id: String get() = listOfNotNull(keyCode, scanCode).joinToString("-")

enum class ServiceActivation { IDLE, RUNNING, FAILED }

enum class RemoteSetupStep { SET_UP_TSUYU, ENABLE_SERVICE, OPEN_ACCESSIBILITY, NONE }

data class RemoteSetup(
    @StringRes val label: Int,
    @StringRes val state: Int,
    @StringRes val detail: Int?,
    val step: RemoteSetupStep,
    @StringRes val text: Int? = null,
    @StringRes val locked: Int? = null,
)

fun remoteSetup(system: LauncherSystemState, helper: RemoteKeysState, activation: ServiceActivation): RemoteSetup? {
    val launcher = system.defaultLauncher
    val unavailable = RemoteSetup(
        R.string.remote_enable, R.string.setup_state_unavailable, R.string.remote_tv_unavailable, RemoteSetupStep.NONE,
        locked = R.string.setup_state_unavailable_tv,
    )
    return when {
        helper == RemoteKeysState.UNAVAILABLE -> unavailable
        launcher.tsuyu.active -> serviceSetup(system.accessibility, activation)
        launcher.tsuyuState == TsuyuState.UNAVAILABLE_TV -> unavailable
        else -> RemoteSetup(
            tsuyuLabel(launcher.tsuyuState), R.string.setup_state_todo, R.string.remote_tsuyu_detail, RemoteSetupStep.SET_UP_TSUYU,
            text = R.string.remote_tsuyu_text, locked = R.string.remote_needs_tsuyu,
        )
    }
}

private fun tsuyuLabel(state: TsuyuState): Int = when (state) {
    TsuyuState.OUTDATED -> R.string.remote_tsuyu_update
    TsuyuState.STOPPED -> R.string.remote_tsuyu_start
    TsuyuState.UNAUTHORIZED -> R.string.remote_tsuyu_authorize
    else -> R.string.remote_tsuyu_install
}

private fun serviceSetup(service: SystemControlState, activation: ServiceActivation): RemoteSetup? {
    fun row(@StringRes state: Int, @StringRes detail: Int?, step: RemoteSetupStep) =
        RemoteSetup(R.string.remote_enable, state, detail, step, text = R.string.remote_enable_text)
    return when {
        service == SystemControlState.ACTIVE -> null
        activation == ServiceActivation.RUNNING || service == SystemControlState.PENDING -> row(R.string.setup_state_pending, null, RemoteSetupStep.NONE)
        activation == ServiceActivation.FAILED ->
            if (service == SystemControlState.UNAVAILABLE) row(R.string.setup_state_unavailable, R.string.setup_manual_home_unavailable, RemoteSetupStep.NONE)
            else row(R.string.setup_state_failed, R.string.remote_enable_failed, RemoteSetupStep.OPEN_ACCESSIBILITY)
        service == SystemControlState.BLOCKED -> row(R.string.setup_state_blocked, R.string.remote_enable_detail, RemoteSetupStep.ENABLE_SERVICE)
        else -> row(R.string.setup_state_todo, R.string.remote_enable_detail, RemoteSetupStep.ENABLE_SERVICE)
    }
}

data class RemoteKeyRow(val key: RemoteKey, val name: RemoteKeyName, val detail: String, val original: String?, val button: RemoteButton)

sealed class RemoteItem(val key: String, val focusable: Boolean = true) {
    data object Paused : RemoteItem("paused", focusable = false)
    data class OtherApp(val name: String) : RemoteItem("other-app", focusable = false)
    data class Setup(val setup: RemoteSetup) : RemoteItem("setup")
    data class SetupText(@StringRes val text: Int) : RemoteItem("setup-text", focusable = false)
    data class AddLocked(@StringRes val reason: Int) : RemoteItem("add-locked", focusable = false)
    data class Failure(val reading: Boolean) : RemoteItem("failure", focusable = false)
    data object Retry : RemoteItem("retry")
    data object Add : RemoteItem("add")
    data class Hint(val loading: Boolean) : RemoteItem("hint", focusable = false)
    data class Key(val row: RemoteKeyRow) : RemoteItem(keyOf(row.key))
    data object Reset : RemoteItem("reset")
    data object Reserved : RemoteItem("reserved", focusable = false)

    companion object {
        fun keyOf(key: RemoteKey): String = "key:${key.id}"
    }
}

data class RemoteKeysPane(
    val setup: RemoteSetup? = null,
    val paused: Boolean = false,
    val otherApp: String? = null,
    val rows: List<RemoteKeyRow>? = null,
    val readFailed: Boolean = false,
) {
    fun items(writeFailed: Boolean): List<RemoteItem> = buildList {
        if (setup != null) {
            add(RemoteItem.Setup(setup))
            setup.text?.let { add(RemoteItem.SetupText(it)) }
            setup.locked?.let { add(RemoteItem.AddLocked(it)) }
            return@buildList
        }
        if (paused) add(RemoteItem.Paused)
        if (otherApp != null) add(RemoteItem.OtherApp(otherApp))
        if (readFailed || writeFailed) {
            add(RemoteItem.Failure(readFailed))
            add(RemoteItem.Retry)
        }
        if (readFailed) return@buildList
        add(RemoteItem.Add)
        if (rows.isNullOrEmpty()) add(RemoteItem.Hint(loading = rows == null))
        rows?.forEach { add(RemoteItem.Key(it)) }
        if (rows.orEmpty().any { it.button.choice != null }) add(RemoteItem.Reset)
        if (!rows.isNullOrEmpty()) add(RemoteItem.Reserved)
    }
}

enum class RemotePage(@StringRes val title: Int) {
    ACTIONS(R.string.remote_title),
    APPS(R.string.remote_action_app),
    SCREENS(R.string.remote_action_screen),
    TV(R.string.remote_action_tv),
}

sealed interface RemoteStep {
    data class Open(val page: RemotePage) : RemoteStep
    data class Choose(val action: RemoteAction) : RemoteStep
    data object Forget : RemoteStep
}

data class RemoteEntry(
    val tag: String,
    val label: String,
    val step: RemoteStep,
    val checked: Boolean = false,
    val detail: String? = null,
    val app: TvApp? = null,
)

sealed interface RemotePanel {
    data class Capture(val step: KeyCaptureState) : RemotePanel
    data object Reset : RemotePanel
    data class Actions(
        val page: RemotePage,
        val title: String,
        val description: String,
        val code: String,
        val entries: List<RemoteEntry>,
        val focus: String,
    ) : RemotePanel
}

data class RemoteState(
    val items: List<RemoteItem> = RemoteKeysPane().items(writeFailed = false),
    val panel: RemotePanel? = null,
    val refocus: RemoteRefocus? = null,
    val covered: Boolean = false,
) {
    val focusOrder: List<String> by lazy { items.filter { it.focusable }.map { it.key } }
    val messages: Int by lazy { items.takeWhile { !it.focusable }.size }
}

class RemoteSettingsActions(
    val onEnter: () -> Unit = {},
    val onLeave: () -> Unit = {},
    val onFocused: (String) -> Unit = {},
    val onSetup: (RemoteSetupStep) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onKey: (RemoteKey) -> Unit = {},
    val onReset: () -> Unit = {},
    val onResetAccepted: () -> Unit = {},
    val onStep: (RemoteStep) -> Unit = {},
    val onBack: () -> Unit = {},
)
