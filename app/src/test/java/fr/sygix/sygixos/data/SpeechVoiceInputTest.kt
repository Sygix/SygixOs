/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.Manifest.permission.RECORD_AUDIO
import android.app.LocaleManager
import android.content.Context
import android.content.pm.PackageManager.FEATURE_MICROPHONE
import android.content.pm.PackageManager.GET_CONFIGURATIONS
import android.content.pm.PackageManager.GET_PERMISSIONS
import android.media.AudioManager
import android.media.AudioManager.AUDIOFOCUS_REQUEST_FAILED
import android.os.LocaleList
import android.speech.RecognizerIntent.EXTRA_LANGUAGE
import android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS
import android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
import android.speech.SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
import android.speech.SpeechRecognizer.ERROR_NETWORK
import android.speech.SpeechRecognizer.ERROR_NO_MATCH
import android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY
import android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.BrokenSpeechRecognizer
import fr.sygix.sygixos.CountedSpeechRecognizer
import fr.sygix.sygixos.SpeechService
import fr.sygix.sygixos.domain.VoiceFailure
import fr.sygix.sygixos.domain.VoiceFailure.NOTHING_HEARD
import fr.sygix.sygixos.domain.VoiceFailure.NOT_ALLOWED
import fr.sygix.sygixos.domain.VoiceFailure.NO_ANSWER
import fr.sygix.sygixos.domain.VoiceState
import fr.sygix.sygixos.domain.VoiceState.Ended
import fr.sygix.sygixos.domain.VoiceState.Listening
import fr.sygix.sygixos.domain.VoiceState.Starting
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [CountedSpeechRecognizer::class])
class SpeechVoiceInputTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val service = SpeechService(context)
    private val clock = TestScope()
    private val voice = SpeechVoiceInput(context, clock)
    private val states = mutableListOf<VoiceState>()

    private fun start() {
        states.clear()
        voice.start(states::add)
        service.assertListening()
    }

    private fun advance(time: Duration) {
        clock.testScheduler.advanceTimeBy(time)
        clock.testScheduler.runCurrent()
    }

    private fun assertEnded(vararg expected: VoiceState) {
        assertEquals(expected.toList(), states)
        service.assertReleasedOnce()
        service.ready()
        service.hears("late")
        service.ends("late")
        service.fails(ERROR_NETWORK)
        voice.stop()
        advance(10.seconds)
        assertEquals(expected.toList(), states)
        service.assertReleasedOnce()
    }

    @Test
    fun `the words follow each other until the result`() {
        start()
        service.ready()
        service.hears("net")
        service.hears("netflix")
        service.ends("Netflix.")
        assertEnded(Starting, Listening(""), Listening("net"), Listening("netflix"), Ended("Netflix."))
    }

    @Test
    fun `each end without a word tells why and the words already heard stay without a message`() {
        val ends = listOf<Pair<VoiceFailure?, () -> Unit>>(
            NOTHING_HEARD to { service.ends("") },
            NOTHING_HEARD to { service.fails(ERROR_NO_MATCH) },
            NOTHING_HEARD to { service.fails(ERROR_SPEECH_TIMEOUT) },
            NOT_ALLOWED to { service.fails(ERROR_INSUFFICIENT_PERMISSIONS) },
            NO_ANSWER to { service.fails(ERROR_NETWORK) },
            NO_ANSWER to { service.fails(ERROR_RECOGNIZER_BUSY) },
            NO_ANSWER to { service.fails(ERROR_LANGUAGE_UNAVAILABLE) },
            NOTHING_HEARD to { advance(10.seconds) },
            null to { voice.stop() },
        )
        ends.forEach { (failure, end) ->
            start()
            service.ready()
            end()
            assertEnded(Starting, Listening(""), Ended(failure = failure))
            start()
            service.ready()
            service.hears("arte")
            end()
            assertEnded(Starting, Listening(""), Listening("arte"), Ended("arte"))
        }
    }

    @Test
    fun `a service that never listens is given up ten seconds after the request`() {
        start()
        advance(9_999.milliseconds)
        assertEquals(listOf<VoiceState>(Starting), states)
        service.assertListening()
        advance(1.milliseconds)
        assertEnded(Starting, Ended(failure = NO_ANSWER))
    }

    @Test
    @Config(shadows = [BrokenSpeechRecognizer::class])
    fun `a service that cannot start ends without an answer`() {
        voice.start(states::add)
        val ended = listOf(Starting, Ended(failure = NO_ANSWER))
        assertEquals(ended, states)
        service.assertReleasedOnce()
        advance(10.seconds)
        voice.stop()
        assertEquals(ended, states)
        service.assertReleasedOnce()
    }

    @Test
    fun `a new request ends the one before`() {
        start()
        val first = service.recognizer
        val before = states.toMutableList()
        voice.start(before::add)
        assertEquals(1, first.destroyed)
        assertEquals(listOf(Starting, Ended()), states)
        assertEquals(listOf(Starting, Starting), before)
        service.assertListening()
        voice.stop()
    }

    @Test
    fun `an app that keeps the sound does not prevent listening`() {
        shadowOf(context.getSystemService(AudioManager::class.java)).setNextFocusRequestResponse(AUDIOFOCUS_REQUEST_FAILED)
        start()
        service.ends("arte")
        assertEnded(Starting, Ended("arte"))
    }

    @Test
    @Config(qualifiers = "fr-rCA")
    fun `the TV in French of Canada is listened to with its own region`() = assertAsksFor("fr-CA")

    @Test
    @Config(qualifiers = "en-rUS")
    fun `SygixOs in Italian on a TV in English listens in Italian`() {
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags("it")
        assertAsksFor("it-IT")
    }

    private fun assertAsksFor(language: String) {
        start()
        val request = service.recognizer.lastRecognizerIntent
        assertEquals(language, request.getStringExtra(EXTRA_LANGUAGE))
        assertTrue(request.getBooleanExtra(EXTRA_PARTIAL_RESULTS, false))
        voice.stop()
    }

    @Test
    fun `the voice is offered only with a recognition service`() {
        assertFalse(voice.available())
        service.install()
        assertTrue(voice.available())
    }

    @Test
    fun `the microphone is declared and a TV without one can install SygixOs`() {
        val declared = context.packageManager.getPackageInfo(context.packageName, GET_PERMISSIONS or GET_CONFIGURATIONS)
        assertTrue(RECORD_AUDIO in declared.requestedPermissions.orEmpty())
        assertEquals(0, declared.reqFeatures.orEmpty().single { it.name == FEATURE_MICROPHONE }.flags)
    }
}
