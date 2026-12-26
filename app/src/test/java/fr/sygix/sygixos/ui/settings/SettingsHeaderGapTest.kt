/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.core.designsystem.Dimens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SettingsHeaderGapTest : RemoteKeys {
    @get:Rule override val compose = createComposeRule()
    override val keyTarget = "settings-screen"
    private val harness = SettingsHarness()

    @After
    fun clear() = harness.clear()

    private fun gap(description: SemanticsMatcher, firstRow: String): Float {
        val density = compose.onNodeWithTag("settings-screen").fetchSemanticsNode().layoutInfo.density.density
        val text = compose.onNode(description, useUnmergedTree = true).fetchSemanticsNode()
        val row = compose.onNodeWithTag(firstRow).fetchSemanticsNode()
        return (row.positionInRoot.y - (text.positionInRoot.y + text.size.height)) / density
    }

    @Test
    fun `every settings pane puts its first row at the shared header gap below its description`() {
        harness.install("Alpha", "Beta")
        harness.hideInOrder("Beta")
        compose.showSettings(harness)
        val expected = Dimens.SettingsHeaderGap.value
        assertEquals(expected, gap(hasText("Choisissez les applications qui alimentent le héro, le Top Shelf et À suivre."), "source-row-com.alpha"), 0.5f)
        press(Key.DirectionDown)
        assertEquals(expected, gap(hasText("Les applications cachées n'apparaissent plus dans la grille ni dans le dock."), "unhide-all"), 0.5f)
        press(Key.DirectionDown)
        assertEquals(expected, gap(hasText("Choisissez ce qu'affiche l'accueil de SygixOs."), "setting-upnext-visible"), 0.5f)
        press(Key.DirectionDown)
        assertEquals(expected, gap(hasText("Choisissez ce que fait chaque touche, dans SygixOs et dans toutes les applications."), "remote-add"), 0.5f)
        press(Key.DirectionDown)
        compose.onNodeWithTag("settings-category-TRACKING").assertExists()
        press(Key.DirectionDown)
        assertEquals(expected, gap(hasText("Choisissez la langue de SygixOs. Par défaut, il suit la langue de la TV."), "setting-language-system"), 0.5f)
        press(Key.DirectionDown)
        assertEquals(expected, gap(hasText("SygixOs est un logiciel libre", substring = true), "update-check"), 0.5f)
    }
}
