/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.input.key.Key
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModelStore
import fr.sygix.sygixos.core.designsystem.Motion
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.data.FakeInstalledApps
import fr.sygix.sygixos.data.LauncherPrefs
import fr.sygix.sygixos.domain.PackageChange
import fr.sygix.sygixos.domain.UpNextState
import fr.sygix.sygixos.inlineDataStore
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.apps.AddAppsViewModel
import fr.sygix.sygixos.ui.settings.AppsViewModel
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

internal fun phoneApp(name: String) = TvApp("com.${name.lowercase()}", name, forTv = false)

internal fun tvApp(name: String) = TvApp("com.${name.lowercase()}", name)

internal class AddAppsHarness(vararg apps: TvApp) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val changes = MutableSharedFlow<PackageChange>()
    val installed = FakeInstalledApps(*apps)
    private val stored = inlineDataStore()
    private val models = ViewModelStore()
    private var writes = CompletableDeferred(Unit)
    var storageFull = false
    val repo = AppCatalogRepository(
        installed,
        LauncherPrefs(object : DataStore<Preferences> by stored {
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                writes.await()
                return if (storageFull) throw IOException("full") else stored.updateData(transform)
            }
        }),
        Dispatchers.Unconfined,
        changes,
    )
    val addApps = AddAppsViewModel(repo::addToGrid).also { models.put("add-apps", it) }
    private val settingsApps = AppsViewModel(repo, { Locale.FRENCH }, {}).also { models.put("settings-apps", it) }
    var onUninstall: (TvApp) -> Unit = {}
    var upNext by mutableStateOf<UpNextState?>(null)
    var homePresses by mutableIntStateOf(0)

    init {
        scope.launch { repo.follow() }
    }

    fun holdWrites() {
        writes = CompletableDeferred()
    }

    fun releaseWrites() {
        writes.complete(Unit)
    }

    fun install(app: TvApp) = runBlocking {
        installed.install(app)
        changes.emit(PackageChange.One(app.packageName))
    }

    fun uninstall(name: String) = runBlocking {
        installed.uninstall("com.${name.lowercase()}")
        changes.emit(PackageChange.One("com.${name.lowercase()}"))
    }

    fun add(name: String) = runBlocking { repo.addToGrid("com.${name.lowercase()}") }

    fun hide(name: String) = runBlocking { repo.removeFromGrid("com.${name.lowercase()}") }

    fun move(name: String, delta: Int) = runBlocking { repo.moveInGrid("com.${name.lowercase()}", delta) }

    fun pin(name: String) = runBlocking { repo.togglePin("com.${name.lowercase()}") }

    fun dock(): List<String> = runBlocking { repo.catalog.first().dock.map { it.label } }

    fun grid(): List<String> = runBlocking { repo.catalog.first().grid.map { it.label } }

    fun clear() {
        models.clear()
        scope.cancel()
    }

    @Composable
    fun Home(zone: Zone = Zone.GRID) {
        val catalog = repo.catalog.collectAsState(null).value ?: return
        val addApps by this.addApps.state.collectAsState()
        val settingsApps by this.settingsApps.state.collectAsState()
        TestHome(
            catalog = catalog,
            hero = heroStateOf(emptyList()),
            initialZone = zone,
            onHide = { scope.launch { repo.removeFromGrid(it.packageName) } },
            onMoveInGrid = { app, delta -> scope.launch { repo.moveInGrid(app.packageName, delta) } },
            launcherState = LauncherSystemState(homeRequest = homePresses.toLong()),
            upNext = upNext,
            addApps = addApps,
            addAppsActions = this.addApps.actions,
            apps = settingsApps,
            appsActions = this.settingsApps.actions,
            onUninstall = { onUninstall(it) },
        )
    }
}

internal fun ComposeTestRule.hold(tag: String) {
    waitForIdle()
    mainClock.autoAdvance = false
    onNodeWithTag(tag).performKeyInput { keyDown(Key.DirectionCenter) }
    mainClock.advanceTimeBy(Motion.LONG_PRESS_MS + 100)
    onNodeWithTag(tag).performKeyInput { keyUp(Key.DirectionCenter) }
    mainClock.autoAdvance = true
    waitForIdle()
}
