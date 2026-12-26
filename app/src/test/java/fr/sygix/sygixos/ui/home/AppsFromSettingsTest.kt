/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.AppUninstaller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class AppsFromSettingsTest : RemoteKeys {
    @get:Rule
    override val compose = createAndroidComposeRule<ComponentActivity>()

    override val keyTarget get() = listOf(PANEL, MENU).firstOrNull { compose.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }

    private lateinit var harness: AddAppsHarness
    private lateinit var uninstaller: AppUninstaller

    private fun openApps(vararg apps: TvApp, prepare: AddAppsHarness.() -> Unit = {}) {
        harness = AddAppsHarness(*apps).apply(prepare)
        uninstaller = AppUninstaller(CoroutineScope(Dispatchers.Unconfined), harness.repo::refreshApp)
        harness.onUninstall = { uninstaller.request(compose.activity, it) }
        compose.setContent { harness.Home(Zone.HERO) }
        compose.waitForIdle()
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        focused("settings-category-APPS")
        press(Key.DirectionRight)
    }

    @After
    fun clear() = harness.clear()

    private fun change(action: AddAppsHarness.() -> Unit) {
        compose.runOnIdle { harness.action() }
        compose.waitForIdle()
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag)

    private fun row(name: String) = "apps-row-com.${name.lowercase()}"

    private fun focused(tag: String) = node(tag).assertIsFocused().assertIsDisplayed()

    private fun absent(vararg tags: String) = tags.forEach { node(it).assertDoesNotExist() }

    private fun top(tag: String) = node(tag).fetchSemanticsNode().positionInRoot.y

    private fun search(text: String) {
        focused("search-field")
        press(Key.Enter)
        node("search-field").performTextInput(text)
        node("search-field").performImeAction()
        compose.waitForIdle()
    }

    private fun openPanel() {
        focused("apps-add")
        press(Key.DirectionCenter)
        node(PANEL).assertExists()
    }

    @Test
    fun `Back gives the button the focus, whether an app was added or not`() {
        openApps(tvApp("Alpha"), tvApp("Beta"), phoneApp("One"), phoneApp("Two")) { hide("Beta") }
        openPanel()
        press(Key.Back)
        absent(PANEL)
        openPanel()
        press(Key.Enter)
        press(Key.Enter)
        press(Key.Back)
        absent(PANEL, row("Two"))
        focused("apps-add")
        node(row("Beta")).assertIsOn()
        node(row("One")).assertIsOn()
        assertEquals(listOf("Alpha", "Beta", "One"), harness.grid())
        press(Key.DirectionDown)
        focused(row("Beta"))
    }

    @Test
    fun `the panel that has nothing left to add gives the focus to the last added app`() {
        openApps(tvApp("Alpha"), tvApp("Beta"), tvApp("Gamma"), phoneApp("One"), phoneApp("Two"))
        openPanel()
        press(Key.DirectionDown)
        press(Key.Enter)
        press(Key.Enter)
        absent(PANEL, "apps-add")
        focused(row("One"))
        assertEquals(listOf("Alpha", "Beta", "Gamma", "Two", "One"), harness.grid())
        press(Key.DirectionUp)
        focused(row("Gamma"))
    }

    @Test
    fun `the line of the last added app is shown even far below the button`() {
        openApps(*(10..29).map { tvApp("App$it") }.toTypedArray(), phoneApp("Zero"))
        press(Key.DirectionDown)
        openPanel()
        press(Key.Enter)
        absent(PANEL)
        focused(row("Zero"))
    }

    @Test
    fun `the last app uninstalled while the panel is open leaves the focus to the first line`() {
        openApps(tvApp("Alpha"), tvApp("Beta"), phoneApp("One"))
        openPanel()
        change { uninstall("One") }
        absent(PANEL, "apps-add")
        focused(row("Alpha"))
    }

    @Test
    fun `a search that hides the added app gives the focus to the first line, or to the field`() {
        openApps(*List(8) { tvApp("App$it") }.toTypedArray(), phoneApp("One"))
        search("5")
        press(Key.DirectionDown)
        openPanel()
        press(Key.Enter)
        absent(PANEL)
        focused(row("App5"))
        change { install(phoneApp("Two")) }
        press(Key.DirectionLeft)
        press(Key.DirectionUp)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        search("nothing")
        press(Key.DirectionDown)
        openPanel()
        press(Key.Enter)
        absent(PANEL)
        focused("search-field")
        node("search-no-result").assertExists()
    }

    @Test
    fun `an app removed by its switch then added by the panel forgets its pin and its place`() {
        openApps(tvApp("Alpha"), tvApp("Beta"), phoneApp("One"), phoneApp("Two")) {
            add("One")
            move("One", -2)
            pin("One")
        }
        repeat(3) { press(Key.DirectionDown) }
        focused(row("One"))
        press(Key.Enter)
        node(row("One")).assertIsOff()
        repeat(3) { press(Key.DirectionUp) }
        openPanel()
        press(Key.Enter)
        press(Key.Back)
        node(row("One")).assertIsOn()
        assertEquals(listOf("Alpha", "Beta", "One"), harness.grid())
        assertEquals(emptyList<String>(), harness.dock())
    }

    @Test
    fun `Home closes the panel or the menu with the settings, and keeps the added app`() {
        openApps(tvApp("Alpha"), phoneApp("One"), phoneApp("Two"))
        openPanel()
        press(Key.Enter)
        change { homePresses++ }
        absent(PANEL, "settings-screen")
        focused("zone-hero")
        assertEquals(listOf("Alpha", "One"), harness.grid())
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        compose.hold(row("Alpha"))
        node(MENU).assertExists()
        change { homePresses++ }
        absent(MENU, "settings-screen")
        focused("zone-hero")
    }

    private fun actions() = compose.onAllNodes(SemanticsMatcher("action") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("menu-action-") == true })
        .fetchSemanticsNodes().sortedBy { it.positionInRoot.y }.map { it.config[SemanticsProperties.TestTag].removePrefix("menu-action-") }

    private fun openMenu(name: String, vararg expected: String) {
        focused(row(name))
        compose.hold(row(name))
        assertEquals(expected.toList(), actions())
        focused("menu-action-${expected.first()}")
    }

    private fun choose(action: String) {
        repeat(actions().indexOf(action)) { press(Key.DirectionDown) }
        focused("menu-action-$action")
        press(Key.DirectionCenter)
    }

    @Test
    fun `holding OK opens the menu of the grid without moving, and switches nothing`() {
        openApps(tvApp("Alpha"), tvApp("Beta"), phoneApp("One"), tvApp("System").copy(system = true)) {
            hide("Beta")
            add("One")
        }
        press(Key.DirectionDown)
        openMenu("Beta", "uninstall")
        press(Key.Back)
        absent(MENU)
        focused(row("Beta"))
        node(row("Beta")).assertIsOff()

        press(Key.DirectionDown)
        openMenu("Alpha", "pin", "hide", "uninstall")
        node("menu-title").assertTextEquals("Alpha")
        choose("pin")
        absent(MENU)
        focused(row("Alpha"))
        assertEquals(listOf("Alpha"), harness.dock())
        openMenu("Alpha", "pin", "hide", "uninstall")
        choose("hide")
        absent(MENU)
        focused(row("Alpha"))
        node(row("Alpha")).assertIsOff()
        assertEquals(listOf("One", "System"), harness.grid().sorted())
        press(Key.Enter)
        node(row("Alpha")).assertIsOn()
        assertEquals(listOf("Alpha"), harness.dock())

        press(Key.DirectionDown)
        openMenu("One", "pin", "remove", "uninstall")
        choose("remove")
        focused(row("One"))
        node(row("One")).assertIsOff()

        press(Key.DirectionDown)
        openMenu("System", "pin", "hide", "uninstall")
        choose("uninstall")
        node("menu-uninstall-system").assertTextEquals("Application du système")
        focused("menu-action-uninstall")
        press(Key.Back)
        focused(row("System"))
        node(row("System")).assertIsOn()
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test
    fun `the menu of a found app keeps the search`() {
        openApps(*List(8) { tvApp("App$it") }.toTypedArray())
        search("5")
        press(Key.DirectionDown)
        openMenu("App5", "pin", "hide", "uninstall")
        press(Key.Back)
        focused(row("App5"))
        absent(row("App4"))
    }

    @Test
    fun `an app uninstalled while its menu is open closes it`() {
        openApps(tvApp("Alpha"), tvApp("Beta"))
        openMenu("Alpha", "pin", "hide", "uninstall")
        change { uninstall("Alpha") }
        absent(MENU, row("Alpha"))
        focused(row("Beta"))
        change { install(tvApp("Alpha")) }
        absent(MENU)
    }

    private fun askToUninstall(name: String) {
        openMenu(name, "pin", "hide", "uninstall")
        choose("uninstall")
        absent(MENU)
        val request = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_DELETE, request.action)
        assertEquals("package:com.${name.lowercase()}", request.dataString)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    private fun leaveAndComeBack(during: Lifecycle.State, meanwhile: () -> Unit = {}) {
        compose.activityRule.scenario.moveToState(during)
        meanwhile()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.runOnIdle { uninstaller.onReturn() }
        compose.waitForIdle()
    }

    @Test
    fun `cancelling the request of Android comes back to the same line at the same height`() {
        openApps(*(10..29).map { tvApp("App$it") }.toTypedArray())
        repeat(12) { press(Key.DirectionDown) }
        press(Key.DirectionUp)
        val height = top(row("App20"))
        for (during in listOf(Lifecycle.State.STARTED, Lifecycle.State.CREATED)) {
            askToUninstall("App20")
            leaveAndComeBack(during)
            focused(row("App20"))
            assertEquals(height, top(row("App20")), 0.5f)
        }
        assertNull(ShadowToast.getLatestToast())
    }

    @Test
    fun `an uninstalled app leaves its line to the next one, only once it is gone`() {
        openApps(*(10..29).map { tvApp("App$it") }.toTypedArray())
        repeat(12) { press(Key.DirectionDown) }
        press(Key.DirectionUp)
        val height = top(row("App20"))
        askToUninstall("App20")
        leaveAndComeBack(Lifecycle.State.CREATED) { harness.installed.uninstall("com.app20") }
        absent(row("App20"))
        focused(row("App21"))
        assertEquals(height, top(row("App21")), 0.5f)
        askToUninstall("App21")
        leaveAndComeBack(Lifecycle.State.STARTED)
        focused(row("App21"))
        change { uninstall("App21") }
        absent(row("App21"))
        focused(row("App22"))
        assertEquals(height, top(row("App22")), 0.5f)
    }

    @Test
    fun `a request that cannot be opened shows the message and keeps the focus`() {
        openApps(tvApp("Alpha"), tvApp("Beta"))
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true)
        openMenu("Alpha", "pin", "hide", "uninstall")
        choose("uninstall")
        absent(MENU)
        assertEquals("Impossible de désinstaller Alpha", ShadowToast.getTextOfLatestToast())
        focused(row("Alpha"))
    }

    private companion object {
        const val PANEL = "add-app-panel"
        const val MENU = "app-menu"
    }
}
