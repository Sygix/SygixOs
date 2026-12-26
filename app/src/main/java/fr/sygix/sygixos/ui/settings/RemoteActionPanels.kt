/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import fr.sygix.sygixos.R
import fr.sygix.sygixos.domain.KeyOrigin
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteDecision
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.TvSource
import fr.sygix.sygixos.model.TvApp

class RemoteTargets(val apps: List<TvApp>, val upNext: Boolean, val sources: List<TvSource>, val functions: List<RemoteAction>)

class RemoteActionPanels(private val labels: RemoteLabels) {
    fun panel(row: RemoteKeyRow, page: RemotePage, from: RemotePage?, targets: RemoteTargets): RemotePanel.Actions {
        val button = row.button
        val active = button.choice
            ?: (button.decision as? RemoteDecision.Run)?.action
            ?: RemoteAction.KeepOriginal.takeIf { button.origin is KeyOrigin.Original }
        val entries = when (page) {
            RemotePage.ACTIONS -> actions(row, active)
            RemotePage.APPS -> targets.apps.map { target(RemoteAction.OpenApp(it.packageName), it.label, active, app = it) }
            RemotePage.SCREENS -> SygixScreen.entries.filter { it != SygixScreen.UP_NEXT || targets.upNext }
                .map { target(RemoteAction.OpenScreen(it), labels.screen(it), active) }
            RemotePage.TV -> targets.functions.map { function(it, active, targets.sources) }
        }
        val opened = entries.firstOrNull { from != null && it.step == RemoteStep.Open(from) }
        return RemotePanel.Actions(
            page = page,
            title = if (page == RemotePage.ACTIONS) row.name.text else labels.text(page.title),
            description = when {
                page == RemotePage.ACTIONS -> labels.text(R.string.remote_panel_description)
                row.name.numbered -> row.name.text
                else -> labels.text(R.string.remote_panel_key, row.name.text)
            },
            code = code(row.key),
            entries = entries,
            focus = (opened ?: entries.firstOrNull { it.checked } ?: entries.firstOrNull())?.tag.orEmpty(),
        )
    }

    private fun code(key: RemoteKey): String {
        val scanCode = key.scanCode ?: return labels.text(R.string.remote_key_code, key.keyCode)
        return labels.text(R.string.remote_key_codes, key.keyCode, scanCode)
    }

    private fun actions(row: RemoteKeyRow, active: RemoteAction?): List<RemoteEntry> = listOfNotNull(
        direct("origin", R.string.remote_action_origin, RemoteAction.KeepOriginal, active, row.original),
        page("app", RemotePage.APPS, active is RemoteAction.OpenApp),
        page("screen", RemotePage.SCREENS, active is RemoteAction.OpenScreen),
        direct("resume", R.string.remote_action_resume, RemoteAction.ResumeWatching, active),
        page("tv", RemotePage.TV, active is RemoteAction.UseTv || active is RemoteAction.OpenInput),
        direct("none", R.string.remote_action_none, RemoteAction.DoNothing, active),
        RemoteEntry("remote-action-forget", labels.text(R.string.remote_action_forget), RemoteStep.Forget).takeIf { row.button.removable },
    )

    private fun direct(tag: String, label: Int, action: RemoteAction, active: RemoteAction?, detail: String? = null) =
        RemoteEntry("remote-action-$tag", labels.text(label), RemoteStep.Choose(action), action == active, detail)

    private fun page(tag: String, page: RemotePage, checked: Boolean) =
        RemoteEntry("remote-action-$tag", labels.text(page.title), RemoteStep.Open(page), checked)

    private fun function(action: RemoteAction, active: RemoteAction?, sources: List<TvSource>): RemoteEntry {
        val source = (action as? RemoteAction.OpenInput)?.let { input -> sources.firstOrNull { it.portId == input.inputId } }
        val label = source?.let(labels::source) ?: (action as? RemoteAction.UseTv)?.let { labels.text(labels.function(it.function)) }.orEmpty()
        return target(action, label, active, detail = source?.let(labels::port))
    }

    private fun target(action: RemoteAction, label: String, active: RemoteAction?, detail: String? = null, app: TvApp? = null) =
        RemoteEntry("remote-target-${action.stored}", label, RemoteStep.Choose(action), action == active, detail, app)
}
