/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.core.designsystem.RowStateKind
import fr.sygix.sygixos.core.designsystem.assertStateIcon
import fr.sygix.sygixos.data.KeyApp
import fr.sygix.sygixos.domain.KeyCodes
import fr.sygix.sygixos.domain.PackageState
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.domain.TsuyuProbe
import fr.sygix.sygixos.domain.TsuyuRelease
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.model.AdbAccessState
import fr.sygix.sygixos.model.HomeScreenSnapshot
import fr.sygix.sygixos.model.SystemControlState
import fr.sygix.sygixos.ui.home.SetupAction
import fr.sygix.sygixos.ui.home.WithTestArtwork
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class RemoteCategoryTest : RemoteKeys {
    @get:Rule override val compose = createComposeRule()
    override val keyTarget = "settings-screen"
    private var harness = RemoteHarness()

    @After
    fun clear() = harness.clear()

    private fun open() {
        harness.openSettings()
        compose.setContent { WithTestArtwork { harness.Content() } }
        compose.waitForIdle()
        repeat(3) { press(Key.DirectionDown) }
        focused("settings-category-REMOTE")
        press(Key.DirectionRight)
    }

    private fun leaveAndReturn() = listOf(Key.DirectionLeft, Key.DirectionUp, Key.DirectionDown, Key.DirectionRight).forEach(::press)

    private fun change(action: suspend () -> Unit) {
        compose.runOnIdle { runBlocking { action() } }
        compose.waitForIdle()
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag)
    private fun focused(tag: String) = node(tag).assertIsFocused()
    private fun top(tag: String) = node(tag).fetchSemanticsNode().positionInRoot.y
    private fun absent(vararg tags: String) = tags.forEach { node(it).assertDoesNotExist() }
    private fun state(tag: String) = compose.onNodeWithTag("$tag-state", useUnmergedTree = true)

    @Test
    fun `the list replaces the loading text without moving the focus`() {
        open()
        focused("remote-add")
        node("remote-loading").assertTextEquals("Chargement…")
        change { harness.choices.read() }
        focused("remote-add")
        absent("remote-loading", "remote-empty", "remote-reset", "remote-error", "remote-paused", "remote-other-app")
        node("remote-key-176").shows("Réglages", "Réglages Android")
        node("remote-reserved").assertExists()
    }

    @Test
    fun `no known key is not an error`() {
        harness.clear()
        harness = RemoteHarness(table = false)
        harness.packages[harness.stockHome] = PackageState.ACTIVE
        harness.choices.read()
        open()
        focused("remote-add")
        node("remote-empty").assertTextEquals("Appuyez sur une touche de la télécommande pour la régler.")
        absent("remote-loading", "remote-error", "remote-reserved", "remote-reset")
    }

    @Test
    fun `the pad walks the lines without looping, Left and Back leave them`() {
        val gone = RemoteAction.OpenApp("com.example.gone")
        harness.remoteActions.unavailable += setOf(RemoteAction.UseTv(TvFunction.LIVE_TV), gone)
        harness.choices.read(mapOf(harness.addedKey to RemoteAction.DoNothing, harness.menuKey to gone))
        open()
        val rows = listOf("remote-add", "remote-key-172", "remote-key-82", "remote-key-83", "remote-key-176", "remote-key-0-4056", "remote-reset")
        focused(rows.first())
        press(Key.DirectionUp)
        focused(rows.first())
        rows.drop(1).forEach { press(Key.DirectionDown); focused(it) }
        press(Key.DirectionDown)
        focused(rows.last())
        press(Key.DirectionRight)
        focused(rows.last())
        press(Key.DirectionUp)
        focused("remote-key-0-4056").shows("Touche 4056", "Ne rien faire")
        repeat(3) { press(Key.DirectionUp) }
        focused("remote-key-82").shows("Menu", "Application absente")
        press(Key.DirectionUp)
        focused("remote-key-172").shows("Guide", "Sans effet")
        press(Key.DirectionLeft)
        focused("settings-category-REMOTE")
        press(Key.DirectionRight)
        focused("remote-add")
        press(Key.Back)
        absent("settings-screen")
    }

    @Test
    fun `choices that cannot be read offer only another try`() {
        harness.choices.failToRead()
        open()
        node("remote-error").shows("Vos choix n'ont pas pu être lus", "Les touches gardent leur action de départ.")
        focused("remote-error-retry")
        absent("remote-add", "remote-key-176", "remote-reset")
        press(Key.Enter)
        assertEquals(1, harness.choices.readAgains)
        change { harness.choices.read() }
        focused("remote-add")
        absent("remote-error", "remote-error-retry")
    }

    @Test
    fun `a gamepad is announced only while the buttons are really paused`() {
        harness.choices.read()
        open()
        change { harness.gamepads.value = setOf(7) }
        node("remote-paused").shows("Manette connectée", "Les touches réglées sont en pause jusqu'à sa déconnexion.")
        focused("remote-add")
        change { harness.launcher { copy(snapshot = HomeScreenSnapshot(effective = false)) } }
        absent("remote-paused")
        change { harness.launcher { copy(snapshot = HomeScreenSnapshot(effective = true)) } }
        node("remote-paused").assertExists()
        change { harness.gamepads.value = emptySet() }
        absent("remote-paused")
        focused("remote-add")
    }

    @Test
    fun `another key app keeps the default keys, named in the message and the lines`() {
        harness.choices.read()
        open()
        change { harness.otherApps.value = listOf(KeyApp("com.example.keys", "Mapper"), KeyApp("com.example.other", "Other")) }
        node("remote-other-app").shows("Mapper gère déjà des touches", "Réglez chaque touche dans une seule des deux applications.")
        node("remote-key-176").shows("Laissée à Mapper")
        focused("remote-add")
        change { harness.otherApps.value = emptyList() }
        absent("remote-other-app")
        node("remote-key-176").shows("Réglages Android")
    }

    @Test
    fun `without Tsuyu only its next step is offered`() {
        harness.choices.read()
        harness.launcher { copy(tsuyu = TsuyuProbe()) }
        open()
        mapOf(
            TsuyuProbe() to "Installer Tsuyu",
            TsuyuProbe(installed = true, binder = true, apiVersion = 1) to "Mettre à jour Tsuyu",
            TsuyuProbe(installed = true) to "Démarrer Tsuyu",
            TsuyuProbe(installed = true, binder = true, apiVersion = 13) to "Autoriser SygixOs dans Tsuyu",
        ).forEach { (probe, label) ->
            change { harness.launcher { copy(tsuyu = probe) } }
            focused("remote-enable").shows(label).shows("OK : SygixOs vous guide")
            state("remote-enable").assertTextEquals("À faire")
            node("remote-enable-text").shows(NEEDS_TSUYU)
            node("remote-add").shows("Nécessite Tsuyu").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
                .assertIsNotFocused()
            absent("remote-key-176", "remote-reserved")
        }
        press(Key.DirectionDown)
        focused("remote-enable")
        press(Key.Enter)
        assertEquals(1, harness.tsuyuSetups)
        change { harness.launcher { copy(tsuyu = tsuyu.copy(authorized = true)) } }
        focused("remote-add")
        node("remote-key-176").assertExists()
    }

    @Test
    fun `a TV that cannot follow the volume has no action and does not blame Tsuyu`() {
        harness.choices.read()
        harness.helper.value = RemoteKeysState.UNAVAILABLE
        open()
        assertUnavailable()
        press(Key.Enter)
        assertEquals(0, harness.tsuyuSetups)
        assertEquals(emptyList<SetupAction>(), harness.setups)
        change { harness.helper.value = RemoteKeysState.CONNECTED }
        focused("remote-add")
        change { harness.launcher { copy(tsuyu = TsuyuProbe(), tsuyuRelease = TsuyuRelease("v1", false, "u", 1, "a"), portUnreachable = true) } }
        assertUnavailable()
    }

    @Test
    fun `a stopped Tsuyu is never shown as an incompatible TV`() {
        harness.choices.read()
        harness.launcher { copy(tsuyu = TsuyuProbe(installed = true), access = AdbAccessState.UNREACHABLE, portUnreachable = true) }
        open()
        focused("remote-enable").shows("Démarrer Tsuyu")
        state("remote-enable").assertTextEquals("À faire")
        node("remote-add").shows("Ajouter une touche", "Nécessite Tsuyu").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
        press(Key.Enter)
        assertEquals(1, harness.tsuyuSetups)
    }

    private fun assertUnavailable() {
        focused("remote-enable").shows("Cette TV ne permet pas de changer les touches sans gêner le volume.")
        state("remote-enable").assertTextEquals("Indisponible")
        node("remote-add").shows("Ajouter une touche", "Indisponible sur cette TV").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
        absent("remote-enable-text", "remote-key-176")
    }

    @Test
    fun `the buttons stay available while Tsuyu is active, even if the debugging port is not`() {
        harness.choices.read()
        harness.launcher { copy(portUnreachable = true) }
        open()
        focused("remote-add")
        node("remote-key-176").shows("Réglages Android")
        absent("remote-enable")
    }

    @Test
    fun `the service is activated by Tsuyu, and by Tsuyu again after a failure`() {
        harness.choices.read()
        harness.service(SystemControlState.INACTIVE)
        val results = List(2) { CompletableDeferred<Boolean>() }
        var tries = 0
        harness.activation = { results[tries++].await() }
        open()
        focused("remote-enable").shows("Activer les touches de la télécommande", "OK : SygixOs s'en occupe avec Tsuyu")
        state("remote-enable").assertTextEquals("À faire")
        compose.assertStateIcon("remote-enable", RowStateKind.NEUTRAL)
        absent("remote-add", "remote-key-176", "remote-reset")
        results.forEach { result ->
            press(Key.Enter)
            state("remote-enable").assertTextEquals("En attente…")
            compose.assertStateIcon("remote-enable", RowStateKind.RUNNING)
            change { result.complete(false) }
            focused("remote-enable").shows("OK : réessayer")
            state("remote-enable").assertTextEquals("Échec")
            compose.assertStateIcon("remote-enable", RowStateKind.PROBLEM)
        }
        assertEquals(results.size, tries)
        assertEquals(emptyList<SetupAction>(), harness.setups)
        change { harness.service(SystemControlState.ACTIVE) }
        focused("remote-add")
        absent("remote-enable")
    }

    @Test
    fun `a new visit keeps the activation in progress and clears a finished failure`() {
        harness.choices.read()
        harness.service(SystemControlState.INACTIVE)
        val result = CompletableDeferred<Boolean>()
        var tries = 0
        harness.activation = { tries++; result.await() }
        open()
        press(Key.Enter)
        leaveAndReturn()
        focused("remote-enable")
        state("remote-enable").assertTextEquals("En attente…")
        press(Key.Enter)
        assertEquals(1, tries)
        change { result.complete(false) }
        state("remote-enable").assertTextEquals("Échec")
        leaveAndReturn()
        focused("remote-enable")
        state("remote-enable").assertTextEquals("À faire")
        assertEquals(1, tries)
    }

    @Test
    fun `whatever keeps the service off, the same line activates it through Tsuyu`() {
        harness.choices.read()
        val off = SystemControlState.entries - SystemControlState.ACTIVE
        var activations = 0
        harness.activation = { activations++; false }
        harness.service(off.first())
        open()
        off.forEach { service ->
            change { harness.service(service) }
            leaveAndReturn()
            focused("remote-enable").shows("OK : SygixOs s'en occupe avec Tsuyu")
            state("remote-enable").assertTextEquals("À faire")
            press(Key.Enter)
            focused("remote-enable").shows("OK : réessayer")
            state("remote-enable").assertTextEquals("Échec")
        }
        assertEquals(off.size, activations)
        assertEquals(emptyList<SetupAction>(), harness.setups)
    }

    @Test
    fun `the focus follows a line that leaves`() {
        harness.choices.read(mapOf(harness.addedKey to RemoteAction.DoNothing))
        open()
        repeat(4) { press(Key.DirectionDown) }
        focused("remote-key-0-4056")
        change { harness.service(SystemControlState.INACTIVE) }
        focused("remote-enable")
        change { harness.service(SystemControlState.ACTIVE) }
        focused("remote-add")
    }

    @Test
    fun `the line after a removed key takes its height in a long list`() {
        val added = (4001..4012).map { RemoteHarness.key(KeyCodes.UNKNOWN, it) }
        harness.choices.read(added.associateWith { RemoteAction.DoNothing })
        open()
        repeat(13) { press(Key.DirectionDown) }
        press(Key.DirectionUp)
        focused("remote-key-0-4009")
        val height = top("remote-key-0-4009")
        change { harness.choices.remove(added[8]) }
        absent("remote-key-0-4009")
        focused("remote-key-0-4010")
        assertEquals(height, top("remote-key-0-4010"), 0.5f)
    }

    @Test
    fun `closing the setup of Tsuyu gives the focus back to the first line`() {
        harness.choices.read()
        harness.launcher { copy(tsuyu = TsuyuProbe(installed = true)) }
        open()
        press(Key.Enter)
        change { harness.system.value = harness.system.value.copy(settingsFocus = 1) }
        focused("remote-enable")
        change { harness.launcher { copy(tsuyu = TsuyuProbe(installed = true, binder = true, apiVersion = 13, authorized = true)) } }
        focused("remote-add")
    }

    private companion object {
        const val NEEDS_TSUYU = "Tsuyu permet à SygixOs de reconnaître les touches sans gêner le volume. " +
            "Il n'enregistre aucun appui. Sans Tsuyu, chaque touche garde sa fonction d'origine."
    }
}
