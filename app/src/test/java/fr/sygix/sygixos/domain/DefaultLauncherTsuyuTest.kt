/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.data.*
import fr.sygix.sygixos.model.*
import fr.sygix.sygixos.ui.home.FakeLauncherGateway
import fr.sygix.sygixos.ui.home.FakeLauncherStore
import fr.sygix.sygixos.ui.home.LauncherSystemViewModel
import fr.sygix.sygixos.ui.home.SetupAction
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLauncherTsuyuTest {
    @get:Rule val main = MainDispatcherRule()

    private class Fixture(scope: CoroutineScope) : AdbAccess, HomeOperations, HomeStateReader, DefaultLauncherStore, TsuyuLink, TsuyuReleases, TsuyuInstaller {
        override val state = MutableStateFlow(AdbAccessState.DISABLED)
        override val arrivals = MutableSharedFlow<Unit>()
        var debug = false
        var options = false
        var adbAuthorized = false
        var port = true
        val portReplies = ArrayDeque<CompletableDeferred<Boolean>>()
        var connection: CompletableDeferred<AdbAccessState>? = null
        var recordFailure: Exception? = null
        var probe = TsuyuProbe()
        var release: TsuyuRelease? = TsuyuRelease("v1.0.0", false, "https://github.com/Sygix/Tsuyu/releases/download/v1.0.0/tsuyu.apk", 10, "a".repeat(64))
        var installResult: Result<Unit> = Result.success(Unit)
        var installGate: CompletableDeferred<Unit>? = null
        var permission = TsuyuPermission.GRANTED
        var opened = 0
        var boot: Int? = 4
        var snapshot = HomeScreenSnapshot(provisioned = true, ownHomeEnabled = true, resolvedHome = "com.google.android.apps.tv.launcherx/.home.HomeActivity",
            stock = StockHomePackages.associateWith { StockHomeState.ACTIVE })
        var memory = DefaultLauncherMemory()
        var memoryFailure = false
        var vendorModified = true
        var failDisable: String? = null
        var serviceFailure = false
        var connects = true
        var restricted = false
        var firstInstallation = 1L
        var installation = 1L
        var buttonsNeedService = false
        val reads = ArrayDeque<HomeScreenSnapshot>()
        val calls = mutableListOf<String>()
        var sourceAllowed = true
        val support = TsuyuSupport(this, this, this, includePrereleases = { false }, portReachable = { calls += "port"; portReplies.removeFirstOrNull()?.let { withContext(NonCancellable) { it.await() } } ?: port }, usingTsuyu = { probe.authorized && probe.binder }, binderWaitMs = 100, canInstallPackages = { sourceAllowed })
        val controller = DefaultLauncherController(this, this, this, this, scope, {}, { calls += "open-dev"; true }, verificationMs = 200,
            openAbout = { calls += "open-about"; true }, devOptions = { options }, tsuyu = support, bootCount = { boot }, installation = { Installation(firstInstallation, installation) }, clock = { 42L }, buttonsNeedService = { buttonsNeedService })

        override fun debugEnabled() = debug || probe.binder && probe.authorized
        override fun previouslyAuthorized() = adbAuthorized || probe.binder && probe.authorized
        override suspend fun connect(): Result<Unit> {
            calls += "connect"
            state.value = connection?.await() ?: AdbAccessState.READY
            return if (state.value == AdbAccessState.READY) Result.success(Unit) else Result.failure(IOException())
        }
        override suspend fun execute(command: String) = Result.success("")
        override fun close() { if (state.value == AdbAccessState.READY) state.value = AdbAccessState.LOST }
        override suspend fun read(): Result<HomeScreenSnapshot> = Result.success(reads.removeFirstOrNull() ?: snapshot)
        override suspend fun loadMemory() = if (memoryFailure) throw IOException() else memory
        override suspend fun rememberPrevious(component: String) = Unit
        override suspend fun record(step: SetupStep) { recordFailure?.let { throw it }; memory = memory.copy(modifications = memory.modifications + step) }
        override suspend fun markRepairAttempt(step: SetupStep, attempt: RepairAttempt) { memory = memory.copy(repairAttempts = memory.repairAttempts + (step to attempt)) }
        override suspend fun recordRepair(record: RepairRecord) { memory = memory.copy(lastRepair = record) }
        override suspend fun forget(step: SetupStep) { memory = memory.copy(modifications = memory.modifications - step) }
        override suspend fun recordServiceActivation(active: Boolean) { memory = memory.copy(serviceActivated = active) }
        override suspend fun recordServiceSeen(installation: Long?) { memory = memory.copy(serviceSeen = installation) }
        override suspend fun settingsRestricted(): Result<Boolean> { calls += "restricted?"; return Result.success(restricted) }
        override suspend fun grantVendorBoot(): Result<VendorBootOutcome> { calls += "vendor"; return Result.success(VendorBootOutcome(true, vendorModified)) }
        override suspend fun previousHome(): Result<String?> = Result.success(null)
        override suspend fun setHome(component: String): Result<Unit> { calls += "home"; return Result.success(Unit) }
        override suspend fun disable(packageName: String): Result<Unit> { calls += "disable:$packageName"; if (packageName == failDisable) return Result.failure(IllegalStateException()); snapshot = snapshot.copy(stock = snapshot.stock + (packageName to StockHomeState.DISABLED_USER), effective = packageName == StockHomePackages.last()); return Result.success(Unit) }
        override suspend fun restore(packageName: String): Result<Unit> { calls += "restore:$packageName"; snapshot = snapshot.copy(stock = snapshot.stock + (packageName to StockHomeState.ACTIVE), effective = false); return Result.success(Unit) }
        override suspend fun grantOverlay(): Result<Unit> { calls += "overlay"; snapshot = snapshot.copy(overlay = true); return Result.success(Unit) }
        override suspend fun removeAccessibility(): Result<Unit> { calls += "remove"; if (serviceFailure) return Result.failure(IllegalStateException()); snapshot = snapshot.copy(accessibilityEnabled = false, accessibilityConnected = false); return Result.success(Unit) }
        override suspend fun allowRestrictedSettings(): Result<Unit> { calls += "unblock"; return Result.success(Unit) }
        override suspend fun enableAccessibility(): Result<Unit> { calls += "accessibility"; if (serviceFailure) return Result.failure(IllegalStateException()); restricted = false; snapshot = snapshot.copy(accessibilityEnabled = true, accessibilityConnected = connects); return Result.success(Unit) }
        override suspend fun rebindAccessibility(): Result<Unit> { calls += "rebind"; snapshot = snapshot.copy(accessibilityConnected = connects); return Result.success(Unit) }
        override fun probe() = probe
        override suspend fun awaitBinder(timeoutMs: Long) = probe.binder
        override suspend fun requestPermission(): TsuyuPermission { calls += "permission"; if (permission == TsuyuPermission.GRANTED) probe = probe.copy(authorized = true); return permission }
        override fun open(): Boolean { opened++; return true }
        override suspend fun refresh(includePrereleases: Boolean): Result<TsuyuRelease?> = Result.success(release)
        override suspend fun lastKnown(): TsuyuRelease? = release
        override suspend fun install(onStep: (TsuyuInstallStep) -> Unit): Result<Unit> {
            calls += "install"
            onStep(TsuyuInstallStep.Downloading(42))
            installGate?.await()
            if (installResult.isSuccess) probe = probe.copy(installed = true)
            return installResult
        }
    }

    private val active = TsuyuProbe(installed = true, binder = true, apiVersion = 13, authorized = true)

    @Test fun tsuyuRouteWalksEveryStepWithACounter() = runTest {
        val f = Fixture(backgroundScope)
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        val s = { f.controller.state.value }
        assertEquals(SetupScreen.DEBUG, s().screen)
        assertEquals(1 to 5, s().counter)
        f.debug = true
        f.controller.onResume(); runCurrent()
        assertEquals(SetupScreen.TSUYU_INSTALL, s().screen)
        assertEquals(2 to 5, s().counter)
        assertTrue("port" in f.calls)
        f.controller.installTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_START, s().screen)
        assertEquals(3 to 5, s().counter)
        assertTrue(SetupStep.TSUYU in f.memory.modifications)
        f.controller.openTsuyu()
        assertEquals(1, f.opened)
        f.probe = f.probe.copy(binder = true, apiVersion = 13)
        f.controller.onResume(); runCurrent()
        assertEquals(SetupScreen.TSUYU_AUTHORIZE, s().screen)
        assertEquals(4 to 5, s().counter)
        f.controller.authorizeTsuyu(); runCurrent(); advanceTimeBy(5_000); runCurrent()
        assertTrue(s().screen in setOf(SetupScreen.MORE, SetupScreen.DONE))
        assertEquals(5 to 5, s().counter)
        assertTrue(SetupStep.REPAIR in f.memory.modifications)
    }

    @Test fun unreachablePortStopsBeforeAnyDownload() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; port = false }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        assertEquals(SetupScreen.CHOICE, f.controller.state.value.screen)
        assertEquals(AutomaticHomeState.UNAVAILABLE, f.controller.state.value.automatic)
        assertFalse("install" in f.calls)
    }

    @Test fun tsuyuStartedAfterAClosedPortCanBeUsedWithoutLeavingTheScreen() = runTest {
        for (authorized in listOf(true, false)) {
            val f = Fixture(backgroundScope).apply { debug = true; port = false }
            val s = { f.controller.state.value }
            runCurrent()
            f.controller.automaticWithTsuyu(); runCurrent()
            assertFalse(s().tsuyuRunning)
            f.probe = active.copy(authorized = authorized)
            f.arrivals.emit(Unit); runCurrent()
            assertEquals(SetupScreen.CHOICE, s().screen)
            assertTrue(s().tsuyuRunning)
            assertEquals(if (authorized) AutomaticHomeState.TODO else AutomaticHomeState.UNAVAILABLE, s().automatic)
            f.controller.automaticWithTsuyu(); runCurrent()
            assertEquals(if (authorized) SetupScreen.PROGRESS else SetupScreen.TSUYU_AUTHORIZE, s().screen)
            assertEquals(1, f.calls.count { it == "port" })
            assertEquals(0, f.opened)
        }
    }

    @Test fun aPortAnswerAfterChoosingWithoutTsuyuIsIgnored() = runTest {
        for (reachable in listOf(true, false)) {
            val f = Fixture(backgroundScope).apply { debug = true }
            val reply = CompletableDeferred<Boolean>().also { f.portReplies += it }
            runCurrent()
            f.controller.automaticWithTsuyu(); runCurrent()
            f.controller.withoutTsuyu(); runCurrent()
            val chosen = f.controller.state.value
            assertEquals(SetupScreen.AUTHORIZE, chosen.screen)
            reply.complete(reachable); runCurrent()
            assertEquals(chosen, f.controller.state.value)
        }
    }

    @Test fun aPortAnswerReplacedByANewStartIsIgnored() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true }
        val replaced = CompletableDeferred<Boolean>().also { f.portReplies += it }
        val latest = CompletableDeferred<Boolean>().also { f.portReplies += it }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        latest.complete(true); runCurrent()
        val answered = f.controller.state.value
        assertEquals(SetupScreen.TSUYU_INSTALL, answered.screen)
        replaced.complete(false); runCurrent()
        assertEquals(answered, f.controller.state.value)
    }

    @Test fun aPortAnswerAfterStartingWithTheLocalDebuggingIsIgnored() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true }
        val reply = CompletableDeferred<Boolean>().also { f.portReplies += it }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.automatic(); runCurrent()
        val chosen = f.controller.state.value
        assertEquals(SetupScreen.AUTHORIZE, chosen.screen)
        reply.complete(true); runCurrent()
        assertEquals(chosen, f.controller.state.value)
    }

    @Test fun aPortAnswerAfterLeavingTheDebugGuideIsIgnored() = runTest {
        val f = Fixture(backgroundScope)
        val reply = CompletableDeferred<Boolean>().also { f.portReplies += it }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.debug = true
        f.controller.onResume(); runCurrent()
        assertTrue(f.controller.back()); runCurrent()
        val left = f.controller.state.value
        assertEquals(SetupScreen.CHOICE, left.screen)
        reply.complete(true); runCurrent()
        assertEquals(left, f.controller.state.value)
    }

    @Test fun tsuyuAloneIsSetUpWithoutConfiguringTheHomeScreen() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; release = null }
        runCurrent()
        val s = { f.controller.state.value }
        f.controller.setUpTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_INSTALL, s().screen)
        assertNull(s().counter)
        f.controller.installTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_START, s().screen)
        f.probe = f.probe.copy(binder = true, apiVersion = 13)
        f.controller.onResume(); runCurrent()
        assertEquals(SetupScreen.TSUYU_AUTHORIZE, s().screen)
        assertTrue(s().settingUpTsuyu)
        f.controller.authorizeTsuyu(); runCurrent()
        assertTrue(s().tsuyuSettled)
        assertFalse(s().busy)
        assertTrue(f.calls.none { it == "connect" || it == "home" })
        f.controller.openPanel(); runCurrent()
        assertFalse(s().tsuyuOnly)
        assertEquals(SetupScreen.PANEL, s().screen)
    }

    @Test fun leavingTheSetupOfTsuyuAloneDoesNotOpenThePanel() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; probe = TsuyuProbe(installed = true) }
        runCurrent()
        f.controller.setUpTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_START, f.controller.state.value.screen)
        assertFalse(f.controller.back())
        f.probe = active
        f.controller.onResume(); runCurrent()
        assertTrue(f.controller.state.value.tsuyuSettled)
        assertTrue(f.calls.none { it == "connect" })
    }

    @Test fun aTvWithoutTheNetworkPortEndsTheSetupOfTsuyuAlone() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; port = false }
        runCurrent()
        f.controller.setUpTsuyu(); runCurrent()
        assertEquals(TsuyuState.UNAVAILABLE_TV, f.controller.state.value.tsuyuState)
        assertTrue(f.controller.state.value.tsuyuSettled)
        assertFalse(f.controller.state.value.settingUpTsuyu)
    }

    @Test fun aPortAnswerDuringARestorationIsIgnored() = runTest {
        for (reachable in listOf(true, false)) {
            val f = Fixture(backgroundScope).apply { debug = true; adbAuthorized = true }
            val reply = CompletableDeferred<Boolean>().also { f.portReplies += it }
            val connection = CompletableDeferred<AdbAccessState>().also { f.connection = it }
            runCurrent()
            f.controller.openPanel(); runCurrent()
            f.controller.tsuyuLine(); runCurrent()
            f.controller.requestRestore(); runCurrent()
            val restoring = f.controller.state.value
            assertEquals(SetupScreen.PANEL, restoring.screen)
            assertTrue(restoring.busy)
            reply.complete(reachable); runCurrent()
            assertEquals(restoring, f.controller.state.value)
            connection.complete(AdbAccessState.READY); runCurrent()
            assertEquals(SetupScreen.RESTORE, f.controller.state.value.screen)
        }
    }

    @Test fun aPortAnswerAfterAnInterruptedRestorationIsIgnored() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; adbAuthorized = true; connection = CompletableDeferred(AdbAccessState.UNREACHABLE) }
        val reply = CompletableDeferred<Boolean>().also { f.portReplies += it }
        runCurrent()
        f.controller.openPanel(); runCurrent()
        f.controller.tsuyuLine(); runCurrent()
        f.controller.requestRestore(); runCurrent()
        val interrupted = f.controller.state.value
        assertEquals(SetupScreen.PANEL, interrupted.screen)
        assertFalse(interrupted.busy)
        reply.complete(true); runCurrent()
        assertEquals(interrupted, f.controller.state.value)
    }

    @Test fun anInstallationThatCannotBeRecordedStillLeadsToTheNextStep() = runTest {
        val failures = mutableListOf<Throwable>()
        val context = backgroundScope.coroutineContext
        val scope = CoroutineScope(context + SupervisorJob(context[Job]) + CoroutineExceptionHandler { _, failure -> failures += failure })
        val f = Fixture(scope).apply { debug = true; recordFailure = IOException("No space left on device") }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.installTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_START, f.controller.state.value.screen)
        assertNull(f.controller.state.value.tsuyuInstall)
        assertFalse(SetupStep.TSUYU in f.controller.state.value.modifications)
        assertTrue(failures.single() is IOException)
        f.probe = f.probe.copy(binder = true, apiVersion = 13)
        f.controller.onResume(); runCurrent()
        assertEquals(SetupScreen.TSUYU_AUTHORIZE, f.controller.state.value.screen)
    }

    @Test fun aNewStartKeepsTheInstallationInProgress() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; installGate = CompletableDeferred() }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.installTsuyu(); runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        assertEquals(TsuyuInstallStep.Downloading(42), f.controller.state.value.tsuyuInstall)
        f.installGate!!.complete(Unit); runCurrent()
        assertNull(f.controller.state.value.tsuyuInstall)
        assertEquals(SetupScreen.TSUYU_START, f.controller.state.value.screen)
    }

    @Test fun skippingTsuyuRecomputesTheCounter() = runTest {
        val f = Fixture(backgroundScope)
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.debug = true
        f.controller.onResume(); runCurrent()
        f.controller.withoutTsuyu(); runCurrent()
        assertEquals(SetupScreen.AUTHORIZE, f.controller.state.value.screen)
        assertEquals(2 to 3, f.controller.state.value.counter)
        assertEquals(SetupRoute.ADB, f.controller.state.value.route)
    }

    @Test fun aRunningTsuyuIsAuthorizedWithoutTheDebugGuide() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active.copy(authorized = false) }
        val s = { f.controller.state.value }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_AUTHORIZE, s().screen)
        assertEquals(1 to 2, s().counter)
        f.controller.authorizeTsuyu(); runCurrent()
        assertEquals(SetupScreen.PROGRESS, s().screen)
        assertEquals(2 to 2, s().counter)
        assertFalse("port" in f.calls)
    }

    @Test fun goingOnWithoutARunningTsuyuStartsWithTheDebugGuide() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active.copy(authorized = false); permission = TsuyuPermission.NO_MORE_REQUESTS }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.authorizeTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_AUTHORIZE, f.controller.state.value.screen)
        f.controller.withoutTsuyu(); runCurrent()
        assertEquals(SetupScreen.DEBUG, f.controller.state.value.screen)
        assertEquals(1 to 3, f.controller.state.value.counter)
    }

    @Test fun installFailureKeepsTheScreenWithItsCause() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; installResult = Result.failure(TsuyuInstallException(TsuyuInstallError.INVALID)) }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.installTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_INSTALL, f.controller.state.value.screen)
        assertEquals(TsuyuInstallError.INVALID, f.controller.state.value.tsuyuError)
        assertNull(f.controller.state.value.tsuyuInstall)
        assertFalse(SetupStep.TSUYU in f.memory.modifications)
    }

    @Test fun allowingTheSourceDuringTheAttemptRetriesOnReturn() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; sourceAllowed = false; installResult = Result.failure(TsuyuInstallException(TsuyuInstallError.REFUSED)) }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.installTsuyu()
        f.sourceAllowed = true
        runCurrent()
        assertNull(f.controller.state.value.tsuyuError)
        assertEquals(TsuyuInstallStep.Installing, f.controller.state.value.tsuyuInstall)
        f.installResult = Result.success(Unit)
        f.controller.onResume(); runCurrent()
        assertEquals(2, f.calls.count { it == "install" })
        assertEquals(SetupScreen.TSUYU_START, f.controller.state.value.screen)
    }

    @Test fun refusalWithTheSourceAlreadyAllowedShowsTheError() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; installResult = Result.failure(TsuyuInstallException(TsuyuInstallError.REFUSED)) }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.installTsuyu(); runCurrent()
        f.controller.onResume(); runCurrent()
        assertEquals(TsuyuInstallError.REFUSED, f.controller.state.value.tsuyuError)
        assertEquals(1, f.calls.count { it == "install" })
    }

    @Test fun backDuringDownloadCancelsWithoutLeavingTheScreen() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; installGate = CompletableDeferred() }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.controller.installTsuyu(); runCurrent()
        assertEquals(TsuyuInstallStep.Downloading(42), f.controller.state.value.tsuyuInstall)
        assertTrue(f.controller.back())
        runCurrent()
        assertEquals(SetupScreen.TSUYU_INSTALL, f.controller.state.value.screen)
        assertNull(f.controller.state.value.tsuyuInstall)
    }

    @Test fun refusalAndNoMoreRequests() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; probe = TsuyuProbe(installed = true, binder = true, apiVersion = 13); permission = TsuyuPermission.DENIED }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_AUTHORIZE, f.controller.state.value.screen)
        f.controller.authorizeTsuyu(); runCurrent()
        assertEquals(TsuyuRefusal.REFUSED, f.controller.state.value.tsuyuRefusal)
        f.permission = TsuyuPermission.NO_MORE_REQUESTS
        f.controller.authorizeTsuyu(); runCurrent()
        assertEquals(TsuyuRefusal.NO_MORE_REQUESTS, f.controller.state.value.tsuyuRefusal)
        assertFalse("connect" in f.calls)
    }

    @Test fun activeTsuyuConfiguresWithoutDebugScreens() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent(); advanceTimeBy(5_000); runCurrent()
        assertEquals(listOf(SetupPhase.SETTINGS), f.controller.state.value.plan)
        assertTrue("connect" in f.calls)
        assertFalse("port" in f.calls)
    }

    @Test fun moreScreenFocusesKeep() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent(); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.MORE, f.controller.state.value.screen)
        assertTrue(f.controller.back()); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.FALLBACK, f.controller.state.value.screen)
        assertFalse(f.calls.any { it.startsWith("disable") })
    }

    @Test fun replaceFromPanelReturnsToThePanel() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        runCurrent()
        f.controller.openPanel(); runCurrent()
        f.controller.requestReplace(); runCurrent()
        assertEquals(SetupScreen.DISABLE, f.controller.state.value.screen)
        assertNull(f.controller.state.value.counter)
        f.controller.disable(); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.PANEL, f.controller.state.value.screen)
        assertEquals("launcher-panel-restore", f.controller.state.value.focusTarget)
        assertEquals(StockHomePackages.map { "disable:$it" }, f.calls.filter { it.startsWith("disable") })
    }

    @Test fun failedReplaceRollsBackAndShowsItsError() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active; failDisable = StockHomePackages.last() }
        runCurrent()
        f.controller.openPanel(); runCurrent()
        f.controller.requestReplace(); runCurrent()
        f.controller.disable(); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.FAILED, f.controller.state.value.screen)
        assertTrue(f.controller.state.value.replacing)
        assertEquals(listOf("restore:${StockHomePackages.first()}"), f.calls.filter { it.startsWith("restore") })
        assertFalse("accessibility" in f.calls)
    }

    @Test fun restoreThroughTsuyuSkipsTheDebugScreens() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active; snapshot = snapshot.copy(stock = StockHomePackages.associateWith { StockHomeState.DISABLED_USER }) }
        runCurrent()
        f.controller.openPanel(); runCurrent()
        f.controller.requestRestore(); runCurrent()
        assertEquals(SetupScreen.RESTORE, f.controller.state.value.screen)
        assertTrue("connect" in f.calls)
    }

    @Test fun cancelReplaceReturnsFocusToTheAction() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        runCurrent()
        f.controller.openPanel(); runCurrent()
        f.controller.requestReplace(); runCurrent()
        assertTrue(f.controller.back())
        assertEquals(SetupScreen.PANEL, f.controller.state.value.screen)
        assertEquals("launcher-panel-replace", f.controller.state.value.focusTarget)
    }

    @Test fun repairRunsOncePerBootOnlyForSettingsMadeBySygix() = runTest {
        val f = Fixture(backgroundScope).apply {
            probe = active
            snapshot = snapshot.copy(accessibilityEnabled = true)
            memory = DefaultLauncherMemory(modifications = setOf(SetupStep.REPAIR, SetupStep.VENDOR_BOOT, SetupStep.ACCESSIBILITY))
        }
        runCurrent()
        f.controller.repair(RepairSymptoms(homeKeyBlocked = true, bootMissed = false)); advanceTimeBy(5_000); runCurrent()
        assertEquals(listOf("connect", "vendor", "rebind"), f.calls)
        assertEquals(RepairRecord(SetupStep.ACCESSIBILITY, 42L), f.memory.lastRepair)
        f.calls.clear()
        f.controller.repair(RepairSymptoms(homeKeyBlocked = true, bootMissed = true)); advanceTimeBy(5_000); runCurrent()
        assertTrue(f.calls.isEmpty())
        f.boot = 5
        f.controller.repair(RepairSymptoms(homeKeyBlocked = true, bootMissed = false)); advanceTimeBy(5_000); runCurrent()
        assertEquals(listOf("connect", "vendor", "rebind"), f.calls)
    }

    @Test fun repairNeverTouchesAServiceTheUserDisabled() = runTest {
        val f = Fixture(backgroundScope).apply {
            probe = active
            snapshot = snapshot.copy(accessibilityEnabled = false)
            memory = DefaultLauncherMemory(modifications = setOf(SetupStep.REPAIR, SetupStep.ACCESSIBILITY))
        }
        runCurrent()
        f.controller.repair(RepairSymptoms(homeKeyBlocked = true, bootMissed = false)); advanceTimeBy(5_000); runCurrent()
        assertTrue(f.calls.isEmpty())
    }

    @Test fun repairNeedsActiveTsuyuAndATsuyuConfiguration() = runTest {
        val f = Fixture(backgroundScope).apply {
            probe = active.copy(authorized = false)
            snapshot = snapshot.copy(accessibilityEnabled = true)
            memory = DefaultLauncherMemory(modifications = setOf(SetupStep.REPAIR, SetupStep.ACCESSIBILITY))
        }
        runCurrent()
        f.controller.onResume(); runCurrent()
        f.controller.repair(RepairSymptoms(homeKeyBlocked = true, bootMissed = false)); advanceTimeBy(5_000); runCurrent()
        assertTrue(f.calls.isEmpty())
        f.probe = active
        f.memory = f.memory.copy(modifications = setOf(SetupStep.ACCESSIBILITY))
        f.controller.onResume(); runCurrent()
        f.controller.repair(RepairSymptoms(homeKeyBlocked = true, bootMissed = false)); advanceTimeBy(5_000); runCurrent()
        assertTrue(f.calls.isEmpty())
    }

    private fun usedService(scope: CoroutineScope, configure: Fixture.() -> Unit = {}) = Fixture(scope).apply {
        probe = active
        snapshot = snapshot.copy(accessibilityEnabled = true)
        configure()
    }

    private fun Fixture.serviceOff() { snapshot = snapshot.copy(accessibilityEnabled = false, accessibilityConnected = false) }

    private fun Fixture.updateFromAFile() { installation++; restricted = true; serviceOff() }

    private fun Fixture.comeBack() {
        controller.onResume()
        controller.repair(RepairSymptoms(homeKeyBlocked = false, bootMissed = false, serviceMissing = !snapshot.accessibilityEnabled))
    }

    @Test fun aServiceRemovedByAnUpdateIsPutBackAndAPresentOneCostsNothing() = runTest {
        val f = usedService(backgroundScope)
        runCurrent()
        f.installation++
        repeat(2) { f.comeBack(); runCurrent() }
        assertTrue(f.calls.isEmpty())
        f.updateFromAFile()
        repeat(3) { f.comeBack(); runCurrent() }
        assertEquals(listOf("connect", "restricted?", "accessibility"), f.calls)
        assertTrue(f.snapshot.accessibilityEnabled)
        assertEquals(RepairRecord(SetupStep.ACCESSIBILITY, 42L), f.controller.state.value.lastRepair)
        assertTrue(f.memory.modifications.isEmpty())
        f.updateFromAFile()
        f.comeBack(); runCurrent()
        assertTrue(f.snapshot.accessibilityEnabled)
    }

    @Test fun aServiceTheUserTurnedOffStaysOffAfterLaterUpdates() = runTest {
        for (tsuyu in listOf(active, active.copy(binder = false), TsuyuProbe())) for (blocked in listOf(true, false)) {
            val f = usedService(backgroundScope) { probe = tsuyu; restricted = blocked }
            runCurrent()
            f.serviceOff()
            f.comeBack(); runCurrent()
            assertTrue(f.calls.isEmpty())
            assertNull(f.memory.serviceSeen)
            f.probe = active
            repeat(2) {
                f.updateFromAFile()
                f.boot = f.boot!! + 1
                f.comeBack(); runCurrent()
            }
            assertFalse(f.snapshot.accessibilityEnabled)
            assertFalse("accessibility" in f.calls)
        }
    }

    @Test fun aServiceTurnedOffOnceItWasPutBackStaysOff() = runTest {
        val f = usedService(backgroundScope)
        runCurrent()
        f.updateFromAFile()
        f.comeBack(); runCurrent()
        f.serviceOff()
        f.comeBack(); runCurrent()
        f.updateFromAFile()
        f.comeBack(); runCurrent()
        assertEquals(1, f.calls.count { it == "accessibility" })
        assertFalse(f.snapshot.accessibilityEnabled)
    }

    @Test fun aServiceTurnedOffAfterAnotherKindOfUpdateStaysOff() = runTest {
        val f = usedService(backgroundScope)
        runCurrent()
        f.installation++
        f.serviceOff()
        f.comeBack(); runCurrent()
        assertEquals(listOf("connect", "restricted?"), f.calls)
        assertNull(f.memory.serviceSeen)
        f.updateFromAFile()
        f.comeBack(); runCurrent()
        assertEquals(2, f.calls.size)
    }

    @Test fun aServiceRemovedByAnUpdateWaitsForTsuyu() = runTest {
        for (tsuyu in listOf(TsuyuProbe(), active.copy(binder = false), active.copy(authorized = false))) {
            val f = usedService(backgroundScope)
            runCurrent()
            f.probe = tsuyu
            f.updateFromAFile()
            repeat(2) { f.comeBack(); runCurrent() }
            assertTrue(f.calls.isEmpty())
            f.probe = active
            f.comeBack(); runCurrent()
            assertTrue(f.snapshot.accessibilityEnabled)
        }
    }

    @Test fun aServiceThatCannotBePutBackIsTriedOncePerStartAndInstallation() = runTest {
        val f = usedService(backgroundScope) { serviceFailure = true }
        runCurrent()
        f.updateFromAFile()
        val tries = {
            repeat(3) { f.comeBack(); runCurrent() }
            f.calls.count { it == "accessibility" } to f.calls.count { it == "connect" }
        }
        assertEquals(1 to 1, tries())
        f.boot = 5
        assertEquals(2 to 2, tries())
        f.updateFromAFile()
        assertEquals(3 to 3, tries())
        assertNull(f.memory.lastRepair)
        assertFalse(f.controller.state.value.busy)
    }

    @Test fun onlyAServiceSeenOnIsPutBack() = runTest {
        val kept = setOf(SetupStep.ACCESSIBILITY, SetupStep.SERVICE_REPAIR)
        listOf(
            DefaultLauncherMemory() to false,
            DefaultLauncherMemory(modifications = setOf(SetupStep.REPAIR, SetupStep.ACCESSIBILITY)) to false,
            DefaultLauncherMemory(modifications = kept, serviceActivated = false) to false,
            DefaultLauncherMemory(modifications = kept, serviceActivated = true) to true,
        ).forEach { (known, back) ->
            val f = Fixture(backgroundScope).apply { probe = active; memory = known; updateFromAFile() }
            runCurrent()
            f.comeBack(); runCurrent()
            assertEquals("$known", back, f.snapshot.accessibilityEnabled)
            assertEquals(back, f.calls.isNotEmpty())
        }
    }

    @Test fun aRestoredBackupNeverTurnsTheServiceOn() = runTest {
        val replaced = DefaultLauncherMemory(modifications = setOf(SetupStep.ACCESSIBILITY, SetupStep.SERVICE_REPAIR), serviceActivated = true)
        for (restored in listOf(DefaultLauncherMemory(serviceSeen = 3L), replaced.copy(serviceSeen = 3L), replaced)) {
            val f = Fixture(backgroundScope).apply { probe = active; restricted = true; memory = restored; firstInstallation = 5L; installation = 5L }
            runCurrent()
            f.comeBack(); runCurrent()
            f.updateFromAFile()
            f.comeBack(); runCurrent()
            assertFalse("$restored", f.snapshot.accessibilityEnabled)
            assertTrue("$restored", f.calls.isEmpty())
        }
    }

    @Test fun aServicePutBackStillLeavesWithTheRestoredHome() = runTest {
        val f = disabledHome(backgroundScope)
        runCurrent()
        f.updateFromAFile()
        f.comeBack(); runCurrent()
        assertTrue(f.snapshot.accessibilityEnabled)
        f.controller.restore(); advanceTimeBy(5_000); runCurrent()
        assertFalse(f.snapshot.accessibilityEnabled)
        f.updateFromAFile()
        f.comeBack(); runCurrent()
        assertFalse(f.snapshot.accessibilityEnabled)
    }

    @Test fun aServiceActivatedWithoutComingBackIsKnown() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        runCurrent()
        assertTrue(f.controller.activateService())
        f.updateFromAFile()
        f.comeBack(); runCurrent()
        assertTrue(f.snapshot.accessibilityEnabled)
    }

    @Test fun comingBackToSygixOsPutsTheServiceBack() = runTest(main.dispatcher) {
        for (missing in listOf(SystemControlState.INACTIVE, SystemControlState.UNAVAILABLE)) {
            val f = usedService(backgroundScope)
            val gateway = FakeLauncherGateway(accessibility = SystemControlState.ACTIVE)
            val model = main.track(LauncherSystemViewModel(FakeLauncherStore(), gateway, f.controller))
            model.onResume(); runCurrent()
            assertTrue(f.calls.isEmpty())
            f.updateFromAFile()
            gateway.accessibility = missing
            model.onResume(); runCurrent()
            assertTrue(f.snapshot.accessibilityEnabled)
        }
    }

    private fun disabledHome(scope: CoroutineScope, configure: Fixture.() -> Unit = {}) = Fixture(scope).apply {
        probe = active
        snapshot = snapshot.copy(stock = StockHomePackages.associateWith { StockHomeState.DISABLED_USER }, effective = true)
        configure()
    }

    @Test fun disablingTheStockHomeActivatesTheServiceAndRecordsIt() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        runCurrent()
        f.controller.disable(); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.DONE, f.controller.state.value.screen)
        assertEquals(listOf("connect") + StockHomePackages.map { "disable:$it" } + "accessibility", f.calls)
        assertEquals(setOf(SetupStep.STOCK, SetupStep.ACCESSIBILITY, SetupStep.SERVICE_REPAIR), f.memory.modifications)
        assertEquals(f.memory.modifications, f.controller.state.value.modifications)
        assertEquals(true, f.memory.serviceActivated)
    }

    @Test fun aFailedServiceActivationLeavesTheDisabledHomeASuccess() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active; serviceFailure = true }
        runCurrent()
        f.controller.openPanel(); runCurrent()
        f.controller.requestReplace(); runCurrent()
        f.controller.disable(); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.PANEL, f.controller.state.value.screen)
        assertFalse(f.controller.state.value.error)
        assertEquals(setOf(SetupStep.STOCK), f.memory.modifications)
        f.calls.clear()
        f.serviceFailure = false
        f.controller.onResume(); runCurrent()
        assertTrue(f.calls.isEmpty())
    }

    @Test fun withoutTsuyuTheServiceIsLeftAlone() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; adbAuthorized = true }
        runCurrent()
        f.controller.disable(); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.DONE, f.controller.state.value.screen)
        assertFalse(f.controller.activateService())
        assertFalse("accessibility" in f.calls)
        assertNull(f.memory.serviceActivated)
        f.probe = active
        f.controller.onResume(); runCurrent()
        assertTrue(f.snapshot.accessibilityEnabled)
    }

    @Test fun anAlreadyDisabledHomeActivatesTheServiceOnlyOnce() = runTest {
        val f = disabledHome(backgroundScope)
        f.controller.onResume(); runCurrent()
        assertEquals(listOf("connect", "accessibility"), f.calls)
        assertEquals(SetupScreen.CHOICE, f.controller.state.value.screen)
        assertEquals(setOf(SetupStep.ACCESSIBILITY, SetupStep.SERVICE_REPAIR), f.controller.state.value.modifications)
        f.snapshot = f.snapshot.copy(accessibilityEnabled = false, accessibilityConnected = false)
        f.controller.onResume(); runCurrent()
        assertEquals(2, f.calls.size)
        assertFalse(f.snapshot.accessibilityEnabled)
    }

    @Test fun aServiceTheUserHadIsNeverActivatedAgain() = runTest {
        val f = disabledHome(backgroundScope) { snapshot = snapshot.copy(accessibilityEnabled = true) }
        runCurrent()
        f.snapshot = f.snapshot.copy(accessibilityEnabled = false)
        f.controller.onResume(); runCurrent()
        assertTrue(f.calls.isEmpty())
    }

    @Test fun anActiveStockHomeNeverActivatesTheService() = runTest {
        val f = Fixture(backgroundScope).apply {
            probe = active
            snapshot = snapshot.copy(stock = snapshot.stock + (StockHomePackages.first() to StockHomeState.DISABLED_USER), effective = true)
        }
        runCurrent()
        f.controller.onResume(); runCurrent()
        assertTrue(f.calls.isEmpty())
        assertNull(f.memory.serviceActivated)
    }

    @Test fun restoringTheStockHomeRemovesOnlyAServiceItNeeded() = runTest {
        fun service(activated: Boolean?, choices: Boolean = false, failure: Boolean = false) = disabledHome(backgroundScope) {
            snapshot = snapshot.copy(accessibilityEnabled = true, accessibilityConnected = true)
            memory = DefaultLauncherMemory(modifications = setOf(SetupStep.STOCK, SetupStep.ACCESSIBILITY, SetupStep.REPAIR, SetupStep.SERVICE_REPAIR), serviceActivated = activated)
            buttonsNeedService = choices
            serviceFailure = failure
        }
        val removed = service(activated = true)
        val kept = listOf(service(activated = false), service(activated = true, choices = true))
        val failed = service(activated = true, failure = true)
        runCurrent()
        (kept + removed + failed).forEach { f ->
            f.controller.restore(); advanceTimeBy(5_000); runCurrent()
            assertEquals(SetupScreen.PANEL, f.controller.state.value.screen)
            assertFalse(f.controller.state.value.error)
        }
        assertFalse(removed.snapshot.accessibilityEnabled)
        assertEquals(setOf(SetupStep.STOCK, SetupStep.REPAIR), removed.memory.modifications)
        assertEquals(removed.memory.modifications, removed.controller.state.value.modifications)
        assertEquals(false, removed.memory.serviceActivated)
        kept.forEach { assertFalse("remove" in it.calls) }
        assertTrue(failed.snapshot.accessibilityEnabled)
        assertTrue(SetupStep.ACCESSIBILITY in failed.memory.modifications)
    }

    @Test fun aServiceTheUserAsksForStaysAfterARestore() = runTest {
        val f = disabledHome(backgroundScope) { memory = DefaultLauncherMemory(serviceActivated = false) }
        runCurrent()
        f.memory = f.memory.copy(serviceActivated = true)
        assertTrue(f.controller.activateService())
        assertEquals(DefaultLauncherMemory(modifications = setOf(SetupStep.ACCESSIBILITY, SetupStep.SERVICE_REPAIR), serviceActivated = false, serviceSeen = 1L), f.memory)
        assertTrue(f.controller.activateService())
        assertEquals(1, f.calls.count { it == "accessibility" })
        f.controller.restore(); advanceTimeBy(5_000); runCurrent()
        assertTrue(f.snapshot.accessibilityEnabled)
    }

    @Test fun aServiceTheUserPutBackStaysAfterARestore() = runTest {
        val f = disabledHome(backgroundScope)
        runCurrent()
        assertEquals(true, f.memory.serviceActivated)
        f.snapshot = f.snapshot.copy(accessibilityEnabled = false)
        f.controller.onResume(); runCurrent()
        f.snapshot = f.snapshot.copy(accessibilityEnabled = true)
        f.controller.onResume(); runCurrent()
        f.controller.restore(); advanceTimeBy(5_000); runCurrent()
        assertEquals(SetupScreen.PANEL, f.controller.state.value.screen)
        assertTrue(f.snapshot.accessibilityEnabled)
    }

    @Test fun aServiceMissingOnlyWhileItIsLinkedAgainIsStillRemovedByARestore() = runTest {
        val f = disabledHome(backgroundScope)
        runCurrent()
        f.reads += f.snapshot.copy(accessibilityEnabled = false)
        f.controller.onResume(); runCurrent()
        assertTrue(f.reads.isEmpty())
        assertEquals(true, f.memory.serviceActivated)
        f.controller.restore(); advanceTimeBy(5_000); runCurrent()
        assertFalse(f.snapshot.accessibilityEnabled)
    }

    @Test fun aServiceRemovedBeforeTheUpdateIsNotActivated() = runTest {
        val f = disabledHome(backgroundScope) { memory = DefaultLauncherMemory(modifications = setOf(SetupStep.STOCK, SetupStep.ACCESSIBILITY)) }
        runCurrent()
        assertTrue(f.calls.isEmpty())
        assertEquals(false, f.memory.serviceActivated)
    }

    @Test fun anotherChosenHomeKeepsTheHomeButton() = runTest {
        val f = disabledHome(backgroundScope) { snapshot = snapshot.copy(effective = false) }
        runCurrent()
        f.reads += f.snapshot.copy(effective = true)
        f.controller.onResume(); runCurrent()
        assertTrue(f.reads.isEmpty())
        assertTrue(f.calls.isEmpty())
        assertNull(f.memory.serviceActivated)
        f.snapshot = f.snapshot.copy(effective = true)
        f.controller.onResume(); runCurrent()
        assertTrue(f.snapshot.accessibilityEnabled)
    }

    @Test fun anActiveTsuyuIsUsedWithoutTheDebuggingPort() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active; state.value = AdbAccessState.UNREACHABLE }
        f.controller.onResume(); runCurrent()
        assertEquals(TsuyuState.ACTIVE, f.controller.state.value.tsuyuState)
        assertTrue(f.controller.activateService())
        assertTrue(f.snapshot.accessibilityEnabled)
    }

    @Test fun tsuyuStoppedDuringTheActivationLeadsToItsGuide() = runTest {
        for (answer in listOf(AdbAccessState.LOST, AdbAccessState.UNREACHABLE)) {
            val f = Fixture(backgroundScope).apply { debug = true; probe = active; connection = CompletableDeferred(answer) }
            runCurrent()
            assertFalse(f.controller.activateService())
            f.probe = TsuyuProbe(installed = true)
            assertFalse(f.controller.activateService())
            assertEquals(TsuyuState.STOPPED, f.controller.state.value.tsuyuState)
            f.controller.setUpTsuyu(); runCurrent()
            assertEquals(SetupScreen.TSUYU_START, f.controller.state.value.screen)
            assertTrue(f.controller.state.value.settingUpTsuyu)
            assertEquals(0, f.opened)
        }
    }

    @Test fun tsuyuStoppedDuringTheConfigurationDoesNotBlameTheTv() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; probe = active; connection = CompletableDeferred() }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        f.probe = TsuyuProbe(installed = true)
        f.connection!!.complete(AdbAccessState.LOST); runCurrent()
        val state = f.controller.state.value
        assertEquals(SetupScreen.CHOICE, state.screen)
        assertEquals(TsuyuState.STOPPED, state.tsuyuState)
        assertEquals(AutomaticHomeState.TODO, state.automatic)
        assertFalse(state.busy)
        assertFalse(state.error)
    }

    @Test fun anActiveTsuyuThatDoesNotAnswerIsReported() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        val s = { f.controller.state.value }
        runCurrent()
        val openings = listOf(f.controller::openChoice to SetupScreen.CHOICE, f.controller::openPanel to SetupScreen.PANEL)
        for ((open, screen) in openings) {
            open(); runCurrent()
            assertFalse(s().error)
            f.connection = CompletableDeferred(AdbAccessState.LOST)
            f.controller.automaticWithTsuyu(); runCurrent()
            assertEquals(screen, s().screen)
            assertEquals(TsuyuState.ACTIVE, s().tsuyuState)
            assertTrue(s().error)
            assertFalse(s().busy)
            f.connection = CompletableDeferred()
            f.controller.automaticWithTsuyu(); runCurrent()
            assertFalse(s().error)
            f.connection!!.complete(AdbAccessState.LOST); runCurrent()
        }
    }

    @Test fun aConfirmationLeftAfterAnEarlierRefusalReportsNothing() = runTest {
        val confirmations = listOf<Pair<(DefaultLauncherController) -> Unit, SetupScreen>>(
            DefaultLauncherController::requestRestore to SetupScreen.RESTORE,
            DefaultLauncherController::requestReplace to SetupScreen.DISABLE,
        )
        for ((ask, confirmation) in confirmations) {
            val f = Fixture(backgroundScope).apply { debug = true; connection = CompletableDeferred(AdbAccessState.REFUSED) }
            val s = { f.controller.state.value }
            runCurrent()
            f.controller.openPanel(); runCurrent()
            ask(f.controller)
            f.controller.authorize(); runCurrent()
            assertEquals(SetupScreen.AUTHORIZE, s().screen)
            assertTrue(s().error)
            f.connection = CompletableDeferred(AdbAccessState.READY)
            f.controller.authorize(); runCurrent()
            assertEquals(confirmation, s().screen)
            assertTrue(f.controller.back())
            assertEquals(SetupScreen.PANEL, s().screen)
            assertFalse(s().error)
        }
    }

    @Test fun unreadPreferencesAreNotAnInterruptedConfiguration() = runTest {
        val f = Fixture(backgroundScope)
        runCurrent()
        f.memoryFailure = true
        for (open in listOf(f.controller::openChoice, f.controller::openPanel)) {
            open(); runCurrent()
            f.controller.onResume(); runCurrent()
            assertFalse(f.controller.state.value.error)
        }
    }

    @Test fun aPortFoundClosedEarlierDoesNotCloseTheGuideOfAStoppedTsuyu() = runTest {
        val f = Fixture(backgroundScope).apply { debug = true; port = false; probe = TsuyuProbe(installed = true) }
        runCurrent()
        f.controller.automaticWithTsuyu(); runCurrent()
        assertEquals(AutomaticHomeState.UNAVAILABLE, f.controller.state.value.automatic)
        f.controller.setUpTsuyu(); runCurrent()
        assertEquals(SetupScreen.TSUYU_START, f.controller.state.value.screen)
        assertTrue(f.controller.state.value.settingUpTsuyu)
    }

    @Test fun activatingTheServiceOnlyAddsTheRepairOfTheHomeKey() = runTest {
        val f = disabledHome(backgroundScope) { memory = DefaultLauncherMemory(modifications = setOf(SetupStep.STOCK, SetupStep.VENDOR_BOOT)) }
        runCurrent()
        assertEquals(setOf(SetupStep.STOCK, SetupStep.VENDOR_BOOT, SetupStep.ACCESSIBILITY, SetupStep.SERVICE_REPAIR), f.memory.modifications)
        f.calls.clear()
        f.controller.repair(RepairSymptoms(homeKeyBlocked = true, bootMissed = true)); advanceTimeBy(5_000); runCurrent()
        assertEquals(listOf("connect", "rebind"), f.calls)
    }

    @Test fun aBlockedServiceIsLinkedAgainAndAFailureIsReported() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active; snapshot = snapshot.copy(accessibilityEnabled = true) }
        runCurrent()
        assertTrue(f.controller.activateService())
        assertEquals(listOf("connect", "rebind"), f.calls)
        assertTrue(f.memory.modifications.isEmpty())
        f.snapshot = f.snapshot.copy(accessibilityEnabled = false, accessibilityConnected = false)
        f.serviceFailure = true
        assertFalse(f.controller.activateService())
        assertTrue(f.memory.modifications.isEmpty())
        assertFalse(f.controller.state.value.error)
        assertFalse(f.controller.state.value.busy)
    }

    @Test fun aServiceThatNeverConnectsIsAFailureAndItsWaitHoldsNothing() = runTest {
        for ((listed, write) in listOf(false to "accessibility", true to "rebind")) {
            val f = Fixture(backgroundScope).apply { probe = active; connects = false; snapshot = snapshot.copy(accessibilityEnabled = listed) }
            runCurrent()
            val activation = backgroundScope.async { f.controller.activateService() }
            runCurrent()
            assertEquals(listOf("connect", write), f.calls)
            assertTrue(activation.isActive)
            assertEquals(AdbAccessState.LOST, f.state.value)
            f.controller.requestRestore(); runCurrent()
            assertEquals(SetupScreen.RESTORE, f.controller.state.value.screen)
            assertTrue(activation.isActive)
            assertFalse(write, activation.await())
        }
    }

    @Test fun aServiceThatConnectsLateIsActivated() = runTest {
        for (listed in listOf(false, true)) {
            val f = Fixture(backgroundScope).apply { probe = active; connects = false; snapshot = snapshot.copy(accessibilityEnabled = listed) }
            runCurrent()
            backgroundScope.launch { delay(150); f.snapshot = f.snapshot.copy(accessibilityConnected = true) }
            assertTrue(f.controller.activateService())
        }
    }

    @Test fun theServiceWaitsForTheSequenceInProgress() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active; connection = CompletableDeferred() }
        runCurrent()
        f.controller.requestRestore(); runCurrent()
        val activation = backgroundScope.async { f.controller.activateService() }
        runCurrent()
        assertEquals(listOf("connect"), f.calls)
        f.connection!!.complete(AdbAccessState.READY); runCurrent()
        assertTrue(activation.await())
        assertEquals(listOf("connect", "connect", "accessibility"), f.calls)
    }

    @Test fun activeTsuyuUnblocksTheManualActivationAndNothingElse() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active }
        runCurrent()
        f.controller.prepareManualService()
        assertEquals(0L, currentTime)
        assertEquals(listOf("connect", "unblock"), f.calls)
        assertEquals(DefaultLauncherMemory(), f.memory)
    }

    @Test fun theManualActivationIsNotPreparedWithoutTsuyuOrWhenAlreadyDone() = runTest {
        val without = Fixture(backgroundScope).apply { probe = active.copy(authorized = false); debug = true; adbAuthorized = true }
        val done = Fixture(backgroundScope).apply { probe = active; snapshot = snapshot.copy(accessibilityEnabled = true) }
        runCurrent()
        for (f in listOf(without, done)) {
            f.connection = CompletableDeferred()
            f.controller.requestRestore(); runCurrent()
            f.controller.prepareManualService()
            assertEquals(0L, currentTime)
            assertEquals(listOf("connect"), f.calls)
        }
    }

    @Test fun theManualActivationNeverWaitsLongForTsuyu() = runTest {
        val f = Fixture(backgroundScope).apply { probe = active; connection = CompletableDeferred() }
        runCurrent()
        f.controller.requestRestore(); runCurrent()
        f.controller.prepareManualService()
        assertEquals(DefaultLauncherController.PREPARATION_MS, currentTime)
        assertEquals(listOf("connect"), f.calls)
        f.connection!!.complete(AdbAccessState.READY); runCurrent()
        assertEquals(listOf("connect", "connect", "unblock"), f.calls)
    }

    @Test fun theManualLineOpensAndroidWhateverTsuyuAnswers() = runTest(main.dispatcher) {
        for (answer in listOf(AdbAccessState.READY, AdbAccessState.UNREACHABLE, null)) {
            val f = Fixture(backgroundScope).apply { probe = active; connection = CompletableDeferred() }
            val gateway = FakeLauncherGateway()
            main.track(LauncherSystemViewModel(FakeLauncherStore(), gateway, f.controller)).actions.setup(SetupAction.HOME_KEY)
            runCurrent()
            assertTrue(gateway.opened.isEmpty())
            if (answer == null) advanceTimeBy(DefaultLauncherController.PREPARATION_MS) else f.connection!!.complete(answer)
            runCurrent()
            assertEquals(answer == AdbAccessState.READY, "unblock" in f.calls)
            assertEquals(listOf("accessibility"), gateway.opened)
        }
    }

    @Test fun settingsMadeBySygixDoNotCountAsPermissionsGivenByTheUser() {
        val blocked = LauncherSystemState(accessibility = SystemControlState.BLOCKED)
        val connected = LauncherSystemState(accessibility = SystemControlState.ACTIVE)
        val home = DefaultLauncherState(snapshot = HomeScreenSnapshot(effective = true))
        val service = home.copy(modifications = setOf(SetupStep.ACCESSIBILITY))
        listOf(blocked, connected).forEach { assertEquals(ManualHomeState.UNUSED, service.manual(it)) }
        assertEquals(ManualHomeState.BLOCKED, home.manual(blocked))
        assertEquals(ManualHomeState.PARTIAL, home.manual(connected))
        assertEquals(ManualHomeState.BLOCKED, service.copy(snapshot = null).manual(blocked))
        assertEquals(ManualHomeState.PARTIAL, service.manual(connected.copy(bootEnabled = true)))
        assertEquals(ManualHomeState.ACTIVE, service.manual(connected.copy(bootEnabled = true, overlay = SystemControlState.ACTIVE)))
    }

    @Test fun tsuyuStateFollowsThePriorityOrder() {
        val base = DefaultLauncherState(tsuyuRelease = TsuyuRelease("v1", false, "u", 1, "a"))
        assertEquals(TsuyuState.HIDDEN, DefaultLauncherState().tsuyuState)
        assertEquals(TsuyuState.ABSENT, base.tsuyuState)
        val outdated = TsuyuProbe(installed = true, binder = true, apiVersion = 12)
        assertEquals(TsuyuState.OUTDATED, base.copy(tsuyu = outdated).tsuyuState)
        for (closed in listOf(base.copy(portUnreachable = true), base.copy(access = AdbAccessState.UNREACHABLE))) {
            assertEquals(TsuyuState.UNAVAILABLE_TV, closed.tsuyuState)
            assertEquals(TsuyuState.UNAVAILABLE_TV, closed.copy(tsuyu = outdated).tsuyuState)
        }
        for (any in listOf(base, base.copy(portUnreachable = true), base.copy(access = AdbAccessState.UNREACHABLE))) {
            assertEquals(TsuyuState.STOPPED, any.copy(tsuyu = TsuyuProbe(installed = true)).tsuyuState)
            assertEquals(TsuyuState.UNAUTHORIZED, any.copy(tsuyu = TsuyuProbe(installed = true, binder = true, apiVersion = 13)).tsuyuState)
            assertEquals(TsuyuState.ACTIVE, any.copy(tsuyu = active).tsuyuState)
        }
    }

    @Test fun debugButtonOpensAboutUntilOptionsAreShown() = runTest {
        val f = Fixture(backgroundScope)
        runCurrent()
        f.controller.debugSettings()
        f.options = true
        f.controller.onResume(); runCurrent()
        f.controller.debugSettings()
        assertEquals(listOf("open-about", "open-dev"), f.calls.filter { it.startsWith("open") })
    }
}
