/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SettingsSectionTest {
    @get:Rule
    val compose = createComposeRule()

    private val rows = mutableStateListOf("one", "two")
    private val events = mutableListOf<String>()

    private fun fictional() = SettingsSection(
        id = "FICTIONAL",
        title = R.string.settings_title,
        available = rows.isNotEmpty(),
        badgeTag = "fictional-badge",
        onEnter = { events += "enter" },
    ) { pane ->
        SettingsPaneScaffold("fictional-pane", { SettingsHeader(R.string.settings_title, R.string.hidden_description) }, pane.listState) {
            items(rows, key = { it }) { row ->
                PreferenceRow(
                    label = row,
                    enabled = pane.focusEnabled,
                    onClick = { events += row },
                    modifier = Modifier.testTag("fictional-$row"),
                    focusRequester = pane.contentFocus.takeIf { row == rows.firstOrNull() },
                ) { }
            }
        }
    }

    private fun press(key: Key) {
        compose.onNodeWithTag("settings-screen").performKeyInput { keyDown(key); keyUp(key) }
        compose.waitForIdle()
    }

    private fun assertFocused(tag: String) {
        compose.onNodeWithTag(tag).assertIsFocused()
    }

    private fun show() {
        compose.setContent {
            MaterialTheme {
                val sections = settingsSections()
                SettingsScreen(sections.take(1) + fictional() + sections.drop(1), onBack = { events += "back" })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `a section brings its category its entry and its pane`() {
        show()
        assertFocused("settings-category-SOURCES")
        press(Key.DirectionDown)
        assertFocused("settings-category-FICTIONAL")
        compose.onNodeWithTag("fictional-badge", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("fictional-pane").assertExists()
        press(Key.DirectionRight)
        assertFocused("fictional-one")
        press(Key.DirectionDown)
        press(Key.Enter)
        assertFocused("fictional-two")
        press(Key.DirectionLeft)
        assertFocused("settings-category-FICTIONAL")
        press(Key.DirectionDown)
        assertFocused("settings-category-HIDDEN")
        compose.onNodeWithTag("fictional-pane").assertDoesNotExist()
        press(Key.Back)
        assertEquals(listOf("enter", "two", "back"), events)
    }

    @Test
    fun `a section that is no longer available gives the focus back to its category`() {
        show()
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        assertFocused("fictional-one")
        compose.runOnIdle { rows.clear() }
        compose.waitForIdle()
        assertFocused("settings-category-FICTIONAL")
        press(Key.DirectionRight)
        assertFocused("settings-category-FICTIONAL")
    }
}
