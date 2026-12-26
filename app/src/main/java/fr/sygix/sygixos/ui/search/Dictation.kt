/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.core.designsystem.tryRequestFocus
import fr.sygix.sygixos.domain.VoiceFailure
import fr.sygix.sygixos.domain.VoiceInput
import fr.sygix.sygixos.domain.VoiceState

internal val LocalVoiceInput = staticCompositionLocalOf<VoiceInput?> { null }

@Composable
internal fun rememberDictation(search: SearchState): Dictation? {
    val voice = LocalVoiceInput.current
    val usable = remember(voice) { voice?.takeIf(VoiceInput::available) }
    return remember(usable, search) { usable?.let { Dictation(it, search) } }
}

@Stable
class Dictation internal constructor(private val voice: VoiceInput, private val search: SearchState) {
    val mic = FocusRequester()
    var state by mutableStateOf<VoiceState>(VoiceState.Ended())
        private set
    var wanted by mutableStateOf(false)
        private set
    var onMic by mutableStateOf(false)
        internal set
    private var keyTaken = false

    val listening: Boolean get() = state !is VoiceState.Ended

    fun toggle(): Boolean {
        if (stop()) return true
        wanted = true
        wanted = mic.tryRequestFocus()
        return wanted
    }

    fun start() {
        wanted = false
        search.write("")
        voice.start(::onState)
    }

    fun refuse() {
        wanted = false
        state = VoiceState.Ended(failure = VoiceFailure.NOT_ALLOWED)
    }

    fun pause() {
        if (listening) voice.stop()
    }

    fun stop(): Boolean {
        val active = wanted || listening
        wanted = false
        pause()
        return active
    }

    fun onBack(): Boolean {
        dismissMessage()
        return stop() || search.onBack()
    }

    fun onKey(event: KeyEvent): Boolean {
        val down = event.type == KeyEventType.KeyDown
        if (down) dismissMessage()
        if (event.key != Key.Search) return false
        if (down && event.nativeKeyEvent.repeatCount == 0) keyTaken = toggle()
        return keyTaken
    }

    private fun dismissMessage() {
        if (!listening) state = VoiceState.Ended()
    }

    private fun onState(next: VoiceState) {
        state = next
        if (next.text.isNotEmpty()) search.write(next.text)
    }
}

internal fun Modifier.dictationKeys(dictation: Dictation?): Modifier = if (dictation == null) this else onPreviewKeyEvent(dictation::onKey)
