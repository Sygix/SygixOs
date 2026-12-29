/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import fr.sygix.sygixos.advanceUntil
import fr.sygix.sygixos.installActivity

import fr.sygix.sygixos.testDataStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import java.io.IOException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.data.FakeUpdateController
import fr.sygix.sygixos.data.UpdateController
import fr.sygix.sygixos.data.InstalledAppsSource
import fr.sygix.sygixos.data.LauncherPrefs
import fr.sygix.sygixos.data.inAppLocale
import fr.sygix.sygixos.domain.RemovedUpNextContent
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.tracking.TrackingUiState
import fr.sygix.sygixos.tracking.TrackingViewModel
import fr.sygix.sygixos.ui.home.WithTestArtwork
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows

internal class SettingsHarness(
    private val counts: Flow<Map<String, Int>> = flowOf(emptyMap()),
    val updates: UpdateController = FakeUpdateController(),
    private val track: (ViewModel) -> ViewModel = { it },
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    val languages: FakeLanguageGateway = FakeLanguageGateway(),
    io: CoroutineDispatcher = dispatcher,
    private val launcherRow: Boolean = false,
    private val tracking: TrackingViewModel? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = ViewModelStore()
    var now = 1_000L
    var storageFails = false
    private val stored = testDataStore(scope)
    val prefs = LauncherPrefs(object : DataStore<Preferences> by stored {
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            if (storageFails) throw IOException("full") else stored.updateData(transform)
    }) { now }
    val repo = AppCatalogRepository(InstalledAppsSource(context), prefs, dispatcher)
    var backs = 0
    var open by mutableStateOf(false)
        private set

    val viewModel: SettingsViewModel by lazy {
        stored(
            SettingsViewModel(
                apps = repo,
                programCounts = counts,
                pm = context.packageManager,
                selfPackage = context.packageName,
                updates = updates,
                languages = languages,
                io = io,
                encoding = io,
            ),
        )
    }

    val apps: AppsViewModel by lazy {
        stored(AppsViewModel(repo, context::inAppLocale, { showChoiceNotSaved(context) }))
    }

    val contents: HiddenContentsViewModel by lazy { stored(HiddenContentsViewModel(repo, context, io)) }

    private fun <T : ViewModel> stored(model: T): T {
        store.put(model.javaClass.name, model)
        track(model)
        return model
    }

    fun packageOf(label: String) = "com.${label.lowercase()}"

    fun installForPhone(vararg labels: String) = install(*labels, category = Intent.CATEGORY_LAUNCHER)

    fun install(vararg labels: String, category: String = Intent.CATEGORY_LEANBACK_LAUNCHER) = runBlocking {
        labels.forEach { label ->
            val pkg = packageOf(label)
            context.packageManager.installActivity(
                ResolveInfo().apply {
                    nonLocalizedLabel = label
                    activityInfo = ActivityInfo().apply {
                        packageName = pkg
                        name = "$pkg.Main"
                        applicationInfo = ApplicationInfo().apply { packageName = pkg }
                    }
                },
                category,
            )
        }
        repo.refreshApps()
    }

    fun uninstall(vararg labels: String) = runBlocking {
        val pm = Shadows.shadowOf(context.packageManager)
        labels.forEach { pm.removeActivity(android.content.ComponentName(packageOf(it), "${packageOf(it)}.Main")) }
        labels.forEach { repo.refreshApp(packageOf(it)) }
    }

    fun hideInOrder(vararg labels: String) = runBlocking {
        labels.forEach {
            now += 1_000
            repo.removeFromGrid(packageOf(it))
        }
    }

    fun add(label: String) = runBlocking { repo.addToGrid(packageOf(label)) }

    fun pin(vararg labels: String) = runBlocking { labels.forEach { repo.togglePin(packageOf(it)) } }

    fun move(label: String, delta: Int) = runBlocking { repo.moveInGrid(packageOf(label), delta) }

    fun gridNow(): List<String> = runBlocking { repo.catalog.first().grid.map { it.label } }

    fun dockNow(): List<String> = runBlocking { repo.catalog.first().dock.map { it.label } }

    fun hiddenAt(label: String): Long? = runBlocking { prefs.hiddenWithDates.first()[packageOf(label)] }

    fun hiddenNow(): Set<String> = runBlocking { prefs.gridChoices.first().hidden }

    fun removeContent(title: String, type: UpNextContentType = UpNextContentType.EPISODE, vararg packages: String): UpNextContentKey = runBlocking {
        now += 1_000
        val key = UpNextContentKey(type, title.lowercase(), if (type == UpNextContentType.MOVIE) 2001 else null)
        prefs.addRemoved(RemovedUpNextContent(key, title, packages.toList(), null, now))
        key
    }

    fun removedNow(): List<UpNextContentKey> = runBlocking { prefs.removed.first().map { it.key } }

    fun openSettings() {
        enterCategory(SettingsCategory.SOURCES)
        open = true
    }

    fun enterCategory(category: SettingsCategory) = sections().single { it.id == category.name }.onEnter()

    fun closeSettings() {
        open = false
    }

    fun clear() { store.clear(); scope.cancel() }

    @Composable
    fun Content() {
        if (!open) return
        val state by viewModel.state.collectAsState()
        val appsState by apps.state.collectAsState()
        val contentsState by contents.state.collectAsState()
        val counts = viewModel.counts.collectAsState()
        val trackingState = tracking?.state?.collectAsState()
        MaterialTheme {
            SettingsScreen(sections(state, appsState, contentsState, counts, trackingState), onBack = { backs++; open = false })
        }
    }

    private fun sections(
        state: SettingsState = SettingsState(),
        appsState: AppsState = AppsState(),
        contentsState: HiddenContentsState = HiddenContentsState(),
        counts: State<Map<String, Int>?> = mutableStateOf(null),
        trackingState: State<TrackingUiState>? = null,
    ) = settingsSections(
        state = state,
        counts = counts,
        actions = viewModel.actions,
        apps = appsState,
        appsActions = apps.actions,
        contents = contentsState,
        contentsActions = contents.actions,
        homeScreenRows = { enabled ->
            if (launcherRow) LauncherSystemControls(LauncherSystemState(), LauncherSystemActions(), enabled)
        },
        trackingContent = { enabled, focus ->
            if (tracking != null && trackingState != null) TrackingSettingsContent(trackingState.value, tracking, enabled, focus)
        },
    )
}

internal enum class SettingsCategory { SOURCES, APPS, HOME_SCREEN, REMOTE, TRACKING, LANGUAGE, ABOUT }

internal fun ComposeContentTestRule.showSettings(harness: SettingsHarness) {
    harness.openSettings()
    setContent { WithTestArtwork { harness.Content() } }
    waitForIdle()
}

internal fun ComposeContentTestRule.waitForToggle(tag: String, on: Boolean) = advanceUntil {
    onAllNodesWithTag(tag).fetchSemanticsNodes().singleOrNull()
        ?.config?.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState(on)
}
