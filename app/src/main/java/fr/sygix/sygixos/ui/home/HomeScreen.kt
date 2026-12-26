/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import fr.sygix.sygixos.core.designsystem.GlassLook
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.tvFocusable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.sygix.sygixos.R
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.emptyFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import fr.sygix.sygixos.core.designsystem.AppleEasing
import fr.sygix.sygixos.core.designsystem.rememberFocusProgress
import fr.sygix.sygixos.core.designsystem.LocalFastNavigation
import fr.sygix.sygixos.core.designsystem.ScrollFollower
import fr.sygix.sygixos.core.designsystem.Badge
import fr.sygix.sygixos.core.designsystem.BadgePlacement
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.GlassSurface
import fr.sygix.sygixos.core.designsystem.GlassBackdrop
import fr.sygix.sygixos.core.designsystem.LocalGlassBackdrop
import fr.sygix.sygixos.core.designsystem.LocalHazeState
import fr.sygix.sygixos.core.designsystem.Motion
import fr.sygix.sygixos.core.designsystem.requestAfterFrames
import fr.sygix.sygixos.core.designsystem.tryRequestFocus
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.data.Catalog
import fr.sygix.sygixos.domain.AppCatalog
import fr.sygix.sygixos.domain.GridScroll
import fr.sygix.sygixos.domain.GridSections
import fr.sygix.sygixos.domain.UpNextState
import fr.sygix.sygixos.domain.HomePage
import fr.sygix.sygixos.domain.StartupPhase
import fr.sygix.sygixos.model.HeroItem
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.model.UpNextItem
import fr.sygix.sygixos.model.UpNextSourceEntry
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.UpNextContent
import fr.sygix.sygixos.tracking.TrackingBubblePlacement
import fr.sygix.sygixos.ui.apps.AddAppsActions
import fr.sygix.sygixos.ui.apps.AddAppsPanel
import fr.sygix.sygixos.ui.apps.AddAppsState
import fr.sygix.sygixos.ui.apps.AddAppsViewModel
import fr.sygix.sygixos.ui.hero.AmbientGradient
import fr.sygix.sygixos.ui.hero.HeroStage
import fr.sygix.sygixos.ui.settings.LocalAppIcons
import fr.sygix.sygixos.ui.settings.RemoteSettingsActions
import fr.sygix.sygixos.ui.settings.RemoteState
import fr.sygix.sygixos.ui.settings.SettingsScreen
import fr.sygix.sygixos.ui.settings.TrackingSettingsContent
import fr.sygix.sygixos.ui.settings.appsViewModel
import fr.sygix.sygixos.ui.settings.hiddenContentsViewModel
import fr.sygix.sygixos.ui.settings.remoteViewModel
import fr.sygix.sygixos.ui.settings.settingsSections
import fr.sygix.sygixos.ui.settings.settingsViewModel
import fr.sygix.sygixos.ui.sygixViewModel
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.ui.settings.LauncherSystemActions
import fr.sygix.sygixos.ui.settings.LauncherSystemControls

