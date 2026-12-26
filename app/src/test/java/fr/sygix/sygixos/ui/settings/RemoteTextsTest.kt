/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.data.KeyApp
import fr.sygix.sygixos.domain.KeyCodes
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.TsuyuProbe
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.model.SystemControlState
import fr.sygix.sygixos.ui.home.WithTestArtwork
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RemoteTextsTest : RemoteKeys {
    @get:Rule override val compose = createComposeRule()
    override val keyTarget = "settings-screen"
    private val harness = RemoteHarness()
    private val textLayout = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)

    @Before
    fun useTv() = shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager)
        .setSystemFeature(PackageManager.FEATURE_LEANBACK, true)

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

    private fun change(action: suspend () -> Unit) {
        compose.runOnIdle { runBlocking { action() } }
        compose.waitForIdle()
    }

    private fun check(screen: String) {
        compose.onAllNodes(textLayout, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val layout = layoutOf(node) ?: return@forEach
            assertFalse("$screen: ${layout.layoutInput.text.text}", cut(layout))
        }
        val height = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.height
        compose.onAllNodesWithTag("menu-glass").fetchSemanticsNodes().forEach { panel ->
            assertEquals("$screen: panel", panel.size.height, panel.boundsInRoot.height.toInt())
            assertTrue("$screen: panel", panel.boundsInRoot.top > 0 && panel.boundsInRoot.bottom < height)
        }
    }

    private fun cut(layout: TextLayoutResult): Boolean = layout.multiParagraph.didExceedMaxLines ||
        layout.multiParagraph.height > layout.size.height + 1 ||
        (0 until layout.lineCount).any { layout.isLineEllipsized(it) || layout.getLineRight(it) > layout.size.width + 1 }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult? {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.singleOrNull()
    }

    private fun walk() {
        harness.openSettings()
        compose.setContent { WithTestArtwork { harness.Content() } }
        compose.waitForIdle()
        repeat(3) { press(Key.DirectionDown) }
        press(Key.DirectionRight)
        check("loading")
        walkSetup()
        walkList()
        walkActions()
        walkCapture()
    }

    private fun walkSetup() {
        val tsuyu = harness.system.value.defaultLauncher.tsuyu
        listOf(
            TsuyuProbe(),
            TsuyuProbe(installed = true, binder = true, apiVersion = 1),
            TsuyuProbe(installed = true),
            TsuyuProbe(installed = true, binder = true, apiVersion = 13),
        ).forEachIndexed { index, probe ->
            change { harness.launcher { copy(tsuyu = probe) } }
            check("tsuyu-$index")
        }
        change { harness.launcher { copy(tsuyu = tsuyu) }; harness.helper.value = RemoteKeysState.UNAVAILABLE }
        check("tv-unavailable")
        change { harness.helper.value = RemoteKeysState.CONNECTED }
        listOf(SystemControlState.INACTIVE, SystemControlState.PENDING, SystemControlState.BLOCKED, SystemControlState.UNAVAILABLE).forEach { state ->
            change { harness.service(state) }
            check("service-$state")
        }
        change { harness.service(SystemControlState.INACTIVE) }
        press(Key.Enter)
        check("service-failed")
        change { harness.service(SystemControlState.ACTIVE) }
    }

    private fun walkList() {
        val gone = RemoteAction.OpenApp("com.netflix.ninja")
        harness.remoteActions.unavailable += setOf(gone, RemoteAction.UseTv(TvFunction.LIVE_TV), RemoteAction.OpenInput("gone"))
        change { harness.choices.failToRead() }
        check("read-error")
        change {
            harness.choices.read(
                mapOf(
                    harness.addedKey to null,
                    harness.menuKey to gone,
                    RemoteHarness.key(KeyCodes.BUTTON_3) to RemoteAction.OpenInput("gone"),
                    RemoteHarness.key(183) to RemoteAction.OpenScreen(SygixScreen.UP_NEXT),
                    RemoteHarness.key(184) to RemoteAction.ResumeWatching,
                    RemoteHarness.key(222) to RemoteAction.UseTv(TvFunction.LIVE_TV),
                    RemoteHarness.key(229) to RemoteAction.KeepOriginal,
                ),
            )
            harness.gamepads.value = setOf(7)
            harness.otherApps.value = listOf(KeyApp("com.example.keys", "Mapper"))
        }
        check("list-top")
        repeat(LISTED) { press(Key.DirectionDown) }
        compose.onNodeWithTag("remote-reset").assertIsFocused()
        assertTrue(compose.onNodeWithTag("remote-reserved").getUnclippedBoundsInRoot().bottom <= 540.dp)
        check("list-bottom")
        press(Key.Enter)
        check("reset")
        press(Key.Back, "remote-reset-dialog")
        change { harness.gamepads.value = emptySet(); harness.otherApps.value = emptyList() }
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        compose.onNodeWithTag("remote-add").assertIsFocused()
        check("list")
    }

    private fun walkActions() {
        press(Key.Enter)
        change { harness.pressButton(KeyCodes.UNKNOWN, 4056) }
        compose.onNodeWithTag("remote-action-forget").assertExists()
        check("actions")
        listOf("applications", "screens", "tv").forEachIndexed { index, list ->
            repeat(if (index == 2) 2 else 1) { press(Key.DirectionDown, "remote-action-panel") }
            press(Key.Enter, "remote-action-panel")
            compose.onNodeWithTag("remote-action-list").assertExists()
            check(list)
            press(Key.Back, "remote-action-panel")
        }
        harness.choices.failing = true
        press(Key.DirectionDown, "remote-action-panel")
        press(Key.Enter, "remote-action-panel")
        compose.onNodeWithTag("remote-error-retry").assertIsFocused()
        check("write-error")
        harness.choices.failing = false
        press(Key.Enter)
    }

    private fun walkCapture() {
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        press(Key.Enter)
        check("capture")
        listOf(KeyCodes.VOLUME_UP, KeyCodes.DPAD_LEFT, KeyCodes.UNKNOWN).forEach { keyCode ->
            change { harness.pressButton(keyCode, scanCode = 0) }
            compose.onNodeWithTag("remote-capture-message").assertExists()
            check("capture-$keyCode")
        }
        change { harness.waitTenSeconds() }
        check("capture-none")
        press(Key.Enter, "remote-capture")
        change { harness.settle(); harness.foreground.value = false; harness.settle() }
        check("capture-kept")
    }

    private companion object {
        const val LISTED = 11
    }
}
