/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.core.designsystem.FastNavigationHost
import fr.sygix.sygixos.data.KeyApp
import fr.sygix.sygixos.domain.KeyCaptureState
import fr.sygix.sygixos.domain.KeyCodes
import fr.sygix.sygixos.domain.PackageState
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.TvFunction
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
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class RemoteActionsTest : RemoteKeys {
    @get:Rule override val compose = createComposeRule()
    override val keyTarget = "settings-screen"
    private val harness = RemoteHarness()
    private val settings = RemoteAction.UseTv(TvFunction.SETTINGS)

    @Before
    fun read() = harness.choices.read()

    @After
    fun clear() = harness.clear()

    private fun open() {
        harness.openSettings()
        compose.setContent { WithTestArtwork { FastNavigationHost { harness.Content() } } }
        compose.waitForIdle()
        repeat(3) { press(Key.DirectionDown) }
        press(Key.DirectionRight)
    }

    private fun change(action: suspend () -> Unit) {
        compose.runOnIdle { runBlocking { action() } }
        compose.waitForIdle()
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag)
    private fun focused(tag: String) = node(tag).assertIsFocused()
    private fun absent(vararg tags: String) = tags.forEach { node(it).assertDoesNotExist() }
    private fun text(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)

    private fun openRow(row: String) {
        repeat(8) { if (node(row).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) != true) press(Key.DirectionDown) }
        focused(row)
        press(Key.Enter)
        node("remote-action-panel").assertExists()
    }

    private fun inPanel(key: Key) = press(key, "remote-action-panel")
    private fun inCapture(key: Key) = press(key, "remote-capture")

    private fun pressOnTv(code: Int) {
        val tv = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.runOnIdle { listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { tv.injectInputEvent(KeyEvent(it, code), true) } }
        compose.waitForIdle()
    }

    private fun checked() = compose.onAllNodes(isSelected() and hasAnyAncestor(hasTestTag("remote-action-panel"))).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.TestTag] }

    @Test
    fun `a direct choice is saved, closes the panel and shows on the focused row`() {
        open()
        openRow("remote-key-176")
        text("remote-panel-title").assertTextEquals("Réglages")
        text("remote-panel-description").assertTextEquals("Choisissez ce que fait cette touche.")
        text("remote-key-code").assertTextEquals("Code 176")
        text("remote-panel-hint").assertTextEquals("Retour : fermer")
        focused("remote-action-tv").assertIsSelected()
        val entries = listOf("origin", "app", "screen", "resume", "tv", "none").map { "remote-action-$it" }
        repeat(6) { inPanel(Key.DirectionUp) }
        entries.forEach { focused(it); inPanel(Key.DirectionLeft); inPanel(Key.DirectionRight); focused(it); inPanel(Key.DirectionDown) }
        focused(entries.last())
        absent("remote-action-forget")
        inPanel(Key.Enter)
        absent("remote-action-panel")
        focused("remote-key-176").shows("Ne rien faire")
        assertEquals(mapOf(harness.settingsKey to RemoteAction.DoNothing), harness.choices.stored)

        openRow("remote-key-176")
        focused("remote-action-none")
        repeat(2) { inPanel(Key.DirectionUp) }
        inPanel(Key.Enter)
        focused("remote-key-176").shows("Reprendre la lecture")
    }

    @Test
    fun `a key pressed before the panel receives them leaves the list behind in place`() {
        open()
        openRow("remote-key-176")
        listOf(Key.DirectionDown, Key.DirectionLeft, Key.Back).forEach { press(it) }
        focused("remote-key-176")
        focused("remote-action-tv")
        inPanel(Key.DirectionDown)
        focused("remote-action-none")
    }

    @Test
    fun `the window of the panels receives the keys of the TV`() {
        open()
        openRow("remote-key-176")
        pressOnTv(KeyEvent.KEYCODE_DPAD_DOWN)
        focused("remote-action-none")
        pressOnTv(KeyEvent.KEYCODE_DPAD_CENTER)
        absent("remote-action-panel")
        focused("remote-key-176").shows("Ne rien faire")

        pressOnTv(KeyEvent.KEYCODE_DPAD_CENTER)
        focused("remote-action-none")
        pressOnTv(KeyEvent.KEYCODE_BACK)
        absent("remote-action-panel")
        focused("remote-key-176")
        node("settings-screen").assertExists()

        repeat(5) { pressOnTv(KeyEvent.KEYCODE_DPAD_DOWN) }
        focused("remote-reset")
        pressOnTv(KeyEvent.KEYCODE_DPAD_CENTER)
        focused("remote-reset-cancel")
        pressOnTv(KeyEvent.KEYCODE_DPAD_RIGHT)
        focused("remote-reset-accept")
        pressOnTv(KeyEvent.KEYCODE_DPAD_CENTER)
        absent("remote-reset-dialog", "remote-reset")
        assertEquals(mapOf(harness.settingsKey to null), harness.choices.stored)
    }

    @Test
    fun `a button without effect has nothing checked until its original function is chosen`() {
        harness.remoteActions.unavailable += RemoteAction.UseTv(TvFunction.LIVE_TV)
        open()
        change { harness.change("com.example.guide", PackageState.ABSENT) }
        node("remote-key-172").shows("Sans effet")
        openRow("remote-key-172")
        assertEquals(emptyList<String>(), checked())
        focused("remote-action-origin")
        inPanel(Key.Enter)
        focused("remote-key-172").shows("Fonction d'origine")
        press(Key.Enter)
        assertEquals(listOf("remote-action-origin"), checked())
    }

    @Test
    fun `a button left to another app has nothing checked`() {
        harness.otherApps.value = listOf(KeyApp("com.example.keys", "Mapper"))
        open()
        node("remote-key-176").shows("Laissée à Mapper")
        openRow("remote-key-176")
        assertEquals(emptyList<String>(), checked())
        focused("remote-action-origin")
    }

    @Test
    fun `each list saves its target and marks it the next time`() {
        open()
        openRow("remote-key-176")
        repeat(3) { inPanel(Key.DirectionUp) }
        focused("remote-action-app")
        inPanel(Key.Enter)
        text("remote-panel-title").assertTextEquals("Ouvrir une application")
        text("remote-panel-description").assertTextEquals("Touche Réglages")
        text("remote-panel-hint").assertTextEquals("Retour : revenir aux actions")
        absent("remote-key-code")
        focused("remote-target-app:com.example.music")
        inPanel(Key.DirectionUp)
        focused("remote-target-app:com.example.music")
        inPanel(Key.DirectionDown)
        inPanel(Key.DirectionDown)
        focused("remote-target-app:com.example.player")
        inPanel(Key.Enter)
        assertEquals(RemoteAction.OpenApp(harness.player.packageName), harness.choices.stored[harness.settingsKey])
        focused("remote-key-176")

        openRow("remote-key-176")
        focused("remote-action-app")
        inPanel(Key.Enter)
        focused("remote-target-app:com.example.player").assertIsSelected()
        inPanel(Key.Back)
        focused("remote-action-app")
        inPanel(Key.DirectionDown)
        inPanel(Key.Enter)
        text("remote-panel-title").assertTextEquals("Écran de SygixOs")
        SygixScreen.entries.forEach { node("remote-target-${RemoteAction.OpenScreen(it).stored}").assertExists() }
        inPanel(Key.DirectionDown)
        inPanel(Key.Enter)
        assertEquals(RemoteAction.OpenScreen(SygixScreen.entries[1]), harness.choices.stored[harness.settingsKey])

        openRow("remote-key-176")
        repeat(2) { inPanel(Key.DirectionDown) }
        focused("remote-action-tv")
        inPanel(Key.Enter)
        focused("remote-target-${settings.stored}").shows("Réglages Android")
        repeat(2) { inPanel(Key.DirectionDown) }
        focused("remote-target-${RemoteAction.OpenInput("hdmi1").stored}").shows("Console", "HDMI 1")
        node("remote-target-${RemoteAction.OpenInput("hdmi2").stored}").shows("HDMI 2")
        inPanel(Key.Enter)
        focused("remote-key-176").shows("Console")
    }

    @Test
    fun `the screens of SygixOs are spaced like the actions`() {
        open()
        openRow("remote-key-176")
        repeat(2) { inPanel(Key.DirectionUp) }
        val actions = step("remote-action-app", "remote-action-screen")
        inPanel(Key.Enter)
        assertEquals(actions, step("remote-target-${RemoteAction.OpenScreen(SygixScreen.HOME).stored}", "remote-target-${RemoteAction.OpenScreen(SygixScreen.UP_NEXT).stored}"))
    }

    private fun step(first: String, second: String) = node(second).getUnclippedBoundsInRoot().top - node(first).getUnclippedBoundsInRoot().top

    @Test
    fun `Back returns to the entry that opened the list, then closes without a change`() {
        harness.upNext.value = false
        open()
        openRow("remote-key-176")
        repeat(2) { inPanel(Key.DirectionUp) }
        inPanel(Key.Enter)
        node("remote-action-list").assertExists()
        absent("remote-target-${RemoteAction.OpenScreen(SygixScreen.UP_NEXT).stored}")
        inPanel(Key.Back)
        absent("remote-action-list")
        focused("remote-action-screen")
        inPanel(Key.Back)
        absent("remote-action-panel")
        focused("remote-key-176")
        assertTrue(harness.choices.stored.isEmpty())
        node("settings-screen").assertExists()
    }

    @Test
    fun `a default key looks like the same choice made by the user`() {
        open()
        val row = node("remote-key-176").texts()
        openRow("remote-key-176")
        val panel = node("remote-action-panel").texts()
        assertEquals(listOf("remote-action-tv"), checked())
        inPanel(Key.Back)
        change { harness.choices.choose(harness.settingsKey, settings) }
        assertEquals(row, node("remote-key-176").texts())
        openRow("remote-key-176")
        assertEquals(panel, node("remote-action-panel").texts())
        assertEquals(listOf("remote-action-tv"), checked())
        repeat(4) { inPanel(Key.DirectionUp) }
        focused("remote-action-origin")
        inPanel(Key.Enter)
        node("remote-key-176").shows("Fonction d'origine")
        change { harness.choices.restoreAll() }
        node("remote-key-176").shows("Réglages Android")
        absent("remote-reset")
    }

    @Test
    fun `an original function is named after its action`() {
        open()
        change { harness.change(harness.stockHome, PackageState.ACTIVE) }
        node("remote-key-176").shows("Réglages Android · d'origine")
        openRow("remote-key-176")
        focused("remote-action-origin").assertIsSelected()
        node("remote-action-origin").shows("Réglages Android")
    }

    @Test
    fun `a missing target keeps its choice, named in the row`() {
        val gone = RemoteAction.OpenApp("com.netflix.ninja")
        harness.remoteActions.unavailable += gone
        harness.choices.read(mapOf(harness.settingsKey to gone))
        open()
        node("remote-key-176").shows("Application absente · Netflix")
        openRow("remote-key-176")
        focused("remote-action-app").assertIsSelected()
        inPanel(Key.Back)
        harness.remoteActions.unavailable -= gone
        change { harness.change(gone.packageName, PackageState.ACTIVE) }
        node("remote-key-176").shows("Ouvrir Netflix")
    }

    @Test
    fun `only an added key can be removed, the focus goes to the nearest row`() {
        harness.choices.read(mapOf(harness.addedKey to null))
        open()
        openRow("remote-key-0-4056")
        text("remote-panel-title").assertTextEquals("Touche 4056")
        text("remote-key-code").assertTextEquals("Code 0 · matériel 4056")
        focused("remote-action-origin")
        inPanel(Key.DirectionDown)
        inPanel(Key.Enter)
        text("remote-panel-description").assertTextEquals("Touche 4056")
        inPanel(Key.Back)
        repeat(6) { inPanel(Key.DirectionDown) }
        focused("remote-action-forget")
        inPanel(Key.Enter)
        absent("remote-key-0-4056", "remote-action-panel")
        focused("remote-key-176")
        assertTrue(harness.choices.stored.isEmpty())
    }

    @Test
    fun `the buttons are restored only after the dialog is accepted`() {
        harness.choices.read(mapOf(harness.settingsKey to RemoteAction.DoNothing, harness.addedKey to RemoteAction.ResumeWatching))
        open()
        repeat(5) { press(Key.DirectionDown) }
        focused("remote-reset")
        press(Key.Enter)
        text("remote-panel-title").assertTextEquals("Rétablir toutes les touches ?")
        focused("remote-reset-cancel")
        press(Key.DirectionLeft, "remote-reset-dialog")
        focused("remote-reset-cancel")
        press(Key.Enter, "remote-reset-dialog")
        absent("remote-reset-dialog")
        focused("remote-reset")
        press(Key.Enter)
        press(Key.Back, "remote-reset-dialog")
        focused("remote-reset")
        node("remote-key-176").shows("Ne rien faire")
        press(Key.Enter)
        press(Key.DirectionRight, "remote-reset-dialog")
        focused("remote-reset-accept")
        press(Key.Enter, "remote-reset-dialog")
        absent("remote-reset-dialog", "remote-reset")
        focused("remote-key-0-4056").shows("Fonction d'origine")
        node("remote-key-176").shows("Réglages Android")
        assertEquals(mapOf(harness.settingsKey to null, harness.addedKey to null), harness.choices.stored)
    }

    @Test
    fun `a choice that cannot be saved is not shown and can be tried again`() {
        open()
        harness.choices.failing = true
        openRow("remote-key-176")
        inPanel(Key.DirectionDown)
        inPanel(Key.Enter)
        node("remote-error").shows("Votre choix n'a pas pu être enregistré")
        focused("remote-error-retry")
        node("remote-key-176").shows("Réglages Android")
        press(Key.Enter)
        focused("remote-error-retry")
        harness.choices.failing = false
        press(Key.Enter)
        absent("remote-error", "remote-error-retry")
        focused("remote-key-176").shows("Ne rien faire")
    }

    @Test
    fun `a pressed button opens its actions, then its row has the focus`() {
        open()
        press(Key.Enter)
        text("remote-panel-title").assertTextEquals("Appuyez sur la touche à régler")
        text("remote-panel-description").assertTextEquals("Elle ne lancera rien pendant ces 10 secondes.")
        text("remote-capture-seconds").assertTextEquals("10 s")
        text("remote-panel-hint").assertTextEquals("Retour : annuler")
        change { assertTrue(harness.pressButton(KeyCodes.UNKNOWN, 4056)) }
        absent("remote-capture")
        text("remote-panel-title").assertTextEquals("Touche 4056")
        focused("remote-action-origin").assertIsSelected()
        node("remote-action-forget").assertExists()
        inPanel(Key.Back)
        focused("remote-key-0-4056").shows("Fonction d'origine")
        assertEquals(mapOf(harness.addedKey to null), harness.choices.stored)
        assertEquals(KeyCaptureState.Off, harness.capture.state.value)
    }

    @Test
    fun `a button listed without its hardware code opens its own line`() {
        open()
        press(Key.Enter)
        change { harness.pressButton(KeyCodes.SETTINGS) }
        focused("remote-action-tv").assertIsSelected()
        text("remote-key-code").assertTextEquals("Code 176")
        assertTrue(harness.choices.stored.isEmpty())
        inPanel(Key.DirectionDown)
        inPanel(Key.Enter)
        focused("remote-key-176").shows("Ne rien faire")
        absent("remote-key-176-141")
        assertEquals(mapOf(harness.settingsKey to RemoteAction.DoNothing), harness.choices.stored)
    }

    @Test
    fun `a button already listed with its hardware code opens this line`() {
        val exact = RemoteHarness.key(KeyCodes.SETTINGS, RemoteHarness.SCAN_CODE)
        harness.choices.read(mapOf(exact to RemoteAction.ResumeWatching))
        open()
        press(Key.Enter)
        change { harness.pressButton(KeyCodes.SETTINGS) }
        focused("remote-action-resume").assertIsSelected()
        inPanel(Key.Back)
        focused("remote-key-176-141")
        assertEquals(mapOf(exact to RemoteAction.ResumeWatching), harness.choices.stored)
    }

    @Test
    fun `a known button added while the original home is active stays one line that acts once it is disabled`() {
        open()
        change { harness.change(harness.stockHome, PackageState.ACTIVE) }
        absent("remote-key-83")
        press(Key.Enter)
        change { harness.pressButton(KeyCodes.NOTIFICATION) }
        text("remote-key-code").assertTextEquals("Code 83")
        focused("remote-action-origin")
        assertEquals(mapOf(RemoteHarness.key(KeyCodes.NOTIFICATION) to null), harness.choices.stored)
        repeat(3) { inPanel(Key.DirectionDown) }
        inPanel(Key.Enter)
        focused("remote-key-83")
        change { harness.change(harness.stockHome, PackageState.DISABLED) }
        focused("remote-key-83").shows("Reprendre la lecture")
        absent("remote-key-83-141")
        assertEquals(RemoteAction.ResumeWatching, harness.actionOf(KeyCodes.NOTIFICATION))
    }

    @Test
    fun `another button of the same unknown Android code gets its own line`() {
        val other = RemoteHarness.key(200, 88)
        harness.choices.read(mapOf(other to null))
        open()
        press(Key.Enter)
        change { harness.pressButton(200) }
        inPanel(Key.Back)
        focused("remote-key-200-141")
        assertEquals(setOf(other, RemoteHarness.key(200, RemoteHarness.SCAN_CODE)), harness.choices.stored.keys)
    }

    @Test
    fun `a button that cannot be set gives its reason and the wait goes on`() {
        open()
        press(Key.Enter)
        absent("remote-capture-message")
        change { assertFalse(harness.pressButton(KeyCodes.DPAD_LEFT)) }
        inCapture(Key.DirectionLeft)
        node("remote-capture-message").shows("Cette touche sert à naviguer")
        change { assertFalse(harness.pressButton(KeyCodes.VOLUME_UP)) }
        node("remote-capture-message").shows("Les touches de volume ne peuvent pas être modifiées")
        change { harness.pressButton(KeyCodes.UNKNOWN, scanCode = 0) }
        node("remote-capture-message").shows("Cette touche ne peut pas être reconnue")
        inCapture(Key.Back)
        absent("remote-capture", "remote-action-panel")
        focused("remote-add")
        assertEquals(KeyCaptureState.Off, harness.capture.state.value)
        assertTrue(harness.choices.stored.isEmpty())
    }

    @Test
    fun `without a button the wait ends with another try`() {
        open()
        press(Key.Enter)
        change { harness.waitTenSeconds() }
        text("remote-panel-title").assertTextEquals("Aucune touche reçue")
        focused("remote-capture-retry")
        inCapture(Key.DirectionUp)
        inCapture(Key.DirectionDown)
        inCapture(Key.DirectionRight)
        focused("remote-capture-retry")
        inCapture(Key.DirectionLeft)
        inCapture(Key.DirectionLeft)
        focused("remote-capture-close")
        inCapture(Key.DirectionRight)
        inCapture(Key.Enter)
        assertTrue(harness.capture.state.value is KeyCaptureState.Waiting)
        absent("remote-capture-retry")
        change { harness.waitTenSeconds() }
        inCapture(Key.DirectionLeft)
        inCapture(Key.Enter)
        absent("remote-capture")
        focused("remote-add")
    }

    @Test
    fun `a button taken by the TV ends the wait`() {
        open()
        press(Key.Enter)
        change { harness.settle(); harness.foreground.value = false; harness.settle() }
        change { harness.foreground.value = true; harness.settle() }
        text("remote-panel-title").assertTextEquals("La TV garde cette touche")
        focused("remote-capture-retry")
        inCapture(Key.Back)
        focused("remote-add")
    }

    @Test
    fun `Home during a choice or a wait closes everything without a change`() {
        open()
        press(Key.Enter)
        change { harness.closeSettings() }
        absent("remote-capture", "settings-screen")
        assertEquals(KeyCaptureState.Off, harness.capture.state.value)
        change { harness.openSettings() }
        absent("remote-capture", "remote-action-panel")
        repeat(3) { press(Key.DirectionDown) }
        press(Key.DirectionRight)
        openRow("remote-key-176")
        change { harness.closeSettings() }
        absent("remote-action-panel", "settings-screen")
        assertTrue(harness.choices.stored.isEmpty())
    }
}
