/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.chooseLanguage
import fr.sygix.sygixos.coldStart
import fr.sygix.sygixos.domain.KeyCodes
import fr.sygix.sygixos.domain.TsuyuPackage
import fr.sygix.sygixos.model.LauncherSystemState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class RemoteViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val app: SygixOsApp = ApplicationProvider.getApplicationContext()

    @Test
    fun `activating the service goes through the home controller, which looks at Tsuyu again`() = runBlocking<Unit> {
        val controller = app.graph.defaultLauncherController
        val model = main.track(remoteViewModel(app.graph, MutableStateFlow(LauncherSystemState()), LauncherSystemActions()))
        shadowOf(app.packageManager).installPackage(PackageInfo().apply { packageName = TsuyuPackage })
        assertEquals(false, controller.state.value.tsuyu?.installed)
        model.actions.onSetup(RemoteSetupStep.ENABLE_SERVICE)
        controller.state.first { it.tsuyu?.installed == true }
    }

    @Test
    fun `the texts are in the language of SygixOs at a cold start, then after a change`() = runBlocking<Unit> {
        coldStart(tv = "en", language = "fr")
        val model = main.track(remoteViewModel(app.graph, MutableStateFlow(LauncherSystemState()), LauncherSystemActions()))
        model.actions.onKey(RemoteHarness.key(KeyCodes.SETTINGS))
        assertEquals("Choisissez ce que fait cette touche.", model.shownPanel().description)
        chooseLanguage("de")
        model.state.first { (it.panel as? RemotePanel.Actions)?.description == "Lege fest, was diese Taste tut." }
    }

    private suspend fun RemoteViewModel.shownPanel() = state.first { it.panel is RemotePanel.Actions }.panel as RemotePanel.Actions
}
