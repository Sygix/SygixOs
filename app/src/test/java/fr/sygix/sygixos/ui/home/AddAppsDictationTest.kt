/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import android.Manifest.permission.RECORD_AUDIO
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.CountedSpeechRecognizer
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.SpeechService
import fr.sygix.sygixos.data.SpeechVoiceInput
import fr.sygix.sygixos.focusWindowOf
import fr.sygix.sygixos.pressSearch
import fr.sygix.sygixos.ui.search.LocalVoiceInput
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi", shadows = [CountedSpeechRecognizer::class])
class AddAppsDictationTest : RemoteKeys {
    @get:Rule
    override val compose = createAndroidComposeRule<ComponentActivity>()

    override val keyTarget = "add-app-panel"

    private val service by lazy { SpeechService(compose.activity) }
    private lateinit var harness: AddAppsHarness

    private fun open(apps: Int, recognition: Boolean = true) {
        if (recognition) service.install()
        shadowOf(compose.activity.application).grantPermissions(RECORD_AUDIO)
        val voice = SpeechVoiceInput(compose.activity, TestScope())
        harness = AddAppsHarness(tvApp("Alpha"), phoneApp("Météo"), *Array(apps - 1) { phoneApp("App${10 + it}") })
        harness.addApps.actions.onOpen()
        compose.setContent { CompositionLocalProvider(LocalVoiceInput provides voice) { harness.Home() } }
        compose.focusWindowOf(keyTarget)
        focused("add-app-row-com.app10")
    }

    @After
    fun clear() = harness.clear()

    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)

    private fun focused(tag: String) = node(tag).assertIsFocused()

    private fun help(expected: String) = node("add-app-help").assertTextEquals(expected)

    private fun answer(answer: SpeechService.() -> Unit) {
        compose.runOnIdle { service.answer() }
        compose.waitForIdle()
    }

    @Test
    fun `the rows follow the dictated words and the focus stays on the button`() {
        open(apps = 8)
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        focused(MIC)
        help("OK : dicter · Retour : fermer")
        press(Key.DirectionCenter)
        service.assertListening()
        help("Retour : arrêter la dictée")
        answer { hears("app") }
        node(METEO).assertDoesNotExist()
        node("add-app-row-com.app11").assertExists()
        focused(MIC)
        compose.runOnIdle { harness.uninstall("App10") }
        compose.waitForIdle()
        focused(MIC)
        answer { hears("apprendre") }
        node("search-no-result").assertExists()
        focused(MIC)
        answer { ends("meteo") }
        focused(MIC)
        help("OK : dicter · Retour : effacer la recherche")
        press(Key.DirectionDown)
        focused(METEO)
        press(Key.DirectionUp)
        focused("search-field")
    }

    @Test
    fun `back stops listening then clears the words then closes the panel`() {
        open(apps = 8)
        assertEquals(listOf(true, true), node(keyTarget).pressSearch())
        compose.waitForIdle()
        focused(MIC)
        answer { hears("meteo") }
        press(Key.Back)
        service.assertReleasedOnce()
        focused(MIC)
        node("search-text").assertTextEquals("meteo")
        press(Key.Back)
        focused("search-field")
        node("add-app-row-com.app10").assertExists()
        press(Key.Back)
        node(keyTarget).assertDoesNotExist()
    }

    @Test
    fun `without a search field the search key is left to the TV`() {
        open(apps = 7)
        assertEquals(listOf(false, false), node(keyTarget).pressSearch())
        assertFalse(service.started)
    }

    @Test
    fun `without a recognition service the field stays alone and the search key is left to the TV`() {
        open(apps = 8, recognition = false)
        assertEquals(listOf(false, false), node(keyTarget).pressSearch())
        node(MIC).assertDoesNotExist()
        node("search-field").assertExists()
    }

    private companion object {
        const val MIC = "search-mic"
        const val METEO = "add-app-row-com.météo"
    }
}
