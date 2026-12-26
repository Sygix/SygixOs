/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InspectableValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.HazeState
import fr.sygix.sygixos.core.designsystem.GlassMaterialTag
import fr.sygix.sygixos.data.AppArtworkSource
import fr.sygix.sygixos.data.Catalog
import fr.sygix.sygixos.model.HeroItem
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.domain.UpNextState
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.ui.apps.AddAppsActions
import fr.sygix.sygixos.ui.apps.AddAppsState
import fr.sygix.sygixos.ui.settings.SettingsActions
import fr.sygix.sygixos.ui.settings.LauncherSystemActions
import fr.sygix.sygixos.ui.settings.SettingsState
import fr.sygix.sygixos.ui.settings.AppsActions
import fr.sygix.sygixos.ui.settings.AppsState
import fr.sygix.sygixos.ui.settings.LauncherSystemControls
import fr.sygix.sygixos.ui.settings.SettingsScreen
import fr.sygix.sygixos.ui.settings.TrackingSettingsContent
import fr.sygix.sygixos.ui.settings.settingsSections
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal fun app(pkg: String, label: String) = TvApp(packageName = pkg, label = label)

internal fun heroItem(
    id: String,
    title: String,
    imageUrl: String? = null,
    sourcePackage: String? = null,
    progress: Float? = null,
) = HeroItem(
    id = id,
    title = title,
    imageUrl = imageUrl,
    sourcePackage = sourcePackage,
    durationMillis = progress?.let { PROGRESS_SCALE },
    positionMillis = progress?.let { (it * PROGRESS_SCALE).toLong() },
)

private const val PROGRESS_SCALE = 1_000_000L

internal fun catalogOf(dock: List<TvApp>, grid: List<TvApp>) = Catalog(dock = dock, grid = grid)

internal fun heroStateOf(
    items: List<HeroItem>,
    validated: Set<String> = emptySet(),
    checked: Set<String> = emptySet(),
    fromApps: Boolean = true,
) = HeroState(items = items, fromApps = fromApps, validated = validated, checked = checked)

