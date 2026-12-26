/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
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
import fr.sygix.sygixos.model.TsuyuRefusal
import fr.sygix.sygixos.ui.settings.LauncherSystemActions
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
    private val stopped = DefaultLauncherState(snapshot = HomeScreenSnapshot(), route = SetupRoute.TSUYU, plan = SetupPhase.entries, tsuyu = TsuyuProbe(installed = true))
    private val running = stopped.copy(screen = SetupScreen.TSUYU_AUTHORIZE, tsuyu = TsuyuProbe(installed = true, binder = true, apiVersion = 13))
    private val guides = mapOf(
        "Android" to stopped.copy(screen = SetupScreen.AUTHORIZE),
        "Android refused" to stopped.copy(screen = SetupScreen.AUTHORIZE, error = true),
        "start" to stopped.copy(screen = SetupScreen.TSUYU_START),
        "authorize" to running,
        "refused" to running.copy(tsuyuRefusal = TsuyuRefusal.REFUSED),
        "no more requests" to running.copy(tsuyuRefusal = TsuyuRefusal.NO_MORE_REQUESTS),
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
        val shown = mutableStateOf(LauncherSystemState(defaultLauncher = guides.values.first()))
        compose.setContent { SygixOsTheme { Box(Modifier.fillMaxSize()) { DefaultLauncherPanel(shown.value, LauncherSystemActions()) } } }
        guides.forEach { (guide, launcher) ->
            compose.runOnIdle { shown.value = LauncherSystemState(defaultLauncher = launcher) }
            compose.waitForIdle()
            compose.assertNoTextIsCut(guide)
            val screen = compose.onNode(isRoot()).fetchSemanticsNode().size
            val panel = compose.onNodeWithTag(defaultLauncherView(shown.value).tag).fetchSemanticsNode()
            assertTrue("$guide: ${panel.boundsInRoot}", panel.boundsInRoot.top > 0 && panel.boundsInRoot.bottom < screen.height && panel.boundsInRoot.height.toInt() == panel.size.height)
        }
    }
}
