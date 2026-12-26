/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import fr.sygix.sygixos.installLeanbackActivity

import fr.sygix.sygixos.testDataStore
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.data.FakeUpdateController
import fr.sygix.sygixos.data.UpdateController
import fr.sygix.sygixos.data.InstalledAppsSource
import fr.sygix.sygixos.data.LauncherPrefs
import fr.sygix.sygixos.domain.RemovedUpNextContent
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.model.UpNextContentType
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
    private val track: (SettingsViewModel) -> SettingsViewModel = { it },
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    val languages: FakeLanguageGateway = FakeLanguageGateway(),
    io: CoroutineDispatcher = dispatcher,
    private val launcherRow: Boolean = false,
    private val tracking: TrackingViewModel? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val leanback = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
    private val store = ViewModelStore()
    var now = 1_000L
    val prefs = LauncherPrefs(testDataStore(scope)) { now }
    val repo = AppCatalogRepository(InstalledAppsSource(context), prefs, dispatcher)
    val toggled = mutableListOf<String>()
    val restored = mutableListOf<UpNextContentKey>()
    var unhideAllCalls = 0
    var backs = 0
    var open by mutableStateOf(false)
        private set

    val viewModel: SettingsViewModel by lazy {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(
                apps = repo,
                programCounts = counts,
                pm = context.packageManager,
                selfPackage = context.packageName,
                updates = updates,
                languages = languages,
                io = io,
            ) as T
        }
        track(ViewModelProvider(store, factory)[SettingsViewModel::class.java])
    }

    fun packageOf(label: String) = "com.${label.lowercase()}"

    fun install(vararg labels: String) = runBlocking {
        labels.forEach { label ->
            val pkg = packageOf(label)
            context.packageManager.installLeanbackActivity(
                ResolveInfo().apply {
                    nonLocalizedLabel = label
                    activityInfo = ActivityInfo().apply {
                        packageName = pkg
                        name = "$pkg.Main"
                        applicationInfo = ApplicationInfo().apply { packageName = pkg }
                    }
                },
            )
        }
        repo.refreshApps()
    }

    fun uninstall(vararg labels: String) = runBlocking {
        val pm = Shadows.shadowOf(context.packageManager)
        labels.forEach { pm.removeActivity(android.content.ComponentName(packageOf(it), "${packageOf(it)}.Main")) }
        repo.refreshApps()
    }

    fun hideInOrder(vararg labels: String) = runBlocking {
        labels.forEach {
            now += 1_000
            repo.hideApp(packageOf(it))
        }
    }

    fun hiddenNow(): Set<String> = runBlocking { prefs.hidden.first() }

    fun removeContent(title: String, type: UpNextContentType = UpNextContentType.EPISODE, vararg packages: String): UpNextContentKey = runBlocking {
        now += 1_000
        val key = UpNextContentKey(type, title.lowercase(), if (type == UpNextContentType.MOVIE) 2001 else null)
        prefs.addRemoved(RemovedUpNextContent(key, title, packages.toList(), null, now))
        key
    }

    fun removedNow(): List<UpNextContentKey> = runBlocking { prefs.removed.first().map { it.key } }

    fun openSettings() {
        viewModel.enterCategory(SettingsCategory.Initial)
        open = true
    }

    fun closeSettings() {
        open = false
    }

    fun clear() { store.clear(); scope.cancel() }

    @Composable
    fun Content() {
        if (!open) return
        val state by viewModel.state.collectAsState()
        val counts = viewModel.counts.collectAsState()
        val trackingState = tracking?.state?.collectAsState()
        MaterialTheme {
            SettingsScreen(
                state = state,
                counts = counts,
                actions = SettingsActions(
                    onToggleSource = viewModel::toggleSource,
                    onToggleHidden = { toggled += it; viewModel.toggleHidden(it) },
                    onUnhideAll = { unhideAllCalls++; viewModel.unhideAll() },
                    onRestoreUpNext = { restored += it; viewModel.restoreUpNext(it) },
                    onExpandHidden = viewModel::expandHidden,
                    onHiddenFocused = viewModel::onHiddenFocused,
                    onCategoryEntered = viewModel::enterCategory,
                    onSelectLanguage = viewModel::selectLanguage,
                    update = viewModel.actions.update,
                    homeScreen = viewModel.actions.homeScreen,
                ),
                onBack = { backs++; open = false },
                homeScreenRows = { enabled ->
                    if (launcherRow) LauncherSystemControls(LauncherSystemState(), LauncherSystemActions(), enabled)
                },
                trackingContent = { enabled, focus ->
                    if (tracking != null && trackingState != null) TrackingSettingsContent(trackingState.value, tracking, enabled, focus)
                },
            )
        }
    }
}

internal fun ComposeContentTestRule.showSettings(harness: SettingsHarness) {
    harness.openSettings()
    setContent { WithTestArtwork { harness.Content() } }
    waitForIdle()
}

internal fun ComposeContentTestRule.waitForToggle(tag: String, on: Boolean) = waitUntil(5_000) {
    onAllNodesWithTag(tag).fetchSemanticsNodes().singleOrNull()
        ?.config?.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState(on)
}