@Composable
internal fun TestHome(
    catalog: Catalog,
    hero: HeroState,
    initialZone: Zone = Zone.HERO,
    onTogglePin: (TvApp) -> Unit = {},
    onHide: (TvApp) -> Unit = {},
    onUninstall: (TvApp) -> Unit = {},
    settings: SettingsState = SettingsState(),
    apps: AppsState = AppsState(),
    appsActions: AppsActions = AppsActions(),
    glassBlur: Boolean = false,
    counts: StateFlow<Map<String, Int>?> = MutableStateFlow(emptyMap()),
    clock: StateFlow<String> = MutableStateFlow("21:47"),
    updateBadge: StateFlow<Boolean> = MutableStateFlow(false),
    onHeroVisualReady: () -> Unit = {},
    interactive: Boolean = true,
    onAppFocused: (String) -> Unit = {},
    onOpenHero: (HeroItem) -> Unit = {},
    artworkSource: AppArtworkSource? = null,
    launcherState: LauncherSystemState = LauncherSystemState(),
    launcherActions: LauncherSystemActions = LauncherSystemActions(),
    onRestoreOrder: (List<String>) -> Unit = {},
    onMoveInGrid: (TvApp, Int) -> Unit = { _, _ -> },
    upNext: UpNextState? = null,
    settingsActions: SettingsActions = SettingsActions(),
    trackingViewModel: fr.sygix.sygixos.tracking.TrackingViewModel? = null,
    trackingUi: fr.sygix.sygixos.tracking.TrackingUiState? = null,
    onOpenUpNext: (fr.sygix.sygixos.model.UpNextItem) -> Unit = {},
    onUpNextReturnHandled: (Long) -> Unit = {},
    visualMotion: Boolean = true,
    firstUpNextCard: suspend () -> String? = { null },
    addApps: AddAppsState = AddAppsState(),
    addAppsActions: AddAppsActions = AddAppsActions(),
) {
    val packageManager = LocalContext.current.packageManager
    val artwork = remember(packageManager, artworkSource) { artworkSource ?: AppArtworkSource(packageManager, Dispatchers.Unconfined) }
    CompositionLocalProvider(LocalAppArtwork provides artwork, fr.sygix.sygixos.ui.LocalBackgroundDispatcher provides Dispatchers.Unconfined) {
        MaterialTheme {
            LauncherHome(
                catalog = catalog,
                hero = hero,
                onTogglePin = onTogglePin,
                initialZone = initialZone,
                glassBlur = glassBlur,
                onHideApp = onHide,
                onUninstallApp = onUninstall,
                settings = { modifier, onBack ->
                    SettingsScreen(
                        settingsSections(
                            settings, counts.collectAsStateWithLifecycle(), settingsActions, apps, appsActions, addApps, addAppsActions.onOpen, onUninstall,
                            homeScreenRows = { enabled -> LauncherSystemControls(launcherState, launcherActions, enabled && !launcherState.guideShown) },
                            trackingContent = { enabled, focus ->
                                if (trackingUi != null && trackingViewModel != null) TrackingSettingsContent(trackingUi, trackingViewModel, enabled && !trackingUi.modal, focus)
                            },
                        ),
                        modifier, onBack,
                    )
                },
                onSettingsOpened = settingsActions.onSourcesEntered,
                clock = clock,
                updateBadge = updateBadge,
                onHeroVisualReady = onHeroVisualReady,
                interactive = interactive,
                onAppFocused = onAppFocused,
                onOpenHero = onOpenHero,
                launcherState = launcherState,
                launcherActions = launcherActions,
                onRestoreOrder = onRestoreOrder,
                onMoveInGrid = onMoveInGrid,
                upNext = upNext,
                onOpenUpNext = onOpenUpNext,
                onUpNextReturnHandled = onUpNextReturnHandled,
                trackingViewModel = trackingViewModel,
                trackingUi = trackingUi,
                visualMotion = visualMotion,
                firstUpNextCard = firstUpNextCard,
                addApps = addApps,
                addAppsActions = addAppsActions,
            )
        }
    }
}

internal data class Span(val top: Float, val bottom: Float)

internal fun ComposeContentTestRule.span(tag: String): Span {
    val node = onNodeWithTag(tag).fetchSemanticsNode()
    val top = node.positionInRoot.y
    return Span(top, top + node.size.height)
}

private fun SemanticsNodeInteraction.modifiers() =
    fetchSemanticsNode().layoutInfo.getModifierInfo().map { it.modifier }

internal fun ComposeContentTestRule.isHazeSource(tag: String, state: HazeState?): Boolean =
    state != null && Modifier.hazeSource(state) in onNodeWithTag(tag, useUnmergedTree = true).modifiers()

internal fun ComposeContentTestRule.blurredHaze(tag: String): HazeState? =
    onNode(hasTestTag(GlassMaterialTag) and hasParent(hasTestTag(tag)), useUnmergedTree = true).modifiers().firstNotNullOfOrNull { modifier ->
        (modifier as? InspectableValue)?.inspectableElements?.firstNotNullOfOrNull { (it.value as? HazeInput.Sources)?.state }
    }

internal fun ComposeContentTestRule.screenHeight(): Float = onRoot().fetchSemanticsNode().size.height.toFloat()

@Composable
internal fun WithTestArtwork(content: @Composable () -> Unit) {
    val packageManager = LocalContext.current.packageManager
    CompositionLocalProvider(
        LocalAppArtwork provides remember { AppArtworkSource(packageManager, Dispatchers.Unconfined) },
        fr.sygix.sygixos.ui.LocalBackgroundDispatcher provides Dispatchers.Unconfined,
        content = content,
    )
}
