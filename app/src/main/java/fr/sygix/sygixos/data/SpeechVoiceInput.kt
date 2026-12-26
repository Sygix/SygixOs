/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import fr.sygix.sygixos.domain.VoiceFailure
import fr.sygix.sygixos.domain.VoiceInput
import fr.sygix.sygixos.domain.VoiceState
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SpeechVoiceInput(private val context: Context, private val scope: CoroutineScope) : VoiceInput {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val language = AndroidAppLanguageGateway(context)
    private var current: Listening? = null

    override fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    override fun start(onState: (VoiceState) -> Unit) {
        stop()
        Listening(onState).also { current = it }.begin()
    }

    override fun stop() {
        current?.end(null)
    }

    private inner class Listening(private val onState: (VoiceState) -> Unit) : RecognitionListener {
        private val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        private val silence = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE).build()
        private val limit = scope.launch {
            delay(Limit)
            end(if (ready) VoiceFailure.NOTHING_HEARD else VoiceFailure.NO_ANSWER)
        }
        private var ready = false
        private var text = ""

        fun begin() {
            onState(VoiceState.Starting)
            runCatching {
                audio.requestAudioFocus(silence)
                recognizer.setRecognitionListener(this)
                recognizer.startListening(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.spoken())
                        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true),
                )
            }.onFailure { end(VoiceFailure.NO_ANSWER) }
        }

        fun end(failure: VoiceFailure?) {
            if (current !== this) return
            current = null
            limit.cancel()
            recognizer.destroy()
            audio.abandonAudioFocusRequest(silence)
            onState(VoiceState.Ended(text, failure.takeIf { text.isEmpty() }))
        }

        override fun onReadyForSpeech(params: Bundle?) {
            ready = true
            tell()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            hear(partialResults)
            tell()
        }

        override fun onResults(results: Bundle?) {
            hear(results)
            end(VoiceFailure.NOTHING_HEARD)
        }

        override fun onError(error: Int) = end(
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceFailure.NOTHING_HEARD
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceFailure.NOT_ALLOWED
                else -> VoiceFailure.NO_ANSWER
            },
        )

        private fun hear(words: Bundle?) {
            words?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { text = it }
        }

        private fun tell() {
            if (current === this) onState(VoiceState.Listening(text))
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private companion object {
        val Limit = 10.seconds
    }
}
