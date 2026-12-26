/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class TvPopupTest {
    @get:Rule
    val compose = createComposeRule()

    private var closed = 0

    @Composable
    private fun Buttons() {
        val first = remember { FocusRequester() }
        val second = remember { FocusRequester() }
        InitialFocus(first)
        Row {
            Box(
                Modifier.testTag("first").size(40.dp)
                    .onKeyEvent { (it.key == Key.DirectionRight).also { right -> if (right && it.type == KeyEventType.KeyDown) second.tryRequestFocus() } }
                    .tvFocusable(focusRequester = first).tvClickable({}),
            )
            Box(Modifier.testTag("second").size(40.dp).tvFocusable(focusRequester = second).tvClickable({}))
        }
    }

    private fun assertKeys(window: String) {
        val node = compose.onNodeWithTag(window)
        compose.onNodeWithTag("first").assertIsFocused()
        node.performKeyInput { keyDown(Key.DirectionRight); keyUp(Key.DirectionRight) }
        compose.onNodeWithTag("second").assertIsFocused()
        node.performKeyInput { keyDown(Key.DirectionLeft); keyUp(Key.DirectionLeft) }
        compose.onNodeWithTag("second").assertIsFocused()
        node.performKeyInput { keyDown(Key.Back) }
        assertEquals(0, closed)
        node.performKeyInput { keyUp(Key.Back) }
        assertEquals(1, closed)
    }

    @Test
    fun `a popup keeps left and right unless its content uses them and closes when back is released`() {
        compose.setContent { Box(Modifier.size(200.dp)) { TvPopup("window", { closed++ }) { Buttons() } } }
        assertKeys("window")
    }

    @Test
    fun `a dialog keeps left and right unless its content uses them and closes when back is released`() {
        compose.setContent { TvDialog("window", { closed++ }) { Buttons() } }
        assertKeys("window")
    }
}
