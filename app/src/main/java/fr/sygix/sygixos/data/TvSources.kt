/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.res.Resources
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import fr.sygix.sygixos.R
import fr.sygix.sygixos.domain.TvInput
import fr.sygix.sygixos.domain.TvSource
import fr.sygix.sygixos.domain.tvSources
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

fun TvSource.label(resources: Resources): String = name ?: numbered(resources)

fun TvSource.port(resources: Resources): String? =
    (portName ?: numbered(resources).takeIf { hdmi })?.takeIf { it != label(resources) }

private fun TvSource.numbered(resources: Resources): String =
    resources.getString(if (hdmi) R.string.tv_source_hdmi else R.string.tv_source_other, rank)

sealed interface TvSourcesState {
    data object Loading : TvSourcesState
    data object Failed : TvSourcesState
    data class Ready(val liveTv: Boolean, val sources: List<TvSource>) : TvSourcesState
}

class TvSources internal constructor(
    private val read: () -> List<TvInput>,
    private val changes: Flow<Unit>,
    private val liveTv: () -> Boolean,
    private val queries: ProviderQueries,
) {
    constructor(context: Context, liveTv: () -> Boolean) : this(AndroidTvInputs(context), liveTv, shared)

    internal constructor(inputs: AndroidTvInputs, liveTv: () -> Boolean, queries: ProviderQueries) :
        this(inputs::read, inputs.changes, liveTv, queries)

    val state: Flow<TvSourcesState> = flow {
        emit(TvSourcesState.Loading)
        var listed = false
        merge(flowOf(Unit), changes).conflate().collect {
            queries.run(READ_LIMIT_MS) { TvSourcesState.Ready(liveTv(), tvSources(read())) }
                .onSuccess {
                    listed = true
                    emit(it)
                }
                .onFailure { if (!listed) emit(TvSourcesState.Failed) }
        }
    }.distinctUntilChanged()

    private companion object {
        const val READ_LIMIT_MS = 3_000L
        const val THREADS = 2
        val shared = ProviderQueries(ArtworkScheduler(parallelism = THREADS, capacity = 4, executors = ArtworkExecutors.threads(THREADS)))
    }
}

internal class AndroidTvInputs(private val context: Context, dispatcher: CoroutineDispatcher = Dispatchers.IO) {

    val changes: Flow<Unit> = callbackFlow {
        val manager = manager()
        val callback = object : TvInputManager.TvInputCallback() {
            override fun onInputAdded(inputId: String) { trySend(Unit) }
            override fun onInputRemoved(inputId: String) { trySend(Unit) }
            override fun onInputUpdated(inputId: String) { trySend(Unit) }
            override fun onTvInputInfoUpdated(inputInfo: TvInputInfo) { trySend(Unit) }
        }
        runCatching { manager?.registerCallback(callback, Handler(Looper.getMainLooper())) }
        launch { context.contentResolver.changes(userSettings.map(Settings.Secure::getUriFor)).collect { send(it) } }
        awaitClose { runCatching { manager?.unregisterCallback(callback) } }
    }.flowOn(dispatcher)

    fun read(): List<TvInput> = manager()?.tvInputList.orEmpty().filter { it.isPassthroughInput }.map { input ->
        TvInput(
            id = input.id,
            hdmi = input.type == TvInputInfo.TYPE_HDMI,
            portId = input.parentId,
            hidden = runCatching { input.isHidden(context) }.getOrDefault(false),
            customName = text { input.loadCustomLabel(context) },
            name = text { input.loadLabel(context) },
        )
    }

    private fun manager() = context.getSystemService(TvInputManager::class.java)

    private fun text(load: () -> CharSequence?): String? =
        runCatching { load()?.toString()?.trim() }.getOrNull()?.ifEmpty { null }

    private companion object {
        val userSettings = listOf("tv_input_hidden_inputs", "tv_input_custom_labels")
    }
}
