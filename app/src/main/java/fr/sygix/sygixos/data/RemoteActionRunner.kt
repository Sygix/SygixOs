/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import fr.sygix.sygixos.R
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteActions
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.domain.TvSource
import fr.sygix.sygixos.domain.attempt
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class RemoteActionRunner(
    private val context: Context,
    private val launcherIntents: LauncherSystemIntents,
    private val tvIntents: TvIntents,
    tvSources: Flow<TvSourcesState>,
    private val sleep: SleepControl,
    private val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val main: CoroutineDispatcher = Dispatchers.Main,
    private val sourcePanel: () -> Intent? = { null },
) : RemoteActions {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val sources = tvSources.stateIn(scope, SharingStarted.Eagerly, TvSourcesState.Loading)
    private val askedInputs = ConcurrentHashMap.newKeySet<String>()
    private val appLabels = ConcurrentHashMap<String, String>()

    override val changes: Flow<RemoteAction> = merge(inputChanges(), sleep.available.map { RemoteAction.UseTv(TvFunction.SLEEP) })

    fun functions(sources: List<TvSource>): List<RemoteAction> = TvFunction.entries.flatMap { function ->
        listOf(RemoteAction.UseTv(function)) + if (function == TvFunction.SOURCES) sources.filter { it.hdmi }.map { RemoteAction.OpenInput(it.portId) } else emptyList()
    }.filter(::available)

    override fun available(action: RemoteAction): Boolean = when (action) {
        is RemoteAction.OpenApp -> (context.packageManager.launchIntent(action.packageName) != null)
            .also { if (it && !appLabels.containsKey(action.packageName)) appLabel(action.packageName) }
        is RemoteAction.OpenInput -> {
            askedInputs += action.inputId
            val ids = readInputs()
            ids == null || (action.inputId in ids && tvIntents.input(action.inputId) != null)
        }
        is RemoteAction.UseTv -> when (action.function) {
            TvFunction.SLEEP -> sleep.available.value
            TvFunction.PLAY_PAUSE -> true
            TvFunction.MUTE -> !audio.isVolumeFixed
            else -> intent(action.function) != null
        }
        is RemoteAction.OpenScreen, RemoteAction.ResumeWatching, RemoteAction.DoNothing, RemoteAction.KeepOriginal -> true
    }

    suspend fun tryRun(action: RemoteAction): Boolean {
        val work = scope.async(io) { attempt { perform(action) }.getOrDefault(false) }
        return try {
            withTimeoutOrNull(LIMIT_MS) { work.await() } == true
        } finally {
            work.cancel()
        }
    }

    override suspend fun run(action: RemoteAction) {
        if (tryRun(action)) return
        show { it.getString(R.string.upnext_open_error, label(action, it)) }
    }

    suspend fun signalNoEffect() = show { it.getString(R.string.remote_key_without_effect) }

    private suspend fun show(text: (Context) -> String) {
        val message = withContext(io) { text(context.inAppLanguage()) }
        withContext(main) { showMessage(message) }
    }

    private fun perform(action: RemoteAction): Boolean = when (action) {
        is RemoteAction.OpenApp -> start(context.packageManager.launchIntent(action.packageName))
        is RemoteAction.OpenInput -> start(tvIntents.input(source(action.inputId)?.id ?: action.inputId))
        is RemoteAction.OpenScreen, RemoteAction.ResumeWatching -> start(launcherIntents.request(action))
        is RemoteAction.UseTv -> when (action.function) {
            TvFunction.SLEEP -> sleep.sleep()
            TvFunction.PLAY_PAUSE -> playPause()
            TvFunction.MUTE -> mute()
            else -> start(intent(action.function))
        }
        RemoteAction.DoNothing, RemoteAction.KeepOriginal -> true
    }

    private fun intent(function: TvFunction): Intent? = when (function) {
        TvFunction.SETTINGS -> tvIntents.settings()
        TvFunction.SOURCES -> tvIntents.sourcePanel() ?: sourcePanel()?.takeUnless { readInputs()?.isEmpty() == true }
        TvFunction.LIVE_TV -> tvIntents.liveTv()
        TvFunction.ASSISTANT -> tvIntents.assistant()
        TvFunction.SLEEP, TvFunction.PLAY_PAUSE, TvFunction.MUTE -> null
    }

    private fun start(intent: Intent?): Boolean {
        context.startActivity((intent ?: return false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    private fun playPause(): Boolean {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            audio.dispatchMediaKeyEvent(KeyEvent(time, time, action, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0))
        }
        return true
    }

    private fun mute(): Boolean {
        audio.adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
        return true
    }

    private fun inputChanges(): Flow<RemoteAction> = flow {
        var known: Set<String>? = null
        sources.collect { state ->
            val ids = ids(state) ?: return@collect
            val previous = known
            known = ids
            val changed = if (previous == null) askedInputs - ids else (previous - ids) + (ids - previous)
            changed.forEach { emit(RemoteAction.OpenInput(it)) }
            if ((previous?.isEmpty() ?: false) != ids.isEmpty()) emit(RemoteAction.UseTv(TvFunction.SOURCES))
        }
    }

    private fun readInputs(): Set<String>? = ids(sources.value)

    private fun ids(state: TvSourcesState): Set<String>? =
        (state as? TvSourcesState.Ready)?.sources?.flatMapTo(mutableSetOf()) { listOf(it.portId, it.id) }

    private fun source(inputId: String): TvSource? =
        (sources.value as? TvSourcesState.Ready)?.sources?.firstOrNull { it.portId == inputId || it.id == inputId }

    private fun label(action: RemoteAction, texts: Context): String = when (action) {
        is RemoteAction.OpenApp -> appLabel(action.packageName) ?: texts.getString(R.string.unknown_app)
        is RemoteAction.OpenInput -> source(action.inputId)?.label(texts.resources) ?: texts.getString(R.string.tv_function_sources)
        is RemoteAction.UseTv -> texts.getString(when (action.function) {
            TvFunction.SETTINGS -> R.string.tv_function_settings
            TvFunction.SOURCES -> R.string.tv_function_sources
            TvFunction.LIVE_TV -> R.string.tv_function_live_tv
            TvFunction.SLEEP -> R.string.tv_function_sleep
            TvFunction.PLAY_PAUSE -> R.string.tv_function_play_pause
            TvFunction.MUTE -> R.string.tv_function_mute
            TvFunction.ASSISTANT -> R.string.tv_function_assistant
        })
        else -> appLabel(context.packageName) ?: texts.getString(R.string.unknown_app)
    }

    private fun appLabel(packageName: String): String? {
        val label = context.packageManager.run { runCatching { getApplicationLabel(getApplicationInfo(packageName, 0)).toString() }.getOrNull() }
        if (label != null && label != packageName) appLabels[packageName] = label
        return appLabels[packageName]
    }

    private companion object {
        const val LIMIT_MS = 3_000L
    }
}
