/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.data.Catalog
import fr.sygix.sygixos.domain.UpNextContent
import fr.sygix.sygixos.domain.UpNextState
import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.model.UpNextItem
import fr.sygix.sygixos.model.UpNextPosition
import fr.sygix.sygixos.model.UpNextSourceEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class MenuCloseFocusTest : RemoteKeys {
    @get:Rule
    override val compose = createComposeRule()

    private var round by mutableIntStateOf(0)
    private var zone = Zone.GRID
    private var catalog by mutableStateOf(catalogOf(emptyList(), emptyList()))
    private var upNext by mutableStateOf<UpNextState?>(null)

    private fun show(zone: Zone, catalog: Catalog, upNext: UpNextState? = null) {
        this.zone = zone
        this.catalog = catalog
        this.upNext = upNext
        if (round++ == 0) compose.setContent {
            key(round) { TestHome(this.catalog, heroStateOf(emptyList()), initialZone = this.zone, upNext = this.upNext) }
        }
        compose.waitForIdle()
    }

    private fun apps(name: String, count: Int) = List(count) { app("com.$name$it", "$name$it") }

    private fun row(vararg ids: Long, position: UpNextPosition) =
        UpNextState(UpNextContent.Items(ids.map { UpNextItem(it, UpNextSourceEntry("com.source"), UpNextContentType.MOVIE, "Film $it") }), position)

    private fun focusAfterFrame(): List<String> {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        return compose.onAllNodes(isFocused()).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }.filterNot { "menu" in it }
    }

    private fun assertHandsOver(from: String, to: String, frames: Int, leave: () -> Unit) {
        compose.onNodeWithTag(from).assertIsFocused()
        compose.hold(from)
        compose.mainClock.autoAdvance = false
        send(Key.Enter)
        val before = List(frames) { focusAfterFrame() }
        compose.runOnUiThread(leave)
        val after = List(FramesAfter) { focusAfterFrame() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("$from, $frames frames", listOf(to), (before + after).flatten().distinct() - from)
        compose.onNodeWithTag(to).assertIsFocused()
    }

    @Test
    fun `an app that leaves the grid after its menu closed hands the focus to its neighbour`() {
        for (frames in 0..MaxFrames) {
            show(Zone.GRID, catalogOf(emptyList(), apps("a", 8)))
            repeat(2) { press(Key.DirectionRight) }
            press(Key.DirectionDown)
            assertHandsOver("app-tile-com.a7", "app-tile-com.a6", frames) { catalog = catalogOf(emptyList(), apps("a", 7)) }
            press(Key.DirectionUp)
            assertHandsOver("app-tile-com.a1", "app-tile-com.a2", frames) { catalog = catalogOf(emptyList(), apps("a", 7) - app("com.a1", "a1")) }
        }
    }

    @Test
    fun `an app that leaves the dock after its menu closed hands the focus to its neighbour`() {
        for (frames in 0..MaxFrames) {
            show(Zone.DOCK, catalogOf(apps("d", 4), apps("a", 2)))
            repeat(2) { press(Key.DirectionRight) }
            assertHandsOver("app-tile-com.d2", "app-tile-com.d3", frames) { catalog = catalogOf(apps("d", 4) - app("com.d2", "d2"), apps("a", 2)) }
        }
    }

    @Test
    fun `a card that leaves after its menu closed hands the focus to its neighbour`() {
        for (position in UpNextPosition.entries) for (frames in 0..MaxFrames) {
            show(Zone.GRID, catalogOf(emptyList(), apps("a", 3)), row(1, 2, 3, position = position))
            if (position == UpNextPosition.AFTER_APPS) press(Key.DirectionDown)
            repeat(2) { press(Key.DirectionLeft) }
            press(Key.DirectionRight)
            assertHandsOver("upnext-card-com.source:2", "upnext-card-com.source:3", frames) { upNext = row(1, 3, position = position) }
        }
    }

    private companion object {
        const val MaxFrames = 5
        const val FramesAfter = 8
    }
}
