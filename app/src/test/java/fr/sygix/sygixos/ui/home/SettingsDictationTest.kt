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
import androidx.compose.ui.test.onAllNodesWithTag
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
class SettingsDictationTest : RemoteKeys {
    @get:Rule
    override val compose = createAndroidComposeRule<ComponentActivity>()

    override val keyTarget get() = listOf(PANEL, MENU, SETTINGS).firstOrNull { compose.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }

    private val service by lazy { SpeechService(compose.activity) }
    private lateinit var harness: AddAppsHarness

    private fun openApps(apps: Int, recognition: Boolean = true) {
        if (recognition) service.install()
        shadowOf(compose.activity.application).grantPermissions(RECORD_AUDIO)
        val voice = SpeechVoiceInput(compose.activity, TestScope())
        harness = AddAppsHarness(phoneApp("One"), phoneApp("Two"), *Array(apps) { tvApp("App${10 + it}") })
        compose.setContent { CompositionLocalProvider(LocalVoiceInput provides voice) { harness.Home(Zone.HERO) } }
        compose.waitForIdle()
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        focused(CATEGORY)
        compose.focusWindowOf(SETTINGS)
    }

    @After
    fun clear() = harness.clear()

    private fun node(tag: String) = compose.onNodeWithTag(tag)

    private fun row(name: String) = "apps-row-com.${name.lowercase()}"

    private fun focused(tag: String) = node(tag).assertIsFocused()

    private fun absent(tag: String) = node(tag).assertDoesNotExist()

    private fun pressSearch(repeats: Int = 0): List<Boolean> =
        node(checkNotNull(keyTarget)).pressSearch(repeats).also { compose.waitForIdle() }

    private fun answer(answer: SpeechService.() -> Unit) {
        compose.runOnIdle { service.answer() }
        compose.waitForIdle()
    }

    private fun change(action: AddAppsHarness.() -> Unit) {
        compose.runOnIdle { harness.action() }
        compose.waitForIdle()
    }

    @Test
    fun `the arrows go between the field, the button, the lines and the categories`() {
        openApps(8)
        press(Key.DirectionRight)
        focused(FIELD)
        repeat(2) {
            press(Key.DirectionRight)
            focused(MIC)
        }
        press(Key.DirectionLeft)
        focused(FIELD)
        press(Key.DirectionRight)
        press(Key.DirectionUp)
        focused(MIC)
        press(Key.DirectionDown)
        focused("apps-add")
        press(Key.DirectionUp)
        focused(FIELD)
        press(Key.DirectionLeft)
        focused(CATEGORY)
    }

    @Test
    fun `the lines follow the dictated words and the focus stays on the button`() {
        openApps(8)
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        service.assertListening()
        answer { hears("app") }
        focused(MIC)
        change { uninstall("App10") }
        absent(row("App10"))
        focused(MIC)
        answer { hears("app 1") }
        node("search-no-result").assertExists()
        focused(MIC)
        answer { ends("app12") }
        focused(MIC)
        node(row("App12")).assertExists()
        absent(row("App11"))
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        focused(row("App12"))
    }

    @Test
    fun `back stops listening then clears the words then closes the settings`() {
        openApps(8)
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        answer { hears("app12") }
        press(Key.Back)
        service.assertReleasedOnce()
        focused(MIC)
        compose.onNodeWithTag("search-text", useUnmergedTree = true).assertTextEquals("app12")
        press(Key.Back)
        focused(FIELD)
        node(row("App10")).assertExists()
        press(Key.Back)
        absent(SETTINGS)
    }

    @Test
    fun `the search key dictates from the category, from a line and once the panel is closed`() {
        openApps(8)
        val ways = listOf<() -> Unit>(
            {},
            { repeat(3) { press(Key.DirectionDown) }; focused(row("App11")) },
            {
                press(Key.DirectionDown)
                focused("apps-add")
                press(Key.DirectionCenter)
                node(PANEL).assertExists()
                press(Key.Back)
                focused("apps-add")
                compose.focusWindowOf(SETTINGS)
            },
        )
        ways.forEach { goThere ->
            goThere()
            assertEquals(List(5) { true }, pressSearch(repeats = 3))
            service.assertListening()
            answer { hears("app1") }
            focused(MIC)
            assertEquals(listOf(true, true), pressSearch())
            service.assertReleasedOnce()
            focused(MIC)
        }
    }

    @Test
    fun `the search key is left to the TV in a menu, on another category and when the field is out of sight`() {
        openApps(20)
        press(Key.DirectionRight)
        repeat(15) { press(Key.DirectionDown) }
        absent(FIELD)
        assertEquals(listOf(false, false), pressSearch())
        press(Key.DirectionLeft)
        press(Key.DirectionUp)
        assertEquals(listOf(false, false), pressSearch())
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        repeat(2) { press(Key.DirectionDown) }
        compose.hold(row("App10"))
        node(MENU).assertExists()
        node(FIELD).assertExists()
        assertEquals(listOf(false, false), pressSearch())
        assertFalse(service.started)
    }

    @Test
    fun `the search key is left to the TV without a search field`() {
        openApps(7)
        press(Key.DirectionRight)
        absent(FIELD)
        assertEquals(listOf(false, false), pressSearch())
    }

    @Test
    fun `without a recognition service the field stays alone`() {
        openApps(8, recognition = false)
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        focused(FIELD)
        absent(MIC)
        assertEquals(listOf(false, false), pressSearch())
    }

    private companion object {
        const val SETTINGS = "settings-screen"
        const val CATEGORY = "settings-category-APPS"
        const val PANEL = "add-app-panel"
        const val MENU = "app-menu"
        const val FIELD = "search-field"
        const val MIC = "search-mic"
    }
}
