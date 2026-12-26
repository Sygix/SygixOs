/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.data.FakeUpdateController
import fr.sygix.sygixos.domain.AppLanguage
import fr.sygix.sygixos.domain.LanguageState
import fr.sygix.sygixos.domain.UpdateError
import fr.sygix.sygixos.domain.UpdateStatus
import fr.sygix.sygixos.domain.UpdateStep
import fr.sygix.sygixos.domain.candidate
import fr.sygix.sygixos.tracking.TrackingMovieFixture
import fr.sygix.sygixos.tracking.TrackingViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SettingsPaneFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var harness: SettingsHarness

    @After
    fun clear() = harness.clear()

    private fun press(key: Key) {
        compose.onNodeWithTag("settings-screen").performKeyInput { keyDown(key); keyUp(key) }
        compose.waitForIdle()
    }

    private fun assertFocused(tag: String) {
        compose.onNodeWithTag(tag).assertIsFocused()
    }

    private fun focusedTag(): String = compose.onAllNodes(isFocused()).fetchSemanticsNodes().joinToString { it.config.getOrNull(SemanticsProperties.TestTag) ?: "untagged" }

    private fun walkDownTo(tag: String) {
        repeat(12) { if (!focusedTag().startsWith(tag)) press(Key.DirectionDown) }
        assertTrue(focusedTag(), focusedTag().startsWith(tag))
    }

    private fun openCategory(name: String) {
        compose.showSettings(harness)
        walkDownTo("settings-category-$name")
        press(Key.DirectionRight)
    }

    private fun assertPane(category: String, rows: List<String>, entry: String = rows.first()) {
        openCategory(category)
        assertFocused(entry)
        press(Key.DirectionRight)
        assertFocused(entry)
        repeat(rows.size) { press(Key.DirectionUp) }
        rows.forEach { row ->
            assertFocused(row)
            press(Key.DirectionRight)
            assertFocused(row)
            press(Key.DirectionDown)
        }
        assertFocused(rows.last())
        press(Key.DirectionLeft)
        assertFocused("settings-category-$category")
        press(Key.DirectionRight)
        assertFocused(entry)
        press(Key.Back)
        assertEquals(1, harness.backs)
        compose.onNodeWithTag("settings-screen").assertDoesNotExist()
    }

    @Test
    fun `sources focus their first row, stop at their edges and close on back`() {
        harness = SettingsHarness()
        harness.install("Alpha", "Beta", "Gamma")
        assertPane("SOURCES", listOf("source-row-com.alpha", "source-row-com.beta", "source-row-com.gamma"))
    }

    @Test
    fun `an app uninstalled under the focus gives it to the first source`() {
        harness = SettingsHarness()
        harness.install("Alpha", "Beta", "Gamma")
        openCategory("SOURCES")
        press(Key.DirectionDown)
        assertFocused("source-row-com.beta")
        harness.uninstall("Beta")
        compose.waitForIdle()
        assertFocused("source-row-com.alpha")
        press(Key.DirectionDown)
        assertFocused("source-row-com.gamma")
        harness.uninstall("Gamma")
        compose.waitForIdle()
        assertFocused("source-row-com.alpha")
        press(Key.Back)
        assertEquals(1, harness.backs)
    }

    @Test
    fun `hidden apps focus their first app, stop at their edges and close on back`() {
        harness = SettingsHarness()
        harness.install("Alpha", "Beta")
        harness.hideInOrder("Alpha", "Beta")
        assertPane("HIDDEN", listOf("unhide-all", "hidden-row-com.beta", "hidden-row-com.alpha"), entry = "hidden-row-com.beta")
    }

    @Test
    fun `home screen focuses its first row, stops at its edges and closes on back`() {
        harness = SettingsHarness(launcherRow = true)
        assertPane("HOME_SCREEN", listOf("setting-upnext-visible", "setting-upnext-position", "setting-visual-motion", "setting-launcher-guide"))
    }

    @Test
    fun `language focuses the chosen language, stops at its edges and closes on back`() {
        harness = SettingsHarness()
        harness.languages.state = LanguageState(selected = AppLanguage.FRENCH, system = AppLanguage.FRENCH)
        assertPane("LANGUAGE", listOf("system", "de", "en", "es", "fr", "it").map { "setting-language-$it" }, entry = "setting-language-fr")
    }

    @Test
    fun `about focuses the check, gives it the focus of a withdrawn notice that disappears and closes on back`() {
        val updates = FakeUpdateController(UpdateStatus(step = UpdateStep.Failed(candidate("v0.0.3-rc.1"), UpdateError.Withdrawn)))
        harness = SettingsHarness(updates = updates)
        openCategory("ABOUT")
        assertFocused("update-check")
        press(Key.DirectionUp)
        assertFocused("update-check")
        press(Key.DirectionRight)
        assertFocused("update-check")
        press(Key.DirectionDown)
        assertFocused("update-withdrawn")
        updates.status.value = UpdateStatus()
        compose.waitForIdle()
        assertFocused("update-check")
        walkDownTo("license-row-")
        press(Key.Back)
        assertEquals(1, harness.backs)
    }

    private fun trackingTest(token: String?, test: suspend TestScope.(TrackingMovieFixture) -> Unit) = runTest {
        val fixture = TrackingMovieFixture(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)), savedToken = token) { testScheduler.currentTime }
        val viewModel = TrackingViewModel(fixture.runtime) {}
        val store = ViewModelStore().apply { put("tracking", viewModel) }
        harness = SettingsHarness(tracking = viewModel)
        try {
            runCurrent()
            fixture.runtime.controller.restore()
            runCurrent()
            test(fixture)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `tracking without a session focuses the provider, stops at its edges and closes on back`() = trackingTest(token = null) {
        assertPane("TRACKING", listOf("tracking-provider", "tracking-connect"))
    }

    @Test
    fun `tracking with a session focuses the sync, stops at its edges and closes on back`() = trackingTest(token = "fixture-token") {
        assertPane("TRACKING", listOf("tracking-sync", "tracking-country", "tracking-disconnect"))
    }

    @Test
    fun `a session that ends or starts under the focus gives it to the first tracking row`() = trackingTest(token = "fixture-token") { fixture ->
        openCategory("TRACKING")
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        assertFocused("tracking-disconnect")
        press(Key.Enter)
        runCurrent()
        compose.waitForIdle()
        assertFocused("tracking-provider")
        walkDownTo("tracking-connect")
        fixture.runtime.controller.connect("fixture-token")
        runCurrent()
        compose.waitForIdle()
        assertFocused("tracking-sync")
        press(Key.DirectionLeft)
        assertFocused("settings-category-TRACKING")
    }
}
