/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.assertNoTextIsCut
import fr.sygix.sygixos.core.designsystem.SygixOsTheme
import fr.sygix.sygixos.domain.TsuyuProbe
import fr.sygix.sygixos.model.DefaultLauncherState
import fr.sygix.sygixos.model.HomeScreenSnapshot
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.model.SetupPhase
import fr.sygix.sygixos.model.SetupRoute
import fr.sygix.sygixos.model.SetupScreen
import fr.sygix.sygixos.model.SetupStep
import fr.sygix.sygixos.model.SetupStepState
import fr.sygix.sygixos.model.SystemControlState
import fr.sygix.sygixos.model.TsuyuRefusal
import fr.sygix.sygixos.ui.settings.LauncherSystemActions
import fr.sygix.sygixos.ui.settings.RowGap
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupGuideTextsTest {
    @get:Rule val compose = createComposeRule()
    private val system = LauncherSystemState(accessibility = SystemControlState.INACTIVE, accessibilityTried = true, overlay = SystemControlState.INACTIVE, bootEnabled = true)
    private val stopped = DefaultLauncherState(snapshot = HomeScreenSnapshot(vendorManager = true), route = SetupRoute.TSUYU, plan = SetupPhase.entries, tsuyu = TsuyuProbe(installed = true))
    private val running = stopped.copy(screen = SetupScreen.TSUYU_AUTHORIZE, tsuyu = TsuyuProbe(installed = true, binder = true, apiVersion = 13))
    private val guides = mapOf(
        "choice" to stopped.copy(screen = SetupScreen.CHOICE),
        "permissions" to stopped.copy(screen = SetupScreen.MANUAL),
        "panel" to stopped.copy(screen = SetupScreen.PANEL),
        "Android" to stopped.copy(screen = SetupScreen.AUTHORIZE),
        "Android refused" to stopped.copy(screen = SetupScreen.AUTHORIZE, error = true),
        "start" to stopped.copy(screen = SetupScreen.TSUYU_START),
        "authorize" to running,
        "refused" to running.copy(tsuyuRefusal = TsuyuRefusal.REFUSED),
        "no more requests" to running.copy(tsuyuRefusal = TsuyuRefusal.NO_MORE_REQUESTS),
        "home failed" to stopped.copy(screen = SetupScreen.FAILED, steps = mapOf(SetupStep.VENDOR_BOOT to SetupStepState.DONE, SetupStep.HOME to SetupStepState.FAILED, SetupStep.VERIFY to SetupStepState.CANCELLED)),
        "boot failed" to stopped.copy(screen = SetupScreen.FAILED, steps = mapOf(
            SetupStep.VENDOR_BOOT to SetupStepState.FAILED, SetupStep.HOME to SetupStepState.DONE, SetupStep.VERIFY to SetupStepState.FAILED,
            SetupStep.ACCESSIBILITY to SetupStepState.DONE, SetupStep.OVERLAY to SetupStepState.DONE, SetupStep.BOOT to SetupStepState.DONE,
        )),
        "running after a closed port" to running.copy(screen = SetupScreen.CHOICE, portUnreachable = true),
    )

    @Test
    @Config(qualifiers = "en-w960dp-h540dp-xhdpi")
    fun `the guides fit in English`() = walk()

    @Test
    @Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
    fun `the guides fit in French`() = walk()

    @Test
    @Config(qualifiers = "de-w960dp-h540dp-xhdpi")
    fun `the guides fit in German`() = walk()

    @Test
    @Config(qualifiers = "es-w960dp-h540dp-xhdpi")
    fun `the guides fit in Spanish`() = walk()

    @Test
    @Config(qualifiers = "it-w960dp-h540dp-xhdpi")
    fun `the guides fit in Italian`() = walk()

    private fun walk() {
        val shown = mutableStateOf(system.copy(defaultLauncher = guides.values.first()))
        compose.setContent { SygixOsTheme { Box(Modifier.fillMaxSize()) { DefaultLauncherPanel(shown.value, LauncherSystemActions()) } } }
        guides.forEach { (guide, launcher) ->
            compose.runOnIdle { shown.value = system.copy(defaultLauncher = launcher) }
            compose.waitForIdle()
            compose.assertNoTextIsCut(guide)
            assertStatesStandApart(guide, defaultLauncherView(shown.value))
            val screen = compose.onNode(isRoot()).fetchSemanticsNode().size
            val panel = compose.onNodeWithTag(defaultLauncherView(shown.value).tag).fetchSemanticsNode()
            assertTrue("$guide: ${panel.boundsInRoot}", panel.boundsInRoot.top > 0 && panel.boundsInRoot.bottom < screen.height && panel.boundsInRoot.height.toInt() == panel.size.height)
        }
    }

    private fun assertStatesStandApart(guide: String, view: SetupPanelView) = view.rows.filter { it.status != 0 }.forEach { row ->
        val (state, texts) = compose.onAllNodes(hasAnyAncestor(hasTestTag(row.tag)), useUnmergedTree = true).fetchSemanticsNodes().partition {
            val tag = it.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
            tag.startsWith("${row.tag}-state") || tag.startsWith("${row.tag}-icon")
        }
        val gap = state.minOf { it.boundsInRoot.left } - texts.maxOf { it.boundsInRoot.right }
        assertTrue("$guide, ${row.tag}: $gap", gap >= with(compose.density) { RowGap.toPx() })
    }
}
