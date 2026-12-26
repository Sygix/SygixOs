/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.data.KeyApp
import fr.sygix.sygixos.ui.home.WithTestArtwork
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h500dp-xhdpi")
class SettingsTvScrollTest : RemoteKeys {
    @get:Rule override val compose = createComposeRule()
    override val keyTarget: String? get() = if (harness.open) "settings-screen" else "pane"
    private val harness = RemoteHarness()

    @Before
    fun useTv() = shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager)
        .setSystemFeature(PackageManager.FEATURE_LEANBACK, true)

    @After
    fun clear() = harness.clear()

    private fun change(action: suspend () -> Unit) {
        compose.runOnIdle { runBlocking { action() } }
        compose.waitForIdle()
    }

    private fun openRemote(added: IntRange = IntRange.EMPTY) {
        harness.choices.read(added.associate { RemoteHarness.key(it) to null })
        harness.openSettings()
        compose.setContent { WithTestArtwork { harness.Content() } }
        compose.waitForIdle()
        repeat(3) { press(Key.DirectionDown) }
        press(Key.DirectionRight)
    }

    private fun assertWhole(node: SemanticsNodeInteraction) {
        val shown = node.fetchSemanticsNode()
        assertEquals(shown.size.height, shown.boundsInRoot.height.toInt())
    }

    private fun assertTitleAndRowShown(row: String) {
        assertWhole(compose.onNode(hasText("Télécommande") and hasAnyAncestor(hasTestTag("remote-settings"))))
        assertWhole(compose.onNodeWithTag(row).assertIsFocused())
    }

    private fun showPane(messages: Int) {
        compose.setContent {
            SettingsPaneScaffold("pane", { Box(Modifier.height(100.dp)) }, rememberLazyListState(), messages = messages) {
                items(messages) { Box(Modifier.height(60.dp)) }
                items(30) { Box(Modifier.testTag("row-$it").fillMaxWidth().height(50.dp).focusable()) }
            }
        }
        compose.onNodeWithTag("row-0").performSemanticsAction(SemanticsActions.RequestFocus)
    }

    private fun assertRowsRestAt(top: Int, first: Int) {
        val rows = (0..12) + (11 downTo 0)
        rows.forEachIndexed { step, row ->
            if (step > 0) press(if (step <= 12) Key.DirectionDown else Key.DirectionUp)
            compose.onNodeWithTag("row-$row").assertIsFocused().assertTopPositionInRootIsEqualTo(minOf(first + row * 50, top).dp)
        }
    }

    @Test
    fun `without a message the focused row rests where the TV places it`() {
        showPane(messages = 0)
        assertRowsRestAt(top = 150, first = 100)
    }

    @Test
    fun `messages lower the resting place of the focused row by their height`() {
        showPane(messages = 2)
        assertRowsRestAt(top = 270, first = 220)
    }

    @Test
    fun `the title stays whole above the messages and the first lines`() {
        openRemote()
        change { harness.gamepads.value = setOf(7) }
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        assertWhole(compose.onNodeWithTag("remote-paused"))
        assertTitleAndRowShown("remote-add")
        change { harness.otherApps.value = listOf(KeyApp("com.example.keys", "Mapper")) }
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        assertWhole(compose.onNodeWithTag("remote-other-app"))
        assertTitleAndRowShown("remote-add")
    }

    @Test
    fun `the title comes back with an error reached from the end of the list`() {
        harness.gamepads.value = setOf(7)
        harness.otherApps.value = listOf(KeyApp("com.example.keys", "Mapper"))
        openRemote(added = 183..195)
        repeat(harness.model.state.value.focusOrder.lastIndex) { press(Key.DirectionDown) }
        compose.onNodeWithTag("remote-add").assertDoesNotExist()
        harness.choices.failing = true
        press(Key.Enter)
        press(Key.Enter, "remote-action-panel")
        assertTitleAndRowShown("remote-error-retry")
        assertWhole(compose.onNodeWithTag("remote-error"))
    }
}
