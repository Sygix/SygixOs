/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.assertNoTextIsCut
import fr.sygix.sygixos.core.designsystem.SygixOsTheme
import fr.sygix.sygixos.data.Catalog
import fr.sygix.sygixos.ui.apps.AddAppsState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddAppsTextsTest : RemoteKeys {
    @get:Rule
    override val compose = createComposeRule()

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
        val panel = mutableStateOf(AddAppsState())
        compose.setContent {
            SygixOsTheme {
                TestHome(Catalog(emptyList(), listOf(phoneApp("Added"), tvApp("System").copy(system = true)), listOf(tvApp("Hidden"), phoneApp("Phone"))), heroStateOf(emptyList()), initialZone = Zone.GRID, addApps = panel.value)
            }
        }
        compose.assertNoTextIsCut("tile")
        for ((app, text) in listOf("added" to "menu-action-remove", "system" to "menu-uninstall-system")) {
            compose.hold("app-tile-com.$app")
            compose.onNodeWithTag(text, useUnmergedTree = true).assertExists()
            compose.assertNoTextIsCut("menu, $app")
            press(Key.Back)
            press(Key.DirectionRight)
        }
        for (failed in listOf(false, true)) {
            compose.runOnIdle { panel.value = AddAppsState(open = true, failed = failed) }
            compose.waitForIdle()
            compose.onNodeWithTag("add-app-panel").assertExists()
            compose.assertNoTextIsCut("panel, failed $failed")
        }
    }
}
