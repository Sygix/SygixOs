/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.sygixos.AppGraph
import fr.sygix.sygixos.data.AndroidAppLanguageGateway
import fr.sygix.sygixos.data.AppCatalogRepository
import fr.sygix.sygixos.data.AppLanguageGateway
import fr.sygix.sygixos.data.AppIconCache
import fr.sygix.sygixos.data.UpdateController
import fr.sygix.sygixos.domain.AppLanguage
import fr.sygix.sygixos.domain.LanguageState
import fr.sygix.sygixos.domain.SettingsOrdering
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.model.UpNextPosition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SourceRow(val app: TvApp, val enabled: Boolean)

data class SettingsState(
    val sources: List<SourceRow> = emptyList(),
    val version: String = "",
    val update: AboutUpdateState = AboutUpdateState(),
    val upNextVisible: Boolean = true,
    val upNextPosition: UpNextPosition = UpNextPosition.BEFORE_APPS,
    val visualMotion: Boolean = true,
    val language: LanguageState = LanguageState(),
)

class SettingsActions(
    val onToggleSource: (String) -> Unit = {},
    val onSourcesEntered: () -> Unit = {},
    val onSelectLanguage: (AppLanguage?) -> Unit = {},
    val onLanguageEntered: () -> Unit = {},
    val update: UpdateActions = UpdateActions(),
    val homeScreen: HomeScreenActions = HomeScreenActions(),
)

class SettingsViewModel(
    private val apps: AppCatalogRepository,
    programCounts: Flow<Map<String, Int>>,
    private val pm: PackageManager,
    private val selfPackage: String,
    private val updates: UpdateController,
    private val languages: AppLanguageGateway,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    encoding: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    val icons: AppIconCache = AppIconCache.forPackageManager(pm)

    private val version: String = runCatching {
        pm.getPackageInfo(selfPackage, 0).versionName
    }.getOrNull().orEmpty()

    private val installed: StateFlow<List<TvApp>> = apps.allApps.map { installed -> installed.distinctBy { it.packageName } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val sourceCounts = MutableStateFlow<Map<String, Int>?>(null)

    val counts: StateFlow<Map<String, Int>?> = programCounts
        .onEach { latest -> sourceCounts.update { it ?: latest } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val language = MutableStateFlow(LanguageState())
    private val languageAccess = Mutex()
    private var languagePick = 0L
    private var languageKnown = false

    private val updateMapper = AboutUpdateMapper(encoding = encoding)

    private val aboutUpdate = combine(updates.status, updates.systemScreenReturns) { status, returns -> updateMapper.map(status, returns) }

    val state: StateFlow<SettingsState> = combine(
        apps.disabledSources,
        installed,
        sourceCounts,
        aboutUpdate,
        apps.names,
    ) { disabled, installed, frozenCounts, update, names ->
        SettingsState(
            sources = SettingsOrdering.sources(installed, frozenCounts.orEmpty(), names).map { app ->
                SourceRow(app = app, enabled = app.packageName !in disabled)
            },
            version = version,
            update = update,
        )
    }.combine(combine(apps.upNextVisible, apps.upNextPosition, apps.visualMotion, ::Triple)) { state, preferences ->
        state.copy(upNextVisible = preferences.first, upNextPosition = preferences.second, visualMotion = preferences.third)
    }.combine(language) { state, language -> state.copy(language = language) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsState())

    init {
        refreshLanguage()
    }

    private fun refreshLanguage() {
        val pick = languagePick
        viewModelScope.launch {
            val read = languageAccess.withLock { withContext(io) { languages.current() } }
            if (pick == languagePick) showLanguage(read)
        }
    }

    private fun showLanguage(state: LanguageState) {
        language.value = state
        languageKnown = true
    }

    val actions = SettingsActions(
        onToggleSource = ::toggleSource,
        onSourcesEntered = ::freezeSourceOrder,
        onSelectLanguage = ::selectLanguage,
        onLanguageEntered = ::refreshLanguage,
        update = UpdateActions(updates::check, updates::startUpdate, updates::togglePrereleases),
        homeScreen = HomeScreenActions(
            onToggleUpNext = { viewModelScope.launch { apps.setUpNextVisible(!state.value.upNextVisible) } },
            onUpNextPosition = { position -> viewModelScope.launch { apps.setUpNextPosition(position) } },
            onToggleVisualMotion = { viewModelScope.launch { apps.setVisualMotion(!state.value.visualMotion) } },
        ),
    )

    private fun freezeSourceOrder() {
        sourceCounts.value = counts.value
    }

    fun selectLanguage(selected: AppLanguage?) {
        if (languageKnown && selected == language.value.selected) return
        val pick = ++languagePick
        language.update { it.copy(selected = selected) }
        viewModelScope.launch {
            val read = languageAccess.withLock { withContext(io) { languages.select(selected); languages.current() } }
            if (pick == languagePick) showLanguage(read)
        }
    }

    fun toggleSource(packageName: String) {
        viewModelScope.launch { apps.toggleSource(packageName) }
    }
}

fun settingsViewModel(graph: AppGraph) = SettingsViewModel(
    apps = graph.appCatalogRepository,
    programCounts = graph.tvProviderHeroSource.programCountsFlow(),
    pm = graph.context.packageManager,
    selfPackage = graph.context.packageName,
    updates = graph.updateRepository,
    languages = AndroidAppLanguageGateway(graph.context),
)
