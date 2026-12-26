/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.assertNoTextIsCut
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppsTextsTest : RemoteKeys {
    @get:Rule
    override val compose = createComposeRule()

    private val harness = SettingsHarness(launcherRow = true)

    @After
    fun clear() = harness.clear()

    @Test
    @Config(qualifiers = "en-w960dp-h540dp-xhdpi")
    fun `no text is cut in English`() = walk()

    @Test
    @Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
    fun `no text is cut in French`() = walk()

    @Test
    @Config(qualifiers = "de-w960dp-h540dp-xhdpi")
    fun `no text is cut in German`() = walk()

    @Test
    @Config(qualifiers = "es-w960dp-h540dp-xhdpi")
    fun `no text is cut in Spanish`() = walk()

    @Test
    @Config(qualifiers = "it-w960dp-h540dp-xhdpi")
    fun `no text is cut in Italian`() = walk()

    private fun walk() {
        harness.install(*('A'..'L').map { "$it" }.toTypedArray())
        harness.installForPhone("Carte", "Outil")
        harness.add("Carte")
        harness.hideInOrder("D", "E", "F", "G", "H")
        (1..5).forEach { harness.removeContent("Contenu $it") }
        compose.showSettings(harness)
        press(Key.DirectionDown)
        compose.assertNoTextIsCut("top")
        press(Key.DirectionRight)
        repeat(10) { press(Key.DirectionDown) }
        compose.onNodeWithTag("apps-row-com.carte").assertIsFocused()
        compose.assertNoTextIsCut("grid")
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        press(Key.Enter)
        compose.onNodeWithTag("search-field").performTextInput("agenda")
        compose.onNodeWithTag("search-field").performImeAction()
        compose.waitForIdle()
        compose.assertNoTextIsCut("no result")
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        compose.assertNoTextIsCut("home screen")
        repeat(7) { press(Key.DirectionDown) }
        compose.onNodeWithTag("setting-launcher-guide").assertIsFocused()
        compose.assertNoTextIsCut("removed titles")
    }
}