@Composable
fun HomeScreen(viewModel: HomeViewModel, glassBlur: Boolean = true, launcher: LauncherSystemViewModel? = null, onUninstall: (TvApp) -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val startup by viewModel.startup.collectAsStateWithLifecycle()
    val launcherState = launcher?.state?.collectAsStateWithLifecycle()?.value ?: LauncherSystemState()
    val launcherActions = launcher?.actions ?: LauncherSystemActions()
    LaunchedEffect(startup) { if (startup == StartupPhase.Done) launcher?.onStartupFinished() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.heroUpdates.collect() } }
    val context = LocalContext.current
    val settingsViewModel = sygixViewModel(::settingsViewModel)
    val hiddenContentsViewModel = sygixViewModel(::hiddenContentsViewModel)
    val trackingViewModel = viewModel.tracking?.let { runtime ->
        sygixViewModel { fr.sygix.sygixos.tracking.TrackingViewModel(runtime, viewModel::removeUpNext) }
    }
    val addAppsViewModel = sygixViewModel { AddAppsViewModel(it.appCatalogRepository::addToGrid) }
    val addApps by addAppsViewModel.state.collectAsStateWithLifecycle()
    val trackingUi = trackingViewModel?.state?.collectAsStateWithLifecycle()?.value
    androidx.lifecycle.compose.LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { trackingViewModel?.onForeground() }
    val visualMotion by viewModel.visualMotion.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalAppArtwork provides viewModel.artwork,
        LocalAppIcons provides settingsViewModel.icons,
    ) {
        StartupHost(
            state = state,
            phase = startup,
            animated = viewModel.startupAnimated,
            mascot = viewModel.mascot,
            onSplashShown = viewModel::onSplashShown,
            onFadeFinished = viewModel::onSplashFadeFinished,
            onMascotShown = viewModel::onMascotShown,
            onMascotUnavailable = viewModel::onMascotUnavailable,
            windowFocused = LocalWindowInfo.current.isWindowFocused,
        ) { s, interactive, homeHandlesBack ->
            LaunchedEffect(Unit) { viewModel.onHomeShown() }
            LauncherHome(
                catalog = s.catalog,
                hero = s.hero,
                upNext = s.upNext,
                onOpenUpNext = { viewModel.openUpNext(it) },
                onOpenUpNextSource = { item, source -> viewModel.openUpNext(item, source) },
                onRemoveUpNext = viewModel::removeUpNext,
                onUpNextReturnHandled = viewModel::onUpNextReturnHandled,
                onRetryUpNext = viewModel::refreshUpNext,
                upNextUpdates = viewModel.upNextUpdates,
                firstUpNextCard = viewModel::firstUpNextCard,
                resumeWatching = viewModel::resumeWatching,
                onTogglePin = viewModel::togglePin,
                onOpenApp = { AppLauncher.open(context, it) },
                onOpenHero = { item -> viewModel.openHero(item) { AppLauncher.open(context, item) } },
                onAppFocused = viewModel::prepareShelf,
                onMoveInGrid = viewModel::moveInGrid,
                onRestoreOrder = viewModel::setGridOrder,
                onHideApp = viewModel::hideApp,
                onUninstallApp = onUninstall,
                settings = { modifier, onBack ->
                    val settingsState by settingsViewModel.state.collectAsStateWithLifecycle()
                    val appsViewModel = sygixViewModel(::appsViewModel)
                    val appsState by appsViewModel.state.collectAsStateWithLifecycle()
                    val hiddenContentsState by hiddenContentsViewModel.state.collectAsStateWithLifecycle()
                    val remoteViewModel = launcher?.let { system -> sygixViewModel { graph -> remoteViewModel(graph, system.state, system.actions) } }
                    val remoteState = remoteViewModel?.state?.collectAsStateWithLifecycle()?.value ?: RemoteState()
                    SettingsScreen(
                        sections = settingsSections(
                            state = settingsState,
                            counts = settingsViewModel.counts.collectAsStateWithLifecycle(),
                            actions = settingsViewModel.actions,
                            apps = appsState,
                            appsActions = appsViewModel.actions,
                            addApps = addApps,
                            onAddApps = addAppsViewModel.actions.onOpen,
                            onUninstallApp = onUninstall,
                            contents = hiddenContentsState,
                            contentsActions = hiddenContentsViewModel.actions,
                            homeScreenRows = { enabled -> LauncherSystemControls(launcherState, launcherActions, enabled && !launcherState.guideShown) },
                            remote = remoteState,
                            remoteActions = remoteViewModel?.actions ?: RemoteSettingsActions(),
                            trackingContent = { enabled, focus ->
                                if (trackingUi != null) TrackingSettingsContent(trackingUi, trackingViewModel, enabled && !trackingUi.modal, focus)
                            },
                        ),
                        modifier = modifier,
                        onBack = onBack,
                        homeHandlesBack = homeHandlesBack,
                    )
                },
                onSettingsOpened = settingsViewModel.actions.onSourcesEntered,
                glassBlur = glassBlur,
                clock = viewModel.clock,
                updateBadge = viewModel.updateBadge,
                interactive = interactive,
                homeHandlesBack = homeHandlesBack,
                onHeroVisualReady = viewModel::onHeroVisualReady,
                onHeroDisplayed = viewModel::onHeroDisplayed,
                gridReady = startup == StartupPhase.Done,
                launcherState = launcherState,
                launcherActions = launcherActions,
                trackingViewModel = trackingViewModel,
                trackingUi = trackingUi,
                visualMotion = visualMotion,
                addApps = addApps,
                addAppsActions = addAppsViewModel.actions,
            )
        }
    }
}

