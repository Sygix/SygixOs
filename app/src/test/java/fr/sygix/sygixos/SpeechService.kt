/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSpeechRecognizer

@Implements(SpeechRecognizer::class)
open class CountedSpeechRecognizer : ShadowSpeechRecognizer() {
    var destroyed = 0
        private set

    @Implementation
    public override fun destroy() {
        super.destroy()
        destroyed++
    }
}

@Implements(SpeechRecognizer::class)
class BrokenSpeechRecognizer : CountedSpeechRecognizer() {
    @Implementation
    public override fun startListening(recognizerIntent: Intent) = throw SecurityException()
}

class SpeechService(private val context: Context) {
    private val audio = shadowOf(context.getSystemService(AudioManager::class.java))
    private val latest get() = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
    val recognizer: CountedSpeechRecognizer get() = Shadow.extract(latest)
    val started: Boolean get() = latest != null

    fun install() {
        val service = ComponentName(context, "SpeechService")
        shadowOf(context.packageManager).run {
            addServiceIfNotPresent(service)
            addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
    }

    fun ready() = answer { triggerOnReadyForSpeech(Bundle()) }
    fun hears(text: String) = answer { triggerOnPartialResults(words(text)) }
    fun ends(text: String) = answer { triggerOnResults(words(text)) }
    fun fails(error: Int) = answer { triggerOnError(error) }

    fun assertListening() {
        idle()
        assertEquals(0, recognizer.destroyed)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE, audio.lastAudioFocusRequest.durationHint)
        assertNotSame(audio.lastAudioFocusRequest.audioFocusRequest, audio.lastAbandonedAudioFocusRequest)
    }

    fun assertReleasedOnce() {
        idle()
        assertEquals(1, recognizer.destroyed)
        assertSame(audio.lastAudioFocusRequest.audioFocusRequest, audio.lastAbandonedAudioFocusRequest)
    }

    private fun answer(block: CountedSpeechRecognizer.() -> Unit) {
        idle()
        recognizer.block()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun words(text: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }
}
