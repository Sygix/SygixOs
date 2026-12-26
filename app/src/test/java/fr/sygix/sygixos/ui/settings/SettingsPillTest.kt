/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SettingsPillTest : RemoteKeys {

    @get:Rule
    override val compose = createComposeRule()

    private val harness = SettingsHarness()

    @After
    fun clearViewModel() = harness.clear()

    private fun label(text: String, container: String): List<Float> =
        compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag(container)), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.let { listOf(it.left, it.top, it.bottom) }

    private fun open() {
        harness.install("Alpha", "Beta", "Gamma")
        harness.hideInOrder("Gamma", "Beta")
        compose.showSettings(harness)
        compose.onNodeWithTag("settings-category-SOURCES").assertIsFocused()
    }

    @Test
    fun `categories keep their place and size when focused`() {
        open()
        val focused = label("Apps sources", "settings-category-SOURCES")
        press(Key.DirectionDown)
        compose.onNodeWithTag("settings-category-APPS").assertIsFocused()
        assertEquals(focused, label("Apps sources", "settings-category-SOURCES"))
    }

    @Test
    fun `source rows keep their place and size when focused`() {
        open()
        press(Key.DirectionRight)
        compose.onNodeWithTag("source-row-com.alpha").assertIsFocused()
        val focused = label("Alpha", "source-row-com.alpha")
        press(Key.DirectionDown)
        compose.onNodeWithTag("source-row-com.beta").assertIsFocused()
        assertEquals(focused, label("Alpha", "source-row-com.alpha"))
    }

    @Test
    fun `app rows and the buttons above them keep their place and size when focused`() {
        open()
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        compose.onNodeWithTag("apps-add").assertIsFocused()
        val add = label("Ajouter une application", "apps-add")
        val unhideAll = label("Tout réafficher", "apps-unhide-all")
        val row = label("Beta", "apps-row-com.beta")
        press(Key.DirectionDown)
        compose.onNodeWithTag("apps-unhide-all").assertIsFocused()
        assertEquals(add, label("Ajouter une application", "apps-add"))
        assertEquals(unhideAll, label("Tout réafficher", "apps-unhide-all"))
        press(Key.DirectionDown)
        compose.onNodeWithTag("apps-row-com.beta").assertIsFocused()
        assertEquals(unhideAll, label("Tout réafficher", "apps-unhide-all"))
        assertEquals(row, label("Beta", "apps-row-com.beta"))
    }
}