internal enum class Zone { HERO, DOCK, GRID }

@Composable
private fun HeroCapsule(
    clock: StateFlow<String>,
    updateBadge: StateFlow<Boolean>,
    glassActive: Boolean,
    gearFocusEnabled: Boolean,
    gearFocus: FocusRequester,
    onGearFocused: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.testTag("hero-capsule"),
        shape = CapsuleShape,
        active = glassActive,
        look = GlassLook.Capsule,
    ) {
        Row(
            Modifier
                .height(Dimens.CapsuleHeight)
                .padding(
                start = Dimens.CapsulePaddingStart,
                top = Dimens.CapsulePadding,
                end = Dimens.CapsulePadding,
                bottom = Dimens.CapsulePadding,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.CapsuleSpacing),
        ) {
            ClockText(clock)
            SettingsGear(
                updateBadge = updateBadge,
                focusEnabled = gearFocusEnabled,
                focusRequester = gearFocus,
                onFocusedChange = onGearFocused,
                onOpen = onOpenSettings,
            )
        }
    }
}

@Composable
private fun ClockText(clock: StateFlow<String>) {
    val time by clock.collectAsStateWithLifecycle()
    Text(time, style = TextStyles.Clock, color = SygixColors.OnDark, maxLines = 1, modifier = Modifier.testTag("hero-clock"))
}

@Composable
private fun SettingsGear(
    updateBadge: StateFlow<Boolean>,
    focusEnabled: Boolean,
    focusRequester: FocusRequester,
    onFocusedChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    val label = stringResource(R.string.settings_title)
    val badge by updateBadge.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf(false) }
    val progress = rememberFocusProgress(focused)
    Box(
        Modifier
            .testTag("settings-gear")
            .semantics { contentDescription = label }
            .tvFocusable(
                onFocused = {
                    focused = it
                    onFocusedChange(it)
                },
                focusRequester = focusRequester,
                enabled = focusEnabled,
            )
            .tvClickable(onClick = onOpen)
            .graphicsLayer {
                val p = progress.value
                val scale = 1f + (Dimens.GearFocusScale - 1f) * p
                scaleX = scale
                scaleY = scale
                shadowElevation = Dimens.GearFocusElevation.toPx() * p
                shape = CircleShape
                clip = false
            }
            .drawBehind { drawCircle(lerp(SygixColors.GearRest, SygixColors.OnDark, progress.value)) }
            .size(Dimens.GearButton),
        contentAlignment = Alignment.Center,
    ) {
        GearIcon(Modifier.size(Dimens.GearIcon)) { lerp(SygixColors.OnDark, SygixColors.OnPill, progress.value) }
        if (badge) Badge(BadgePlacement.CORNER, tag = "update-badge-gear")
    }
}

