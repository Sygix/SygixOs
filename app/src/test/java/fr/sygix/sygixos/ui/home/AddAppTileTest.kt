/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.geometry.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.core.designsystem.Motion
import fr.sygix.sygixos.domain.UpNextContent
import fr.sygix.sygixos.domain.UpNextState
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.model.UpNextItem
import fr.sygix.sygixos.model.UpNextPosition
import fr.sygix.sygixos.model.UpNextSourceEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class AddAppTileTest : RemoteKeys {
    @get:Rule
    override val compose = createComposeRule()

    private var harness by mutableStateOf(AddAppsHarness())
    private var zone = Zone.GRID
    private var shown = false

    private fun show(vararg apps: TvApp, zone: Zone = Zone.GRID, prepare: AddAppsHarness.() -> Unit = {}) {
        harness.clear()
        this.zone = zone
        harness = AddAppsHarness(*apps).apply(prepare)
        if (!shown) compose.setContent { key(harness) { harness.Home(this.zone) } }
        shown = true
        compose.waitForIdle()
    }

    @After
    fun clear() = harness.clear()

    private fun change(action: AddAppsHarness.() -> Unit) {
        compose.runOnIdle { harness.action() }
        compose.waitForIdle()
    }

    private fun focused(tag: String) = compose.onNodeWithTag(tag).assertIsFocused()

    private fun absent(tag: String) = compose.onNodeWithTag(tag).assertDoesNotExist()

    private fun rect(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().run { Rect(positionInRoot, size.toSize()) }

    private fun apps(count: Int) = Array(count) { tvApp("App$it") }

    private fun row(vararg ids: Long, position: UpNextPosition = UpNextPosition.BEFORE_APPS) =
        UpNextState(UpNextContent.Items(ids.map { UpNextItem(it, UpNextSourceEntry("com.source"), UpNextContentType.MOVIE, "Film $it") }), position)

    @Test
    fun `the tile takes the place after the last app`() {
        show(*apps(4), phoneApp("Phone"), zone = Zone.HERO)
        val last = rect("app-tile-com.app3")
        val gap = last.left - rect("app-tile-com.app2").right
        assertEquals(Offset(last.right + gap, last.top), rect("add-app-tile").topLeft)
        for ((count, above) in mapOf(5 to "app-tile-com.app0", 6 to "app-tile-com.app1")) {
            show(*apps(count), phoneApp("Phone"), zone = Zone.HERO)
            val tile = rect("add-app-tile")
            assertEquals(rect(above).left, tile.left)
            assertEquals(rect(above).size, tile.size)
            assertTrue(tile.top > rect(above).bottom)
        }
    }

    @Test
    fun `the tile is there only while an app can be added and never moves the focus`() {
        show(tvApp("Alpha"), tvApp("Beta"))
        press(Key.DirectionRight)
        absent("add-app-tile")
        change { install(phoneApp("Phone")) }
        compose.onNodeWithTag("add-app-tile").assertTextEquals("Ajouter une application")
        focused("app-tile-com.beta")
        change { add("Phone") }
        absent("add-app-tile")
        change { hide("Alpha") }
        compose.onNodeWithTag("add-app-tile").assertExists()
        focused("app-tile-com.beta")
    }

    @Test
    fun `a long press on the tile opens nothing and a short press opens the panel`() {
        show(tvApp("Alpha"), phoneApp("Phone"))
        press(Key.DirectionRight)
        focused("add-app-tile")
        compose.hold("add-app-tile")
        absent("app-menu")
        absent("add-app-panel")
        focused("add-app-tile")
        compose.mainClock.advanceTimeBy(Motion.SHELF_OPEN_DELAY_MS + Motion.SHELF_EXPAND_MS)
        absent("shelf-panel")
        press(Key.DirectionCenter)
        compose.onNodeWithTag("add-app-panel").assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the focused tile is opaque and hides its own shadow`() {
        show(tvApp("Alpha"), phoneApp("Phone"))
        press(Key.DirectionRight)
        focused("add-app-tile")
        val tile = rect("add-app-tile")
        val pixel = compose.onRoot().captureToImage().asAndroidBitmap().getPixel((tile.left + tile.width * 0.85f).toInt(), tile.center.y.toInt())
        assertEquals("ff39393c", pixel.toUInt().toString(16))
    }

    @Test
    fun `an app moved past the end stays before the tile`() {
        show(tvApp("Alpha"), tvApp("Beta"), phoneApp("Phone"))
        press(Key.DirectionRight)
        compose.hold("app-tile-com.beta")
        press(Key.DirectionDown)
        press(Key.Enter)
        compose.onNodeWithTag("move-banner").assertExists()
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        press(Key.Enter)
        focused("app-tile-com.beta")
        assertEquals(listOf("Alpha", "Beta"), harness.grid())
        assertTrue(rect("add-app-tile").left > rect("app-tile-com.beta").right)
    }

    private fun leaveByMenu(tag: String, action: String) {
        compose.hold(tag)
        repeat(2) { press(Key.DirectionDown) }
        focused("menu-action-$action")
        press(Key.Enter)
    }

    private fun assertKeysRespond() {
        press(Key.Back)
        focused("zone-hero")
    }

    @Test
    fun `the focus of the last app goes to the tile that takes its place`() {
        for (others in listOf(emptyArray(), arrayOf(tvApp("Alpha"), tvApp("Beta")))) {
            fun toLast() = repeat(others.size) { press(Key.DirectionRight) }
            show(*others, tvApp("Last"))
            toLast()
            leaveByMenu("app-tile-com.last", "hide")
            focused("add-app-tile")
            assertKeysRespond()

            show(*others, phoneApp("Last")) { add("Last") }
            toLast()
            leaveByMenu("app-tile-com.last", "remove")
            focused("add-app-tile")
            assertKeysRespond()

            show(*others, tvApp("Last"), phoneApp("Phone"))
            toLast()
            focused("app-tile-com.last")
            change { uninstall("Last") }
            focused("add-app-tile")
            change { uninstall("Phone") }
            focused(if (others.isEmpty()) "zone-hero" else "app-tile-com.beta")
            assertKeysRespond()

            show(*others, tvApp("Last"))
            toLast()
            change { uninstall("Last") }
            focused(if (others.isEmpty()) "zone-hero" else "app-tile-com.beta")
            assertKeysRespond()
        }
    }

    @Test
    fun `the focus of the last app goes to the tile and not to a card`() {
        for (position in UpNextPosition.entries) {
            fun toLast() = if (position == UpNextPosition.BEFORE_APPS) press(Key.DirectionDown) else Unit
            show(tvApp("Last")) { upNext = row(1, 2, position = position) }
            toLast()
            leaveByMenu("app-tile-com.last", "hide")
            focused("add-app-tile")
            assertKeysRespond()

            show(phoneApp("Last")) { add("Last"); upNext = row(1, 2, position = position) }
            toLast()
            leaveByMenu("app-tile-com.last", "remove")
            focused("add-app-tile")
            assertKeysRespond()
        }
    }

    @Test
    fun `without any app the tile stands alone under the message`() {
        show(phoneApp("Phone"), zone = Zone.HERO)
        absent("section-title-apps")
        press(Key.DirectionDown)
        focused("add-app-tile")
        val message = rect("no-tv-apps")
        val tile = rect("add-app-tile")
        assertEquals(message.center.x, tile.center.x, 2f)
        assertTrue(tile.center.y > message.center.y && tile.bottom < message.bottom)
        press(Key.DirectionUp)
        focused("zone-hero")
        press(Key.DirectionDown)
        focused("add-app-tile")
    }

    @Test
    fun `without any app a row that empties leaves the focus to the tile`() {
        for (position in UpNextPosition.entries) {
            show(phoneApp("Phone")) { upNext = row(1, 2, position = position) }
            focused("upnext-card-com.source:1")
            press(Key.DirectionDown)
            focused("add-app-tile")
            press(Key.DirectionUp)
            focused("upnext-card-com.source:1")
            change { upNext = null }
            focused("add-app-tile")
        }
    }

    @Test
    fun `the row emptied after the apps leaves the focus to the last app and not to the tile`() {
        show(tvApp("Alpha"), tvApp("Beta"), phoneApp("Phone")) { upNext = row(1, position = UpNextPosition.AFTER_APPS) }
        repeat(2) { press(Key.DirectionRight) }
        focused("add-app-tile")
        press(Key.DirectionDown)
        focused("upnext-card-com.source:1")
        change { upNext = null }
        focused("app-tile-com.beta")
    }
}
