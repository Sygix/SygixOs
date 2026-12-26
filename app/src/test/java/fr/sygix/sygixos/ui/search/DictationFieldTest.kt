/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.search

import android.Manifest.permission.RECORD_AUDIO
import android.speech.SpeechRecognizer.ERROR_NETWORK
import android.speech.SpeechRecognizer.ERROR_NO_MATCH
import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_SEARCH
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import fr.sygix.sygixos.CountedSpeechRecognizer
import fr.sygix.sygixos.SpeechService
import fr.sygix.sygixos.changeWindowFocus
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.InitialFocus
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.core.designsystem.TvDialog
import fr.sygix.sygixos.core.designsystem.panelKeys
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.core.designsystem.tvFocusable
import fr.sygix.sygixos.data.SpeechVoiceInput
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi", shadows = [CountedSpeechRecognizer::class])
class DictationFieldTest(private val window: String) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Permission : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry = this
        val asked = mutableListOf<Any?>()
        private var request = 0

        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            asked += input
            request = requestCode
        }

        fun answer(granted: Boolean) = dispatchResult(request, granted)
    }

    private val permission = Permission()
    private val clock = TestScope()
    private val search = SearchState()
    private val service by lazy { SpeechService(compose.activity) }
    private var open by mutableStateOf(true)
    private var closed = 0
    private lateinit var view: View

    @Before
    fun allow() = shadowOf(compose.activity.application).grantPermissions(RECORD_AUDIO)

    private fun show(recognition: Boolean = true) {
        if (recognition) service.install()
        val voice = SpeechVoiceInput(compose.activity, clock)
        compose.setContent {
            CompositionLocalProvider(LocalVoiceInput provides voice, LocalActivityResultRegistryOwner provides permission) {
                if (open) Screen()
            }
        }
        compose.runOnIdle { view.changeWindowFocus(true) }
        row().assertIsFocused()
    }

    @Composable
    private fun Screen() {
        val dictation = rememberDictation(search)
        val onBack = { if (!(dictation?.onBack() ?: search.onBack())) closed++ }
        if (window == PANEL) {
            TvDialog("window", onBack, Dimens.OnboardingWidth) { Content(dictation, Modifier) }
        } else {
            Content(dictation, Modifier.panelKeys(onBack))
        }
    }

    @Composable
    private fun Content(dictation: Dictation?, modifier: Modifier) {
        val initial = remember { FocusRequester() }
        view = LocalView.current
        InitialFocus(initial)
        Column(modifier.width(500.dp).dictationKeys(dictation)) {
            DictationField(search, dictation, HINT)
            Box(Modifier.focusRequester(initial).testTag("row").size(40.dp).tvFocusable().tvClickable({}))
        }
    }

    private fun row() = compose.onNodeWithTag("row")
    private fun field() = compose.onNodeWithTag("search-field")
    private fun mic() = compose.onNodeWithTag("search-mic")

    private fun press(key: Key, on: String = "search-mic") {
        compose.onNodeWithTag(on).performKeyInput { keyDown(key); keyUp(key) }
        compose.waitForIdle()
    }

    private fun pressSearch(on: String, repeats: Int = 0): List<Boolean> {
        val sent = (0..repeats).map { android.view.KeyEvent(0, 0, ACTION_DOWN, KEYCODE_SEARCH, it) } + android.view.KeyEvent(ACTION_UP, KEYCODE_SEARCH)
        return sent.map { compose.onNodeWithTag(on).performKeyPress(KeyEvent(it)) }.also { compose.waitForIdle() }
    }

    private fun assertShows(expected: String) = compose.onNodeWithTag("search-text", useUnmergedTree = true).assertTextEquals(expected)

    private fun assertMic(listening: Boolean) {
        mic().assertIsFocused()
        val state = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Écoute en cours")
        mic().assert(if (listening) state else SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    private fun dictate() {
        compose.runOnIdle { search.requestFocus() }
        press(Key.DirectionRight, "search-field")
        press(Key.DirectionCenter)
        service.assertListening()
        assertMic(listening = true)
    }

    private fun answer(answer: SpeechService.() -> Unit) {
        compose.runOnIdle { service.answer() }
        compose.waitForIdle()
    }

    @Test
    fun `the words fill the field from the button and from the search key`() {
        show()
        val requests = listOf<() -> Unit>(
            { dictate() },
            {
                press(Key.DirectionDown)
                assertEquals(List(5) { true }, pressSearch("row", repeats = 3))
            },
        )
        requests.forEach { request ->
            compose.runOnIdle { search.write("before") }
            request()
            assertEquals("", search.text)
            assertShows(HINT)
            assertMic(listening = true)
            answer { ready() }
            assertShows("Parlez maintenant…")
            listOf("net", "netflix").forEach { heard ->
                answer { hears(heard) }
                assertEquals(heard, search.text)
                assertShows(heard)
                assertMic(listening = true)
            }
            answer { ends("Netflix.") }
            assertEquals("Netflix.", search.text)
            assertShows("Netflix.")
            assertMic(listening = false)
            service.assertReleasedOnce()
        }
        assertEquals(emptyList<Any?>(), permission.asked)
    }

    @Test
    fun `each end gives the microphone back once and keeps the words already heard`() {
        show()
        val ends = listOf<Triple<String, String, () -> Unit>>(
            Triple("second OK", HINT) { press(Key.DirectionCenter) },
            Triple("search key", HINT) { assertEquals(listOf(true, true), pressSearch("search-mic")) },
            Triple("back", HINT) { press(Key.Back) },
            Triple("down", HINT) { press(Key.DirectionDown); row().assertIsFocused() },
            Triple("left", HINT) { press(Key.DirectionLeft); field().assertIsFocused() },
            Triple("window without focus", HINT) {
                compose.runOnIdle { view.changeWindowFocus(false) }
                compose.runOnIdle { view.changeWindowFocus(true) }
            },
            Triple("pause", HINT) {
                compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
                compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
                compose.runOnIdle { view.changeWindowFocus(true) }
            },
            Triple("ten seconds", NOTHING_HEARD) {
                compose.runOnIdle {
                    clock.testScheduler.advanceTimeBy(10.seconds)
                    clock.testScheduler.runCurrent()
                }
            },
            Triple("silence", NOTHING_HEARD) { answer { fails(ERROR_NO_MATCH) } },
            Triple("error", NO_ANSWER) { answer { fails(ERROR_NETWORK) } },
        )
        ends.forEach { (cause, message, end) ->
            listOf("", "arte").forEach { heard ->
                dictate()
                answer { ready() }
                if (heard.isNotEmpty()) answer { hears(heard) }
                end()
                service.assertReleasedOnce()
                compose.waitForIdle()
                assertEquals(cause, heard, search.text)
                assertShows(heard.ifEmpty { message })
                assertEquals(cause, 0, closed)
            }
        }
    }

    @Test
    fun `closing the screen gives the microphone back`() {
        show()
        dictate()
        compose.runOnIdle { open = false }
        compose.waitForIdle()
        service.assertReleasedOnce()
    }

    @Test
    fun `a message stays until the next key and OK listens again`() {
        show()
        dictate()
        answer { fails(ERROR_NO_MATCH) }
        assertShows(NOTHING_HEARD)
        assertMic(listening = false)
        mic().performKeyInput { keyDown(Key.DirectionCenter) }
        assertShows(HINT)
        mic().performKeyInput { keyUp(Key.DirectionCenter) }
        compose.waitForIdle()
        service.assertListening()
        assertMic(listening = true)
    }

    @Test
    fun `back stops listening then clears the text then leaves`() {
        show()
        dictate()
        answer { hears("arte") }
        press(Key.Back)
        assertMic(listening = false)
        assertShows("arte")
        press(Key.Back)
        assertShows(HINT)
        field().assertIsFocused()
        assertEquals(0, closed)
        press(Key.Back, "search-field")
        assertEquals(1, closed)
    }

    private fun ask() {
        assertEquals(listOf(true, true), pressSearch("search-field"))
        compose.runOnIdle { view.changeWindowFocus(false) }
        compose.waitForIdle()
    }

    private fun decide(granted: Boolean) {
        compose.runOnIdle { permission.answer(granted) }
        compose.runOnIdle { view.changeWindowFocus(true) }
        compose.waitForIdle()
    }

    @Test
    fun `the permission is asked by a dictation and listening starts once it is given`() {
        shadowOf(compose.activity.application).denyPermissions(RECORD_AUDIO)
        show()
        press(Key.DirectionUp, "row")
        press(Key.DirectionCenter, "search-field")
        assertEquals(emptyList<Any?>(), permission.asked)
        ask()
        assertFalse(service.started)
        shadowOf(compose.activity.application).grantPermissions(RECORD_AUDIO)
        decide(granted = true)
        assertEquals(listOf<Any?>(RECORD_AUDIO), permission.asked)
        service.assertListening()
        assertMic(listening = true)
    }

    @Test
    fun `listening starts once when Android gives the permission without taking the focus of the window`() {
        shadowOf(compose.activity.application).denyPermissions(RECORD_AUDIO)
        show()
        pressSearch("row")
        shadowOf(compose.activity.application).grantPermissions(RECORD_AUDIO)
        val first = compose.runOnIdle {
            permission.answer(true)
            service.recognizer
        }
        compose.waitForIdle()
        assertSame(first, service.recognizer)
        service.assertListening()
        assertMic(listening = true)
    }

    @Test
    fun `an answer that comes after back starts nothing`() {
        shadowOf(compose.activity.application).denyPermissions(RECORD_AUDIO)
        show()
        pressSearch("row")
        press(Key.Back)
        shadowOf(compose.activity.application).grantPermissions(RECORD_AUDIO)
        compose.runOnIdle { permission.answer(true) }
        compose.waitForIdle()
        assertFalse(service.started)
    }

    @Test
    fun `each refusal shows the same message and leaves the text and the keyboard`() {
        shadowOf(compose.activity.application).denyPermissions(RECORD_AUDIO)
        show()
        compose.runOnIdle { search.write("arte") }
        repeat(2) {
            ask()
            decide(granted = false)
            assertShows("Micro non autorisé\u00a0: voir les réglages de la TV")
            assertMic(listening = false)
            assertEquals("arte", search.text)
        }
        assertEquals(listOf<Any?>(RECORD_AUDIO, RECORD_AUDIO), permission.asked)
        assertFalse(service.started)
        press(Key.DirectionLeft)
        assertShows("arte")
        press(Key.DirectionCenter, "search-field")
        assertTrue(compose.runOnIdle { view.onCheckIsTextEditor() })
    }

    @Test
    fun `without a recognition service there is no button and the search key is left to the TV`() {
        show(recognition = false)
        mic().assertDoesNotExist()
        assertEquals(listOf(false, false, false), pressSearch("row", repeats = 1))
        press(Key.DirectionUp, "row")
        press(Key.DirectionRight, "search-field")
        field().assertIsFocused()
    }

    @Test
    fun `the arrows go from the field to the button and back and nowhere on its right`() {
        show()
        listOf("", "arte").forEach { typed ->
            compose.runOnIdle {
                search.write(typed)
                search.requestFocus()
            }
            press(Key.DirectionRight, "search-field")
            assertMic(listening = false)
            press(Key.DirectionRight)
            assertMic(listening = false)
            press(Key.DirectionLeft)
            field().assertIsFocused()
            press(Key.DirectionRight, "search-field")
            press(Key.DirectionDown)
            row().assertIsFocused()
        }
    }

    companion object {
        private const val HINT = "Rechercher une application"
        private const val NOTHING_HEARD = "Rien entendu, réessayez"
        private const val NO_ANSWER = "La dictée ne répond pas, utilisez le clavier"
        private const val PANEL = "panel"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun windows() = listOf("page", PANEL)
    }
}