@Composable
private fun GearIcon(modifier: Modifier = Modifier, color: () -> Color) {
    Spacer(
        modifier.drawWithCache {
            val stroke = Stroke(
                width = size.minDimension * GearStroke,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            val outline = gearOutline(size, stroke.width)
            val hub = size.minDimension / 2f * GearHub
            onDrawBehind {
                val tint = color()
                drawPath(outline, tint, style = stroke)
                drawCircle(tint, radius = hub, style = stroke)
            }
        },
    )
}

private fun gearOutline(size: Size, strokeWidth: Float): Path {
    val center = size.center
    val outer = size.minDimension / 2f - strokeWidth / 2f
    val body = outer * 0.74f
    val toothWidth = outer * 0.38f
    var outline = Path().apply { addOval(Rect(center, body)) }
    for (i in 0 until GearTeeth) {
        val tooth = Path().apply {
            addRoundRect(
                RoundRect(
                    Rect(Offset(center.x - toothWidth / 2f, center.y - outer), Size(toothWidth, outer - body * 0.6f)),
                    CornerRadius(toothWidth * 0.3f),
                ),
            )
            transform(
                Matrix().apply {
                    translate(center.x, center.y)
                    rotateZ(i * 360f / GearTeeth)
                    translate(-center.x, -center.y)
                },
            )
        }
        outline = Path.combine(PathOperation.Union, outline, tooth)
    }
    return outline
}

private const val GearStroke = 1.8f / 24f
private const val GearHub = 0.25f
private const val GearTeeth = 8

private val CapsuleShape = RoundedCornerShape(percent = 50)

private val NoAutoScroll = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LauncherHome(
    catalog: Catalog,
    hero: HeroState,
    onTogglePin: (TvApp) -> Unit,
    onOpenApp: (TvApp) -> Unit = {},
    onOpenHero: (HeroItem) -> Unit = {},
    onAppFocused: (String) -> Unit = {},
    onMoveInGrid: (TvApp, Int) -> Unit = { _, _ -> },
    onRestoreOrder: (List<String>) -> Unit = {},
    onHideApp: (TvApp) -> Unit = {},
    onUninstallApp: (TvApp) -> Unit = {},
    settings: @Composable (modifier: Modifier, onBack: () -> Unit) -> Unit = { _, _ -> },
    onSettingsOpened: () -> Unit = {},
    initialZone: Zone = Zone.HERO,
    glassBlur: Boolean = true,
    clock: StateFlow<String> = remember { MutableStateFlow("") },
    updateBadge: StateFlow<Boolean> = remember { MutableStateFlow(false) },
    interactive: Boolean = true,
    homeHandlesBack: Boolean = true,
    onHeroVisualReady: () -> Unit = {},
    onHeroDisplayed: (String?) -> Unit = {},
    gridReady: Boolean = true,
    upNext: UpNextState? = null,
    onOpenUpNext: (UpNextItem) -> Unit = {},
    onOpenUpNextSource: (UpNextItem, UpNextSourceEntry) -> Unit = { _, _ -> },
    onRetryUpNext: () -> Unit = {},
    onRemoveUpNext: (UpNextItem) -> Unit = {},
    onUpNextReturnHandled: (Long) -> Unit = {},
    upNextUpdates: Flow<Unit> = emptyFlow(),
    firstUpNextCard: suspend () -> String? = { null },
    resumeWatching: suspend (pending: () -> Boolean) -> Boolean = { false },
    launcherState: LauncherSystemState = LauncherSystemState(),
    launcherActions: LauncherSystemActions = LauncherSystemActions(),
    trackingViewModel: fr.sygix.sygixos.tracking.TrackingViewModel? = null,
    trackingUi: fr.sygix.sygixos.tracking.TrackingUiState? = null,
    visualMotion: Boolean = true,
    addApps: AddAppsState = AddAppsState(),
    addAppsActions: AddAppsActions = AddAppsActions(),
) {
    var zone by rememberSaveable { mutableStateOf(initialZone) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsVisit by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(settingsOpen, trackingViewModel) { trackingViewModel?.settingsOpen(settingsOpen) }
    var movingApp by remember { mutableStateOf<String?>(null) }
    var orderBeforeMove by remember { mutableStateOf<List<String>>(emptyList()) }
    val haze = rememberHazeState()
    val settingsHaze = rememberHazeState()
    val backdrop = remember { GlassBackdrop() }
    var menuApp by remember { mutableStateOf<TvApp?>(null) }
    var menuItem by remember { mutableStateOf<UpNextItem?>(null) }
    val heroFocus = remember { FocusRequester() }
    val dockFocus = remember { FocusRequester() }
    val gridFocus = remember { FocusRequester() }
    val gearFocus = remember { FocusRequester() }
    var gearFocused by remember { mutableStateOf(false) }
    val dockAvailable = catalog.dock.isNotEmpty()
    val gridAvailable = GridSections.hasFocusTarget(catalog.grid.size + catalog.addable.size, upNext)
    var trackingReturnGear by remember { mutableStateOf(false) }
    val menuOpen = menuApp != null || menuItem != null || trackingUi?.modal == true || addApps.open
    LaunchedEffect(trackingUi?.modal) {
        if (trackingUi?.modal != true && trackingReturnGear) {
            trackingReturnGear = false; gearFocused = true; gearFocus.requestAfterFrames()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(upNextUpdates, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { upNextUpdates.collect() }
    }
    val launcherOverlay = launcherState.guideShown
    val bubbleFocus = remember { TrackingBubbleFocus() }
    val bubble = trackingUi?.bubble?.takeIf { trackingViewModel != null && !settingsOpen && !trackingUi.modal && !launcherOverlay }
    val upNextCards = (upNext?.content as? UpNextContent.Items)?.items.orEmpty()
    val bubblePlacement = TrackingBubblePlacement.of(bubble, upNextCards.map { it.tracking?.parent }, bubbleFocus.anchor)
    TrackingBubbleRestoreEffect(bubbleFocus.update(bubblePlacement, bubble?.actions.orEmpty()), menuOpen || settingsOpen, gridFocus, heroFocus)
    var gridTarget by remember { mutableStateOf<String?>(null) }
    fun closeOverlays() {
        trackingViewModel?.close()
        addAppsActions.onReset()
        settingsOpen = false
        menuApp = null
        menuItem = null
        if (movingApp != null) onRestoreOrder(orderBeforeMove)
        movingApp = null
        gridTarget = null
    }
    suspend fun showHero() {
        gearFocused = false
        zone = Zone.HERO
        heroFocus.requestAfterFrames()
    }
    var handledHome by remember { mutableStateOf(launcherState.homeRequest) }
    LaunchedEffect(launcherState.homeRequest) {
        if (handledHome == launcherState.homeRequest) return@LaunchedEffect
        handledHome = launcherState.homeRequest
        closeOverlays()
        showHero()
    }
    val currentCatalog by rememberUpdatedState(catalog)
    suspend fun showInGrid(target: String?) {
        if (target == null) return showHero()
        gridTarget = target
        zone = Zone.GRID
    }
    LaunchedEffect(launcherState.request?.id, gridReady) {
        val request = launcherState.request
        if (request == null || !gridReady) return@LaunchedEffect
        val pending = { launcherActions.requestPending(request) }
        closeOverlays()
        when (val action = request.action) {
            RemoteAction.ResumeWatching -> if (!resumeWatching(pending) && pending()) showHero()
            is RemoteAction.OpenScreen -> when (action.screen) {
                SygixScreen.HOME -> showHero()
                SygixScreen.UP_NEXT -> firstUpNextCard().let { card -> if (pending()) showInGrid(card) }
                SygixScreen.APPS -> currentCatalog.run { showInGrid(grid.firstOrNull()?.packageName ?: GridSections.ADD_KEY.takeIf { addable.isNotEmpty() }) }
                SygixScreen.SETTINGS -> {
                    gearFocused = false
                    zone = Zone.HERO
                    onSettingsOpened()
                    settingsVisit++
                    settingsOpen = true
                }
            }
            else -> Unit
        }
        launcherActions.requestHandled(request)
    }

    LaunchedEffect(dockAvailable) {
        if (zone == Zone.DOCK && !dockAvailable) zone = Zone.HERO
    }
    LaunchedEffect(gridAvailable) {
        if (zone == Zone.GRID && !gridAvailable) zone = Zone.HERO
    }
    LaunchedEffect(zone, menuOpen, settingsOpen, interactive, launcherOverlay) {
        if (!interactive || menuOpen || settingsOpen || launcherOverlay) return@LaunchedEffect
        val target = when (zone) {
            Zone.HERO -> if (gearFocused) gearFocus else heroFocus
            Zone.DOCK -> dockFocus
            Zone.GRID -> gridFocus
        }
        target.requestAfterFrames(2)
    }

    val heroVisible = zone != Zone.GRID
    val heroNow = rememberUpdatedState(hero)
    var hiddenHeroVisuals by remember { mutableStateOf(hero.validated) }
    SideEffect { if (heroVisible) hiddenHeroVisuals = hero.validated }
    val heroVisuals = if (heroVisible) hero.validated else hiddenHeroVisuals
    val pageScroll = rememberScrollState()
    val pageFollower = remember(pageScroll) { ScrollFollower(pageScroll) }
    val navigation = LocalFastNavigation.current
    var gridAnchor by remember { mutableStateOf<GridScroll.Anchor?>(null) }
    val density = LocalDensity.current

    CompositionLocalProvider(LocalHazeState provides haze.takeIf { glassBlur }) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (launcherOverlay) return@onPreviewKeyEvent false
                if (!homeHandlesBack && e.key == Key.Back) return@onPreviewKeyEvent false
                if (settingsOpen) return@onPreviewKeyEvent false
                if (trackingUi?.modal == true || addApps.open) return@onPreviewKeyEvent false
                if (addApps.adding(catalog)) addAppsActions.onReset()
                if (bubbleFocus.focused) return@onPreviewKeyEvent false
                if (e.key == Key.DirectionRight && zone == Zone.HERO && gearFocused && trackingUi?.tracking?.failure != null) {
                    trackingReturnGear = true; trackingViewModel?.showStatus(); return@onPreviewKeyEvent true
                }
                if (menuOpen) {
                    return@onPreviewKeyEvent if (e.key == Key.Back) { menuApp = null; menuItem = null; true } else false
                }
                movingApp?.let { moving ->
                    val app = catalog.grid.firstOrNull { it.packageName == moving }
                    return@onPreviewKeyEvent when (e.key) {
                        Key.DirectionLeft -> { app?.let { onMoveInGrid(it, -1) }; true }
                        Key.DirectionRight -> { app?.let { onMoveInGrid(it, 1) }; true }
                        Key.DirectionUp -> { app?.let { onMoveInGrid(it, -Dimens.GridColumns) }; true }
                        Key.DirectionDown -> { app?.let { onMoveInGrid(it, Dimens.GridColumns) }; true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { movingApp = null; true }
                        Key.Back -> { onRestoreOrder(orderBeforeMove); movingApp = null; true }
                        else -> false
                    }
                }
                when (e.key) {
                    Key.DirectionDown -> when {
                        zone == Zone.HERO && gearFocused -> { heroFocus.tryRequestFocus(); true }
                        zone == Zone.HERO -> { zone = if (dockAvailable) Zone.DOCK else Zone.GRID; true }
                        zone == Zone.DOCK -> { zone = Zone.GRID; true }
                        else -> false
                    }
                    Key.DirectionRight -> zone == Zone.HERO && !gearFocused && bubbleFocus.focusHero()
                    Key.DirectionUp -> when {
                        zone == Zone.HERO && !gearFocused -> { gearFocus.tryRequestFocus(); true }
                        zone == Zone.HERO -> true
                        zone == Zone.DOCK -> { zone = Zone.HERO; true }
                        else -> false
                    }
                    Key.Back -> {
                        if (zone == Zone.HERO && gearFocused) heroFocus.tryRequestFocus() else zone = Zone.HERO
                        true
                    }
                    else -> false
                }
            },
    ) {
        val viewportHeight = maxHeight
        val viewport = with(density) { viewportHeight.toPx() }
        val heroOnScreen by remember(viewport) { derivedStateOf { HomePage.heroOnScreen(pageScroll.value, viewport) } }
        LaunchedEffect(viewport) {
            var previous: Boolean? = null
            snapshotFlow {
                val gridActive = zone == Zone.GRID
                gridActive to HomePage.target(gridActive, gridAnchor, viewport)
            }.collect { (gridActive, target) ->
                val transition = HomePage.transition(previous, gridActive)
                previous = gridActive
                val spec = when {
                    transition == HomePage.Transition.SNAP || navigation.active -> null
                    transition == HomePage.Transition.ZONE -> tween<Float>(Motion.PAGE_SCROLL_MS, easing = AppleEasing)
                    else -> tween(Motion.SHELF_EXPAND_MS, easing = AppleEasing)
                }
                launch { pageFollower.follow(spec) { (target.roundToInt() - pageScroll.value).toFloat() } }
            }
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides NoAutoScroll) {
            Column(Modifier.fillMaxSize().placedWhen { !settingsOpen }.verticalScroll(pageScroll, enabled = false)) {
                Box(Modifier.fillMaxWidth().height(viewportHeight)) {
                    HeroStage(
                        items = hero.items,
                        validatedVisuals = heroVisuals,
                        generations = hero.generations,
                        active = interactive && zone == Zone.HERO && !menuOpen && !settingsOpen && !launcherOverlay,
                        stillActive = { zone == Zone.HERO && !menuOpen && !settingsOpen && !launcherOverlay },
                        visible = heroVisible && !settingsOpen,
                        keepVideo = settingsOpen,
                        focusRequester = heroFocus,
                        claimFocus = !gearFocused && !launcherOverlay,
                        onOpen = onOpenHero,
                        onVisualReady = onHeroVisualReady,
                        onDisplayed = onHeroDisplayed,
                        motion = interactive,
                        visualMotion = visualMotion,
                        backdrop = backdrop,
                        openAccessory = {
                            if (bubble != null && trackingViewModel != null && bubblePlacement == TrackingBubblePlacement.Hero) CompositionLocalProvider(
                                LocalHazeState provides null, LocalGlassBackdrop provides backdrop.takeIf { glassBlur }) {
                                TrackingBubbleView(bubble, bubbleFocus, interactive && zone == Zone.HERO && !menuOpen && !launcherOverlay,
                                    trackingViewModel::bubbleAction, trackingViewModel::dismissNotice, { heroFocus.tryRequestFocus() }, trackingViewModel::noticeFocused, beside = true)
                            }
                        },
                        glass = glassBlur,
                        holdRotation = bubble != null && bubblePlacement == TrackingBubblePlacement.Hero,
                        modifier = Modifier.testTag("zone-hero").hazeSource(haze, zIndex = 0f),
                    )
                    CompositionLocalProvider(LocalGlassBackdrop provides backdrop.takeIf { glassBlur }) {
                        Dock(
                            apps = catalog.dock,
                            active = heroOnScreen,
                            focusEnabled = interactive && zone == Zone.DOCK && !menuOpen && !launcherOverlay,
                            focusRequester = dockFocus,
                            onTileClick = onOpenApp,
                            onTileLongClick = { menuApp = it },
                            modifier = Modifier.testTag("zone-dock").align(Alignment.BottomCenter),
                        )
                        if (!settingsOpen) {
                            HeroCapsule(
                                clock = clock,
                                updateBadge = updateBadge,
                                glassActive = heroOnScreen,
                                gearFocusEnabled = interactive && zone == Zone.HERO && !menuOpen && !launcherOverlay,
                                gearFocus = gearFocus,
                                onGearFocused = { gearFocused = it },
                                onOpenSettings = {
                                    onSettingsOpened()
                                    settingsOpen = true
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = Dimens.CapsuleTop, end = Dimens.CapsuleEnd),
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .testTag("zone-grid")
                        .fillMaxWidth()
                        .heightIn(min = viewportHeight)
                        .hazeSource(haze, zIndex = 1f),
                ) {
                    AmbientGradient(Modifier.matchParentSize())
                    if (gridReady) HomeGrid(
                        catalog = catalog,
                        focusEnabled = interactive && zone == Zone.GRID && !menuOpen && !launcherOverlay,
                        focusRequester = gridFocus,
                        shelfPrograms = { heroNow.value.let { if (it.fromApps) it.shelfItems ?: it.items else emptyList() } },
                        validatedVisuals = { heroNow.value.let { it.shelfValidated ?: it.validated } },
                        checkedVisuals = { heroNow.value.let { it.shelfChecked ?: it.checked } },
                        onAppFocused = onAppFocused,
                        onExitUp = { zone = if (dockAvailable) Zone.DOCK else Zone.HERO },
                        onTileClick = onOpenApp,
                        onTileLongClick = { menuApp = it },
                        origin = viewport,
                        viewport = viewport,
                        anchor = { gridAnchor },
                        onAnchor = { gridAnchor = it },
                        scroll = { pageScroll.value },
                        movingApp = movingApp,
                        upNext = upNext,
                        onOpenUpNext = onOpenUpNext,
                        onUpNextMenu = { if (trackingViewModel?.menu(it) != true) menuItem = it },
                        onRetryUpNext = onRetryUpNext,
                        onUpNextReturnHandled = onUpNextReturnHandled,
                        target = gridTarget ?: addApps.toFocus(catalog),
                        onTargetFocused = { gridTarget = null; addAppsActions.onReset() },
                        trackingStatus = {
                            trackingUi?.tracking?.takeIf { it.actionRequired }?.failure?.let { failure -> Text(
                                stringResource(fr.sygix.sygixos.ui.settings.trackingIndicatorLabel(failure)),
                                style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary,
                                modifier = Modifier.testTag("tracking-status"),
                            ) }
                        },
                        upNextOverlay = { row ->
                            val card = bubblePlacement as? TrackingBubblePlacement.Card
                            if (bubble != null && card != null && trackingViewModel != null) CompositionLocalProvider(LocalHazeState provides null) {
                                UpNextBubbleAnchor(card.index, row) {
                                    TrackingBubbleView(bubble, bubbleFocus, interactive && zone == Zone.GRID && !menuOpen && !launcherOverlay,
                                        trackingViewModel::bubbleAction, trackingViewModel::dismissNotice, { gridFocus.tryRequestFocus() }, trackingViewModel::noticeFocused)
                                }
                            }
                        },
                        overlayFocused = { bubbleFocus.focused },
                        overlayEntry = { key ->
                            val card = bubblePlacement as? TrackingBubblePlacement.Card
                            card != null && key == upNextCards.getOrNull(card.index)?.key && bubbleFocus.focusFirst()
                        },
                        visualMotion = visualMotion,
                        onAddApp = addAppsActions.onOpen,
                        modifier = Modifier.testTag("home-grid"),
                    )
                }
            }
        }
        if (movingApp != null) {
            GlassSurface(
                Modifier
                    .testTag("move-banner")
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Dimens.DockBottomMargin)
                    .zIndex(5f),
                shape = CapsuleShape,
            ) {
                Text(
                    stringResource(R.string.move_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
        val overlayHaze = (if (settingsOpen) settingsHaze else haze).takeIf { glassBlur }
        if (settingsOpen) CompositionLocalProvider(LocalHazeState provides overlayHaze) {
            key(settingsVisit) { settings(Modifier.hazeSource(settingsHaze)) { settingsOpen = false } }
        }
        menuItem?.let { item ->
            UpNextContextMenu(
                item,
                onOpen = { source -> onOpenUpNextSource(item, source); menuItem = null },
                onRemove = { onRemoveUpNext(item); menuItem = null },
                modifier = Modifier.zIndex(10f),
                onAddToTracking = if (item.tracking?.membership == fr.sygix.sygixos.tracking.AccountMembership.ABSENT && trackingViewModel != null) ({ trackingViewModel.addLocal(item); menuItem = null }) else null,
            )
        }
        menuApp?.let { app ->
            AppContextMenu(
                app = app,
                pinState = AppCatalog.pinState(catalog.dock, app.packageName),
                onTogglePin = { onTogglePin(app); menuApp = null },
                onHide = { onHideApp(app); menuApp = null },
                onUninstall = { onUninstallApp(app); menuApp = null },
                onMove = if (zone == Zone.GRID) {
                    {
                        orderBeforeMove = catalog.grid.map { it.packageName }
                        movingApp = app.packageName
                        menuApp = null
                    }
                } else {
                    null
                },
                modifier = Modifier.zIndex(10f),
            )
        }
        if (addApps.open) CompositionLocalProvider(LocalHazeState provides overlayHaze) {
            AddAppsPanel(
                catalog.addable,
                addApps.failed,
                onAdd = { if (!addApps.adding(catalog)) addAppsActions.onAdd(it) },
                onClose = if (settingsOpen) addAppsActions.onReset else addAppsActions.onClose,
            )
        }
        if (trackingUi != null && trackingViewModel != null) CompositionLocalProvider(LocalHazeState provides overlayHaze) {
            fr.sygix.sygixos.ui.settings.TrackingPanels(trackingUi, trackingViewModel)
        }
        if (launcherState.guideShown) CompositionLocalProvider(LocalHazeState provides overlayHaze) { DefaultLauncherPanel(launcherState, launcherActions) }
    }
    }
}

private fun Modifier.placedWhen(placed: () -> Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { if (placed()) placeable.place(0, 0) }
}
