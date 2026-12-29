/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import fr.sygix.sygixos.R
import fr.sygix.sygixos.RemoteKeys
import fr.sygix.sygixos.core.designsystem.RowStateKind
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.SygixOsTheme
import fr.sygix.sygixos.core.designsystem.assertStateIcon
import fr.sygix.sygixos.domain.TsuyuProbe
import fr.sygix.sygixos.model.*
import fr.sygix.sygixos.textLayout
import fr.sygix.sygixos.ui.settings.LauncherSystemActions
import fr.sygix.sygixos.ui.settings.LauncherSystemControls
import fr.sygix.sygixos.ui.settings.launcherSummaryLabel
import fr.sygix.sygixos.ui.settings.shows
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class DefaultLauncherPanelTest : RemoteKeys {
    @get:Rule override val compose = createComposeRule()
    override val keyTarget = "setup-panel"
    private val state = mutableStateOf(LauncherSystemState(accessibility = SystemControlState.INACTIVE, overlay = SystemControlState.INACTIVE, defaultLauncher = DefaultLauncherState(snapshot = HomeScreenSnapshot())))
    private val actions = mutableListOf<SetupAction>()
    private fun show(screen: SetupScreen = SetupScreen.CHOICE) {
        state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(screen = screen))
        compose.setContent { SygixOsTheme { Box(Modifier.fillMaxSize()) { DefaultLauncherPanel(state.value, LauncherSystemActions(setup = { actions += it })) } } }
        compose.waitForIdle()
    }

    @Test fun choiceInitialFocusAndEdgesAreContained() {
        show()
        compose.onNodeWithTag("setup-choice-auto").assertIsFocused()
        send(Key.DirectionDown); compose.onNodeWithTag("setup-choice-manual").assertIsFocused()
        send(Key.DirectionDown); send(Key.DirectionDown); compose.onNodeWithTag("setup-later").assertIsFocused()
        send(Key.DirectionUp); send(Key.DirectionUp); send(Key.DirectionUp)
        send(Key.DirectionLeft); send(Key.DirectionRight)
        compose.onNodeWithTag("setup-choice-auto").assertIsFocused()
        compose.onNodeWithTag("setup-mascot").assertExists()
        send(Key.Back); assertEquals(listOf(SetupAction.BACK), actions)
    }

    @Test fun unavailableChoiceFocusesManualAndAutoDoesNothing() {
        state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(access = AdbAccessState.UNREACHABLE))
        show()
        compose.onNodeWithTag("setup-choice-manual").assertIsFocused()
        send(Key.DirectionUp); send(Key.DirectionCenter)
        assertEquals(listOf(SetupAction.NONE), actions)
        compose.onNodeWithTag("setup-choice-auto-state", useUnmergedTree = true).assertTextEquals("Indisponible sur cette TV")
    }

    @Test fun debugAndAuthorizeFocusTheExplicitAction() {
        show(SetupScreen.DEBUG)
        compose.onNodeWithTag("setup-debug-open").assertIsFocused()
        compose.onNodeWithTag("setup-debug-step-1").assertExists()
        send(Key.DirectionUp); send(Key.DirectionDown)
        compose.onNodeWithTag("setup-debug-open").assertIsFocused()
        compose.runOnIdle { state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(screen = SetupScreen.AUTHORIZE, debugEnabled = true)) }
        compose.onNodeWithTag("setup-authorize-continue").assertIsFocused()
        send(Key.DirectionCenter); assertEquals(listOf(SetupAction.AUTHORIZE), actions)
    }

    @Test fun rejectedAuthorizationHasErrorAndRetryFocus() {
        state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(error = true))
        show(SetupScreen.AUTHORIZE)
        compose.onNodeWithTag("setup-error-title", useUnmergedTree = true).assertTextEquals("Autorisation refusée")
        compose.onNodeWithTag("setup-authorize-retry").assertIsFocused()
        send(Key.DirectionLeft); compose.onNodeWithTag("setup-authorize-back").assertIsFocused()
        send(Key.DirectionLeft); send(Key.DirectionUp); send(Key.DirectionDown)
        compose.onNodeWithTag("setup-authorize-back").assertIsFocused()
    }

    @Test fun confirmationDefaultsAreDistinctAndHaveNoMascot() {
        show(SetupScreen.DISABLE)
        compose.onNodeWithTag("confirm-disable-cancel").assertIsFocused()
        compose.onNodeWithTag("setup-mascot").assertDoesNotExist()
        send(Key.DirectionRight); send(Key.DirectionCenter)
        assertEquals(listOf(SetupAction.DISABLE), actions)
        compose.runOnIdle { state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(screen = SetupScreen.RESTORE)) }
        compose.onNodeWithTag("confirm-restore-accept").assertIsFocused()
        send(Key.DirectionRight); compose.onNodeWithTag("confirm-restore-accept").assertIsFocused()
    }

    @Test fun manualRowsAndOverlayAreOrderedWithVendorUnavailable() {
        state.value = state.value.copy(bootEnabled = true, defaultLauncher = state.value.defaultLauncher.copy(snapshot = HomeScreenSnapshot(vendorManager = true)))
        show(SetupScreen.MANUAL)
        compose.onNodeWithTag("setup-manual-home").assertIsFocused()
        send(Key.DirectionDown); compose.onNodeWithTag("setup-manual-boot").assertIsFocused()
        send(Key.DirectionDown); compose.onNodeWithTag("setup-manual-overlay").assertIsFocused()
        send(Key.DirectionDown); compose.onNodeWithTag("setup-manual-vendor-boot").assertIsFocused()
        send(Key.DirectionCenter); assertEquals(listOf(SetupAction.NONE), actions)
        send(Key.DirectionDown); compose.onNodeWithTag("setup-manual-finish").assertIsFocused()
    }

    @Test fun theHomeRowPointsToTheAutomaticSetupOnlyAfterATry() {
        show(SetupScreen.MANUAL)
        val open = "OK : ouvre le réglage Android correspondant"
        listOf(
            Triple(SystemControlState.INACTIVE, false, "À faire" to open),
            Triple(SystemControlState.PENDING, true, "En attente…" to open),
            Triple(SystemControlState.INACTIVE, true, "À faire" to "Si SygixOs se décoche tout seul, utilisez la configuration automatique."),
            Triple(SystemControlState.BLOCKED, false, "Bloqué" to "Cette TV bloque ce réglage. Utilisez la configuration automatique."),
        ).forEach { (accessibility, tried, shown) ->
            compose.runOnIdle { state.value = state.value.copy(accessibility = accessibility, accessibilityTried = tried) }
            compose.onNodeWithTag("setup-manual-home-state", useUnmergedTree = true).assertTextEquals(shown.first)
            compose.onNodeWithTag("setup-manual-home").assertIsFocused().shows(shown.second)
        }
    }

    @Test fun removedOverlayReturnsFocusToBootRow() {
        state.value = state.value.copy(bootEnabled = true, focusReturn = GuideStep.OVERLAY, overlay = SystemControlState.ACTIVE)
        show(SetupScreen.MANUAL)
        compose.onNodeWithTag("setup-manual-overlay").assertDoesNotExist()
        compose.onNodeWithTag("setup-manual-boot").assertIsFocused()
    }

    @Test fun settingsPanelStartsOnRelaunchAndRestoreIsConditional() {
        show(SetupScreen.PANEL)
        compose.onNodeWithTag("launcher-panel-relaunch").assertIsFocused()
        compose.onNodeWithTag("launcher-panel-restore").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(snapshot = HomeScreenSnapshot(stock = mapOf("com.google.android.apps.tv.launcherx" to StockHomeState.DISABLED_USER)))) }
        send(Key.DirectionDown)
        compose.onNodeWithTag("launcher-panel-restore").assertIsFocused()
    }

    @Test fun accessibilityConnectionChangesDoNotStealPanelFocus() {
        show(SetupScreen.PANEL)
        send(Key.DirectionUp)
        compose.onNodeWithTag("launcher-panel-manual").assertIsFocused()
        compose.runOnIdle { state.value = state.value.copy(accessibility = SystemControlState.PENDING) }
        compose.onNodeWithTag("launcher-panel-manual").assertIsFocused()
        compose.runOnIdle { state.value = state.value.copy(accessibility = SystemControlState.ACTIVE) }
        compose.onNodeWithTag("launcher-panel-manual").assertIsFocused()
    }

    @Test fun detailsShowOnlyRecordedChangesAndStock() {
        state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(modifications = setOf(SetupStep.HOME)))
        show(SetupScreen.DETAILS)
        compose.onNodeWithTag("setup-details-close").assertIsFocused()
        compose.onNodeWithTag("setup-details-item-home").assertExists()
        compose.onNodeWithTag("setup-details-item-overlay").assertDoesNotExist()
        compose.onNodeWithTag("setup-details-item-stock").assertExists()
        compose.onNodeWithTag("setup-mascot").assertDoesNotExist()
    }

    @Test fun failedStepShowsCancellationAndRetry() {
        state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(steps = mapOf(SetupStep.VENDOR_BOOT to SetupStepState.DONE, SetupStep.HOME to SetupStepState.FAILED, SetupStep.VERIFY to SetupStepState.CANCELLED)))
        show(SetupScreen.FAILED)
        compose.onNodeWithTag("setup-error").assertTextEquals("!", "L'écran d'accueil n'a pas pu être réglé", "La touche Home ouvre encore l'accueil Google TV. Vérifiez que le débogage est toujours activé, puis réessayez.")
        val title = compose.onNodeWithTag("setup-error-title", useUnmergedTree = true).fetchSemanticsNode().textLayout()
        assertEquals(SygixColors.OnDark, title!!.layoutInput.style.color)
        compose.onNodeWithTag("setup-step-boot-detail").assertTextEquals("La TV laisse SygixOs démarrer avec elle")
        compose.onNodeWithTag("setup-step-home-detail").assertTextEquals("La touche Home ouvre encore l'accueil Google TV")
        compose.onNodeWithTag("setup-step-verify-detail").assertTextEquals("Non effectuée")
        compose.onNodeWithTag("setup-failed-retry").assertIsFocused()
        compose.onNodeWithTag("setup-step-home-state").assertTextEquals("Échec")
        compose.assertStateIcon("setup-step-home", RowStateKind.PROBLEM)
        compose.onNodeWithTag("setup-step-verify-state").assertTextEquals("Annulée")
        compose.assertStateIcon("setup-step-verify", RowStateKind.NEUTRAL)
    }

    @Test fun vendorFailureAfterFallbackIsExplainedAndControlsFitTvViewport() {
        state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(steps = mapOf(
            SetupStep.VENDOR_BOOT to SetupStepState.FAILED, SetupStep.HOME to SetupStepState.DONE, SetupStep.VERIFY to SetupStepState.FAILED,
            SetupStep.ACCESSIBILITY to SetupStepState.DONE, SetupStep.OVERLAY to SetupStepState.DONE, SetupStep.BOOT to SetupStepState.DONE,
        )))
        show(SetupScreen.FAILED)
        compose.onNodeWithTag("setup-error-title", useUnmergedTree = true).assertTextEquals("Le démarrage automatique n'a pas pu être autorisé")
        compose.onNodeWithTag("setup-step-boot-state").assertTextEquals("Échec")
        compose.onNodeWithTag("setup-failed-retry").assertIsFocused().assertIsDisplayed()
        val panel = compose.onNodeWithTag("setup-failed").getUnclippedBoundsInRoot()
        val viewport = compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue("$panel", panel.top >= viewport.top && panel.bottom <= viewport.bottom)
    }

    @Test fun successTipDisappearsWhenDebugIsDisabled() {
        state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(debugEnabled = true, snapshot = HomeScreenSnapshot(effective = true)))
        show(SetupScreen.DONE)
        compose.onNodeWithTag("setup-done-finish").assertIsFocused()
        compose.onNodeWithTag("setup-done-tip").assertExists()
        compose.runOnIdle { state.value = state.value.copy(defaultLauncher = state.value.defaultLauncher.copy(debugEnabled = false)) }
        compose.onNodeWithTag("setup-done-tip").assertDoesNotExist()
    }

    @Test fun settingsSummaryPrioritizesActiveThenBlockedThenPartial() {
        val snapshot = DefaultLauncherState(snapshot = HomeScreenSnapshot())
        assertEquals(R.string.setup_state_configure, launcherSummaryLabel(snapshot, LauncherSystemState(accessibility = SystemControlState.INACTIVE)))
        assertEquals(R.string.setup_state_partial, launcherSummaryLabel(snapshot, LauncherSystemState(bootEnabled = true)))
        assertEquals(R.string.setup_state_blocked, launcherSummaryLabel(snapshot, LauncherSystemState(accessibility = SystemControlState.BLOCKED)))
        assertEquals(R.string.setup_state_active_summary, launcherSummaryLabel(snapshot.copy(snapshot = HomeScreenSnapshot(effective = true)), LauncherSystemState(accessibility = SystemControlState.BLOCKED)))
    }

    @Test fun aServiceActivatedThroughTsuyuDoesNotChangeTheSetupRoutes() {
        val configured = DefaultLauncherState(
            snapshot = HomeScreenSnapshot(effective = true),
            modifications = setOf(SetupStep.STOCK, SetupStep.ACCESSIBILITY),
            tsuyu = TsuyuProbe(installed = true, binder = true, apiVersion = 13, authorized = true),
        )
        fun rows(state: DefaultLauncherState) = defaultLauncherView(LauncherSystemState(defaultLauncher = state)).rows
        val activated = configured.copy(modifications = configured.modifications + SetupStep.SERVICE_REPAIR)
        assertEquals(rows(configured), rows(activated))
        val details = rows(activated.copy(screen = SetupScreen.DETAILS)).map { it.tag }
        assertEquals(rows(configured.copy(screen = SetupScreen.DETAILS)).map { it.tag } + "setup-details-item-repairs", details)
    }

    @Test fun settingsRowRendersBothRouteStatesWithTheIconOfEach() {
        compose.setContent { SygixOsTheme { Column { LauncherSystemControls(state.value, LauncherSystemActions(), true) } } }
        val detail = compose.onNode(hasAnyAncestor(hasTestTag("setting-launcher-guide")) and hasText("Automatique", substring = true), useUnmergedTree = true)
        val label = compose.onNodeWithTag("setting-launcher-guide-state", useUnmergedTree = true)
        detail.assertTextEquals("Automatique : à configurer · Par autorisations : à faire")
        label.assertTextEquals("À configurer")
        compose.assertStateIcon("setting-launcher-guide", RowStateKind.NEUTRAL)
        compose.runOnIdle { state.value = state.value.copy(bootEnabled = true) }
        detail.assertTextEquals("Automatique : à configurer · Par autorisations : en partie")
        label.assertTextEquals("En partie")
        compose.assertStateIcon("setting-launcher-guide", RowStateKind.NEUTRAL)
        compose.runOnIdle { state.value = state.value.copy(accessibility = SystemControlState.BLOCKED) }
        detail.assertTextEquals("Automatique : à configurer · Par autorisations : bloquée")
        label.assertTextEquals("Bloqué")
        compose.assertStateIcon("setting-launcher-guide", RowStateKind.PROBLEM)
        compose.runOnIdle { state.value = state.value.copy(accessibility = SystemControlState.INACTIVE, bootEnabled = false, defaultLauncher = state.value.defaultLauncher.copy(snapshot = HomeScreenSnapshot(effective = true))) }
        detail.assertTextEquals("Automatique : actif · Par autorisations : non utilisée")
        label.assertTextEquals("Actif")
        compose.assertStateIcon("setting-launcher-guide", RowStateKind.DONE)
    }
}
