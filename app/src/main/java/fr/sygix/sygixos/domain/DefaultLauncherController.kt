/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import fr.sygix.sygixos.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

data class DefaultLauncherMemory(
    val previousHome: String? = null,
    val modifications: Set<SetupStep> = emptySet(),
    val lastRepair: RepairRecord? = null,
    val repairAttempts: Map<SetupStep, RepairAttempt> = emptyMap(),
    val serviceActivated: Boolean? = null,
    val serviceSeen: Long? = null,
) {
    fun serviceSeenIn(installation: Installation): Long? =
        (serviceSeen ?: installation.first.takeIf { serviceActivated == true && SetupStep.SERVICE_REPAIR in modifications })
            ?.takeIf { it >= installation.first }
}

data class Installation(val first: Long = 0, val last: Long = 0)

data class RepairAttempt(val boot: Int, val installation: Long)

interface DefaultLauncherStore {
    suspend fun loadMemory(): DefaultLauncherMemory
    suspend fun rememberPrevious(component: String)
    suspend fun record(step: SetupStep)
    suspend fun markRepairAttempt(step: SetupStep, attempt: RepairAttempt) {}
    suspend fun recordRepair(record: RepairRecord) {}
    suspend fun forget(step: SetupStep) {}
    suspend fun recordServiceActivation(active: Boolean) {}
    suspend fun recordServiceSeen(installation: Long?) {}
}

class TsuyuSupport(
    val link: TsuyuLink,
    val releases: TsuyuReleases,
    val installer: TsuyuInstaller,
    val includePrereleases: suspend () -> Boolean,
    val portReachable: suspend () -> Boolean,
    val usingTsuyu: () -> Boolean,
    val onForegroundReturn: () -> Unit = {},
    val binderWaitMs: Long = 3_000,
    val canInstallPackages: () -> Boolean = { true },
)

data class RepairSymptoms(val homeKeyBlocked: Boolean, val bootMissed: Boolean, val serviceMissing: Boolean = false)

class DefaultLauncherController(
    private val access: AdbAccess,
    private val operations: HomeOperations,
    private val reader: HomeStateReader,
    private val store: DefaultLauncherStore,
    private val scope: CoroutineScope,
    private val enableBoot: suspend () -> Unit,
    private val openDebug: () -> Boolean,
    private val verificationMs: Long = 3_000,
    private val openAbout: () -> Boolean = openDebug,
    private val devOptions: () -> Boolean = { false },
    private val tsuyu: TsuyuSupport? = null,
    private val bootCount: () -> Int? = { null },
    private val installation: () -> Installation = { Installation() },
    private val clock: () -> Long = System::currentTimeMillis,
    private val buttonsNeedService: suspend () -> Boolean = { true },
) {
    private val mutableState = MutableStateFlow(DefaultLauncherState())
    val state: StateFlow<DefaultLauncherState> = mutableState
    private var job: Job? = null
    private var snapshotRequest = 0L
    private var resultPending = false
    private var tsuyuJob: Job? = null
    private var portJob: Job? = null
    private var repairJob: Job? = null
    private var retryInstall = false
    private val privilegedAccess = Mutex()

    init {
        scope.launch { access.state.collect { value -> mutableState.update { it.copy(access = value) } } }
        tsuyu?.let { support -> scope.launch { attempt { support.releases.lastKnown() }.getOrNull()?.let { known -> mutableState.update { it.copy(tsuyuRelease = known) } } } }
        tsuyu?.let { support -> scope.launch { support.link.arrivals.collect { probeTsuyu()?.let { probe -> mutableState.update { it.copy(tsuyu = probe) } } } } }
        onResume()
    }

    fun onResume() {
        val debug = runCatching(access::debugEnabled).getOrDefault(false)
        val options = debug || runCatching(devOptions).getOrDefault(false)
        val probe = probeTsuyu()
        mutableState.update { it.copy(debugEnabled = debug, devOptions = options, tsuyu = probe ?: it.tsuyu) }
        tsuyu?.onForegroundReturn?.invoke()
        val current = state.value
        if (!current.busy && tsuyuJob?.isActive != true) when (current.screen) {
            SetupScreen.DEBUG -> if (debug) {
                mutableState.update { it.copy(error = false) }
                if (current.restoring || current.replacing) show(SetupScreen.AUTHORIZE) else next()
            }
            SetupScreen.TSUYU_START -> awaitTsuyuStart()
            SetupScreen.TSUYU_INSTALL -> if (retryInstall) { retryInstall = false; installTsuyu() }
            else -> Unit
        }
        scope.launch {
            val snapshot = refreshSnapshot().getOrNull()
            try {
                val memory = store.loadMemory()
                mutableState.update { it.copy(modifications = memory.modifications, lastRepair = memory.lastRepair) }
                if (snapshot != null) attempt { followService(memory, snapshot) }
            } catch (_: Exception) {
                mutableState.update { if (it.screen == SetupScreen.PANEL || it.screen == SetupScreen.CHOICE) it else it.copy(error = true) }
            }
        }
    }

    private fun probeTsuyu(): fr.sygix.sygixos.domain.TsuyuProbe? = tsuyu?.let { runCatching(it.link::probe).getOrNull() }

    fun refreshTsuyu() {
        val support = tsuyu ?: return
        scope.launch {
            attempt { support.releases.lastKnown() }.getOrNull()?.let { known -> mutableState.update { it.copy(tsuyuRelease = known) } }
            val include = attempt { support.includePrereleases() }.getOrDefault(false)
            support.releases.refresh(include).onSuccess { fresh -> mutableState.update { it.copy(tsuyuRelease = fresh) } }
            probeTsuyu()?.let { probe -> mutableState.update { it.copy(tsuyu = probe) } }
        }
    }

    private suspend fun refreshSnapshot(): Result<HomeScreenSnapshot> {
        val request = ++snapshotRequest
        return reader.read().also { result ->
            if (request == snapshotRequest) mutableState.update { it.copy(snapshot = result.getOrNull(), readFailed = result.isFailure) }
        }
    }

    fun openPanel() {
        refreshTsuyu()
        if (resultPending) { resultPending = false; return }
        mutableState.update { it.copy(fromPanel = true, tsuyuOnly = false, error = it.error && it.busy) }
        if (!state.value.busy) show(SetupScreen.PANEL)
    }

    fun openChoice() {
        refreshTsuyu()
        mutableState.update { it.copy(fromPanel = false, tsuyuOnly = false, restoring = false, replacing = false, error = it.error && it.busy) }
        if (!state.value.busy) show(SetupScreen.CHOICE)
    }
    fun onPanelClosed() { if (state.value.busy) resultPending = true }
    fun openManual() = show(SetupScreen.MANUAL)
    fun debugSettings() {
        val options = state.value.devOptions || runCatching(devOptions).getOrDefault(false)
        if (!(if (options) openDebug() else openAbout())) mutableState.update { it.copy(error = true) }
    }
    fun details() { mutableState.update { it.copy(detailsReturn = it.screen) }; show(SetupScreen.DETAILS) }
    fun back(): Boolean {
        when (state.value.screen) {
            SetupScreen.DISABLE -> if (state.value.replacing) { mutableState.update { it.copy(replacing = false) }; show(SetupScreen.PANEL, "launcher-panel-replace") } else show(SetupScreen.MORE, "setup-more-disable")
            SetupScreen.RESTORE -> show(SetupScreen.PANEL, "launcher-panel-restore")
            SetupScreen.DETAILS -> show(state.value.detailsReturn, if (state.value.detailsReturn == SetupScreen.DONE) "setup-done-details" else "setup-fallback-details")
            SetupScreen.DEBUG, SetupScreen.AUTHORIZE, SetupScreen.TSUYU_INSTALL, SetupScreen.TSUYU_START, SetupScreen.TSUYU_AUTHORIZE -> {
                if (state.value.screen == SetupScreen.TSUYU_INSTALL && state.value.tsuyuInstall != null) { tsuyuJob?.cancel(); mutableState.update { it.copy(tsuyuInstall = null) }; return true }
                mutableState.update { it.copy(restoring = false, replacing = false, error = false, tsuyuError = null, tsuyuRefusal = TsuyuRefusal.NONE) }
                if (state.value.tsuyuOnly) return false
                show(if (state.value.fromPanel) SetupScreen.PANEL else SetupScreen.CHOICE)
            }
            SetupScreen.MORE -> fallback()
            else -> return false
        }
        return true
    }

    fun automatic() = start(SetupRoute.ADB)

    fun automaticWithTsuyu() = start(SetupRoute.TSUYU)

    private fun start(route: SetupRoute) {
        if (state.value.busy) return
        probeTsuyu()?.let { probe -> mutableState.update { it.copy(tsuyu = probe) } }
        val current = state.value
        val debug = runCatching(access::debugEnabled).getOrDefault(false)
        val plan = buildList {
            if (!debug && (route == SetupRoute.ADB || !current.tsuyuRunning)) add(SetupPhase.DEBUG)
            if (route == SetupRoute.TSUYU) {
                if (!current.tsuyu.installed || current.tsuyuState == TsuyuState.OUTDATED) add(SetupPhase.INSTALL)
                if (!current.tsuyu.binder || current.tsuyuState == TsuyuState.OUTDATED) add(SetupPhase.START)
                if (!current.tsuyu.authorized) add(SetupPhase.AUTHORIZE)
            } else if (!access.previouslyAuthorized()) add(SetupPhase.AUTHORIZE)
            add(SetupPhase.SETTINGS)
        }
        mutableState.update { it.copy(route = route, plan = plan, restoring = false, replacing = false, error = false, tsuyuError = null, tsuyuRefusal = TsuyuRefusal.NONE, portUnreachable = false) }
        next()
    }

    private fun next() {
        portJob?.cancel()
        val current = state.value
        val debug = runCatching(access::debugEnabled).getOrDefault(false)
        if (current.route == SetupRoute.ADB || tsuyu == null) {
            if (!debug) { show(SetupScreen.DEBUG); return }
            show(SetupScreen.AUTHORIZE)
            if (access.previouslyAuthorized()) configure()
            return
        }
        val probe = probeTsuyu() ?: current.tsuyu
        mutableState.update { it.copy(tsuyu = probe) }
        if (state.value.tsuyuState == TsuyuState.ACTIVE) { tsuyuReady(); return }
        if (state.value.tsuyuState == TsuyuState.UNAUTHORIZED) { show(SetupScreen.TSUYU_AUTHORIZE); return }
        if (!debug) { show(SetupScreen.DEBUG); return }
        val asked = state.value.screen
        portJob = scope.launch {
            val reachable = attempt { tsuyu.portReachable() }.getOrDefault(false)
            ensureActive()
            if (state.value.screen != asked) return@launch
            if (!reachable) {
                mutableState.update { it.copy(portUnreachable = true) }
                if (!state.value.tsuyuOnly) show(if (state.value.fromPanel) SetupScreen.PANEL else SetupScreen.CHOICE)
                return@launch
            }
            mutableState.update { it.copy(portUnreachable = false) }
            when (state.value.tsuyuState) {
                TsuyuState.ABSENT, TsuyuState.OUTDATED -> show(SetupScreen.TSUYU_INSTALL)
                TsuyuState.STOPPED -> show(SetupScreen.TSUYU_START)
                TsuyuState.UNAUTHORIZED -> show(SetupScreen.TSUYU_AUTHORIZE)
                TsuyuState.ACTIVE -> tsuyuReady()
                else -> show(if (state.value.tsuyuOnly) SetupScreen.TSUYU_INSTALL else SetupScreen.CHOICE)
            }
        }
    }

    fun withoutTsuyu() {
        if (state.value.busy) return
        tsuyuJob?.cancel()
        val debug = runCatching(access::debugEnabled).getOrDefault(false)
        mutableState.update { current ->
            current.copy(route = SetupRoute.ADB, tsuyuInstall = null, tsuyuError = null,
                plan = listOfNotNull(SetupPhase.DEBUG.takeIf { !debug || it in current.plan }, SetupPhase.AUTHORIZE.takeIf { !access.previouslyAuthorized() }, SetupPhase.SETTINGS))
        }
        next()
    }

    fun installTsuyu() {
        val support = tsuyu ?: return
        if (state.value.busy || tsuyuJob?.isActive == true) return
        val sourceAllowed = runCatching(support.canInstallPackages).getOrDefault(true)
        mutableState.update { it.copy(tsuyuError = null, tsuyuInstall = fr.sygix.sygixos.domain.TsuyuInstallStep.Downloading(0)) }
        tsuyuJob = scope.launch {
            val result = support.installer.install { step -> mutableState.update { it.copy(tsuyuInstall = step) } }
            val probe = probeTsuyu()
            mutableState.update { it.copy(tsuyuInstall = null, tsuyu = probe ?: it.tsuyu) }
            result.onSuccess {
                show(if (state.value.tsuyu.binder && state.value.tsuyuState != TsuyuState.OUTDATED) SetupScreen.TSUYU_AUTHORIZE else SetupScreen.TSUYU_START)
                record(SetupStep.TSUYU)
            }.onFailure { failure ->
                val error = (failure as? fr.sygix.sygixos.domain.TsuyuInstallException)?.error ?: fr.sygix.sygixos.domain.TsuyuInstallError.REFUSED
                if (error == fr.sygix.sygixos.domain.TsuyuInstallError.REFUSED && !sourceAllowed && runCatching(support.canInstallPackages).getOrDefault(false)) {
                    retryInstall = true
                    mutableState.update { it.copy(tsuyuInstall = fr.sygix.sygixos.domain.TsuyuInstallStep.Installing) }
                    return@onFailure
                }
                mutableState.update { it.copy(tsuyuError = error) }
                show(SetupScreen.TSUYU_INSTALL, "tsuyu-install-retry")
            }
        }
    }

    fun openTsuyu() {
        val support = tsuyu ?: return
        if (!runCatching(support.link::open).getOrDefault(false)) mutableState.update { it.copy(tsuyu = probeTsuyu() ?: it.tsuyu) }
    }

    private fun awaitTsuyuStart() {
        val support = tsuyu ?: return
        tsuyuJob = scope.launch {
            support.link.awaitBinder(support.binderWaitMs)
            val probe = probeTsuyu() ?: return@launch
            mutableState.update { it.copy(tsuyu = probe) }
            if (state.value.screen != SetupScreen.TSUYU_START || !probe.binder) return@launch
            when (state.value.tsuyuState) {
                TsuyuState.OUTDATED -> show(SetupScreen.TSUYU_INSTALL)
                TsuyuState.UNAUTHORIZED -> show(SetupScreen.TSUYU_AUTHORIZE)
                TsuyuState.ACTIVE -> if (state.value.fromPanel && !state.value.tsuyuOnly) show(SetupScreen.PANEL, "launcher-panel-tsuyu") else tsuyuReady()
                else -> Unit
            }
        }
    }

    fun authorizeTsuyu() {
        val support = tsuyu ?: return
        if (state.value.busy || tsuyuJob?.isActive == true) return
        tsuyuJob = scope.launch {
            val answer = support.link.requestPermission()
            mutableState.update { it.copy(tsuyu = probeTsuyu() ?: it.tsuyu) }
            when (answer) {
                fr.sygix.sygixos.domain.TsuyuPermission.GRANTED -> {
                    mutableState.update { it.copy(tsuyuRefusal = TsuyuRefusal.NONE) }
                    if (state.value.fromPanel && state.value.route != SetupRoute.TSUYU) show(SetupScreen.PANEL, "launcher-panel-tsuyu") else tsuyuReady()
                }
                fr.sygix.sygixos.domain.TsuyuPermission.DENIED -> { mutableState.update { it.copy(tsuyuRefusal = TsuyuRefusal.REFUSED) }; show(SetupScreen.TSUYU_AUTHORIZE, "tsuyu-authorize-retry") }
                fr.sygix.sygixos.domain.TsuyuPermission.NO_MORE_REQUESTS -> { mutableState.update { it.copy(tsuyuRefusal = TsuyuRefusal.NO_MORE_REQUESTS) }; show(SetupScreen.TSUYU_AUTHORIZE, "tsuyu-authorize-skip") }
            }
        }
    }

    fun tsuyuLine() {
        if (state.value.busy) return
        when (state.value.tsuyuState) {
            TsuyuState.ABSENT, TsuyuState.OUTDATED -> start(SetupRoute.TSUYU)
            TsuyuState.STOPPED -> { mutableState.update { it.copy(route = SetupRoute.TSUYU) }; show(SetupScreen.TSUYU_START) }
            TsuyuState.UNAUTHORIZED -> { mutableState.update { it.copy(route = SetupRoute.TSUYU) }; show(SetupScreen.TSUYU_AUTHORIZE) }
            TsuyuState.ACTIVE -> openTsuyu()
            else -> Unit
        }
    }

    fun setUpTsuyu() {
        if (state.value.busy) return
        resultPending = false
        refreshTsuyu()
        mutableState.update { it.copy(fromPanel = true, tsuyuOnly = true, portUnreachable = false) }
        if (state.value.tsuyuState == TsuyuState.HIDDEN) start(SetupRoute.TSUYU) else tsuyuLine()
    }

    private fun tsuyuReady() {
        if (!state.value.tsuyuOnly) configure()
    }

    fun configure() = runSequence(clearErrors = true) {
        if (!connect()) return@runSequence
        mutableState.update { it.copy(steps = emptyMap(), error = false) }
        show(SetupScreen.PROGRESS)
        if (tsuyu?.usingTsuyu?.invoke() == true) record(SetupStep.REPAIR)
        step(SetupStep.VENDOR_BOOT, hideIfAbsent = true) { operations.grantVendorBoot() }
        val previous = operations.previousHome().getOrThrow()
        if (previous != null && previous != SygixHomeComponent) store.rememberPrevious(previous)
        if (!step(SetupStep.HOME) { operations.setHome() }) {
            setStep(SetupStep.VERIFY, SetupStepState.CANCELLED)
            show(SetupScreen.FAILED)
            return@runSequence
        }
        setStep(SetupStep.VERIFY, SetupStepState.RUNNING)
        val verified = verify { it.effective }
        setStep(SetupStep.VERIFY, if (verified.effective) SetupStepState.DONE else SetupStepState.FAILED)
        if (verified.effective) show(if (state.value.error) SetupScreen.FAILED else SetupScreen.DONE)
        else if (verified.canDisable) show(SetupScreen.MORE)
        else fallbackConnected()
    }

    fun confirmDisable() { if (state.value.snapshot?.canDisable == true) show(SetupScreen.DISABLE) }

    fun requestReplace() {
        if (state.value.busy || state.value.snapshot?.canDisable != true) return
        mutableState.update { it.copy(replacing = true, restoring = false, error = false) }
        if (!runCatching(access::debugEnabled).getOrDefault(false)) { show(SetupScreen.DEBUG); return }
        if (access.previouslyAuthorized()) show(SetupScreen.DISABLE) else show(SetupScreen.AUTHORIZE)
    }

    fun disable() = runSequence(clearErrors = state.value.replacing) {
        if (!connect()) return@runSequence
        if (!reader.read().getOrThrow().canDisable) { if (state.value.replacing) show(SetupScreen.PANEL, "launcher-panel-relaunch") else fallbackConnected(); return@runSequence }
        show(SetupScreen.PROGRESS)
        setStep(SetupStep.STOCK, SetupStepState.RUNNING)
        val changed = mutableListOf<String>()
        var succeeded = true
        try {
            for (packageName in StockHomePackages) {
                if (reader.read().getOrThrow().stock[packageName] != StockHomeState.ACTIVE) continue
                changed += packageName
                if (operations.disable(packageName).isFailure) { succeeded = false; break }
            }
            if (succeeded) succeeded = verify { it.effective }.effective
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            succeeded = false
        }
        if (succeeded) {
            record(SetupStep.STOCK)
            setStep(SetupStep.STOCK, SetupStepState.DONE)
            if (tsuyuActive()) attempt { activateServiceForStockHome() }
            if (state.value.replacing && !state.value.error) {
                refreshSnapshot()
                mutableState.update { it.copy(replacing = false) }
                show(SetupScreen.PANEL, "launcher-panel-restore")
            } else show(if (state.value.error) SetupScreen.FAILED else SetupScreen.DONE)
        } else {
            for (packageName in changed.asReversed()) {
                val current = reader.read().getOrNull()
                if (current != null && current.stock[packageName] != StockHomeState.DISABLED_USER) continue
                if (access.state.value != AdbAccessState.READY && !connect()) break
                if (operations.restore(packageName).isFailure) mutableState.update { it.copy(error = true) }
            }
            setStep(SetupStep.STOCK, SetupStepState.FAILED)
            if (state.value.replacing) {
                mutableState.update { it.copy(error = true) }
                refreshSnapshot()
                show(SetupScreen.FAILED)
            } else fallbackConnected()
        }
    }

    fun fallback() = runSequence { if (connect()) fallbackConnected() }

    private suspend fun fallbackConnected() {
        show(SetupScreen.PROGRESS)
        step(SetupStep.ACCESSIBILITY) { operations.enableAccessibility() }
        step(SetupStep.OVERLAY) { operations.grantOverlay() }
        step(SetupStep.BOOT) { enableBoot(); mutableState.update { it.copy(bootEnabled = true) }; Result.success(Unit) }
        refreshSnapshot()
        show(if (state.value.error) SetupScreen.FAILED else SetupScreen.FALLBACK)
    }

    fun requestRestore() {
        if (state.value.busy) return
        mutableState.update { it.copy(restoring = true, replacing = false, error = false) }
        if (!runCatching(access::debugEnabled).getOrDefault(false)) { show(SetupScreen.DEBUG); return }
        if (access.previouslyAuthorized()) authorizeRestore() else show(SetupScreen.AUTHORIZE)
    }

    private fun authorizeRestore() = runSequence(clearErrors = true) { if (connect()) show(SetupScreen.RESTORE) }
    fun authorize() = when {
        state.value.restoring -> authorizeRestore()
        state.value.replacing -> runSequence(clearErrors = true) { if (connect()) show(SetupScreen.DISABLE) }
        else -> configure()
    }

    fun restore() = runSequence(clearErrors = true) {
        if (!connect()) return@runSequence
        show(SetupScreen.PROGRESS)
        var success = true
        for (packageName in StockHomePackages.asReversed()) {
            if (reader.read().getOrThrow().stock[packageName] == StockHomeState.DISABLED_USER && operations.restore(packageName).isFailure) success = false
        }
        val snapshot = reader.read().getOrThrow()
        val home = store.loadMemory().previousHome?.takeIf { it in snapshot.enabledHomes } ?: snapshot.googleTvHome.takeIf { snapshot.roleHolder == "fr.sygix.sygixos" }
        if (success && home != null) success = operations.setHome(home).isSuccess
        val restored = success && refreshSnapshot().getOrNull()?.canRestore == false
        if (restored) attempt { removeServiceForStockHome() }
        show(if (restored) SetupScreen.PANEL else SetupScreen.FAILED)
    }

    fun retry() {
        when {
            state.value.restoring -> restore()
            state.value.replacing -> disable()
            state.value.screen == SetupScreen.TSUYU_INSTALL -> installTsuyu()
            state.value.screen == SetupScreen.TSUYU_AUTHORIZE -> authorizeTsuyu()
            state.value.screen == SetupScreen.DEBUG -> debugSettings()
            else -> configure()
        }
    }

    private fun runSequence(clearErrors: Boolean = false, block: suspend () -> Unit) {
        if (job?.isActive == true) return
        portJob?.cancel()
        mutableState.update { it.copy(busy = true, error = if (clearErrors) false else it.error) }
        job = launchPrivileged {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update {
                    val cancelled = it.steps.mapValues { (_, value) -> if (value == SetupStepState.RUNNING || value == SetupStepState.TODO) SetupStepState.CANCELLED else value }
                    it.copy(error = true, steps = if (it.steps[SetupStep.HOME] == SetupStepState.FAILED) cancelled + (SetupStep.VERIFY to SetupStepState.CANCELLED) else cancelled)
                }
                show(SetupScreen.FAILED)
            } finally {
                access.close()
                refreshSnapshot()
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun connect(): Boolean {
        if (!runCatching(access::debugEnabled).getOrDefault(false)) {
            mutableState.update { it.copy(debugEnabled = false, error = true) }
            show(SetupScreen.DEBUG)
            return false
        }
        mutableState.update { it.copy(debugEnabled = true) }
        if (access.connect().isSuccess) return true
        when (access.state.value) {
            AdbAccessState.UNREACHABLE, AdbAccessState.LOST -> {
                if (tsuyuActive()) mutableState.update { it.copy(error = true) }
                show(if (state.value.fromPanel) SetupScreen.PANEL else SetupScreen.CHOICE)
            }
            AdbAccessState.DISABLED -> show(SetupScreen.DEBUG)
            else -> { mutableState.update { it.copy(error = true) }; show(SetupScreen.AUTHORIZE) }
        }
        return false
    }

    private suspend fun <T> step(step: SetupStep, hideIfAbsent: Boolean = false, block: suspend () -> Result<T>): Boolean {
        setStep(step, SetupStepState.RUNNING)
        val before = reader.read().getOrThrow()
        val changed = when (step) {
            SetupStep.HOME -> before.roleHolder != "fr.sygix.sygixos"
            SetupStep.ACCESSIBILITY -> !before.accessibilityEnabled
            SetupStep.OVERLAY -> !before.overlay
            SetupStep.BOOT -> !state.value.bootEnabled
            else -> true
        }
        val result = attempt { block() }.getOrElse { Result.failure(it) }
        val vendor = result.getOrNull() as? VendorBootOutcome
        if (hideIfAbsent && vendor?.present == false) {
            mutableState.update { it.copy(steps = it.steps - step) }
            return true
        }
        setStep(step, if (result.isSuccess) SetupStepState.DONE else SetupStepState.FAILED)
        if (result.isSuccess) {
            if (changed && (vendor == null || vendor.modified)) record(step)
        } else {
            mutableState.update { it.copy(error = true) }
            if (access.state.value == AdbAccessState.LOST) throw IllegalStateException("Local ADB lost")
        }
        return result.isSuccess
    }

    private suspend fun record(step: SetupStep) {
        store.record(step)
        mutableState.update { it.copy(modifications = it.modifications + step) }
    }

    private suspend fun verify(done: (HomeScreenSnapshot) -> Boolean): HomeScreenSnapshot {
        var waited = 0L
        while (true) {
            val snapshot = refreshSnapshot().getOrThrow()
            if (done(snapshot) || waited >= verificationMs) return snapshot
            delay(100)
            waited += 100
        }
    }

    fun repair(symptoms: RepairSymptoms) {
        if (tsuyu == null || state.value.busy || job?.isActive == true || repairJob?.isActive == true) return
        if (!symptoms.homeKeyBlocked && !symptoms.bootMissed && !symptoms.serviceMissing) return
        val current = RepairAttempt(bootCount() ?: return, installation().last)
        repairJob = scope.launch {
            if (symptoms.serviceMissing) attempt { followMissingService(current) }
            if (symptoms.homeKeyBlocked || symptoms.bootMissed) repairSettings(symptoms, current)
        }
    }

    private suspend fun repairSettings(symptoms: RepairSymptoms, current: RepairAttempt) {
        probeTsuyu()?.let { probe -> mutableState.update { it.copy(tsuyu = probe) } }
        if (state.value.tsuyuState != TsuyuState.ACTIVE) return
        privilegedAccess.withLock {
            try {
                val memory = store.loadMemory()
                val configured = SetupStep.REPAIR in memory.modifications
                if (!configured && SetupStep.SERVICE_REPAIR !in memory.modifications) return
                val snapshot = reader.read().getOrNull() ?: return
                val vendor = configured && SetupStep.VENDOR_BOOT in memory.modifications && memory.repairAttempts[SetupStep.VENDOR_BOOT] != current
                val home = symptoms.homeKeyBlocked && snapshot.accessibilityEnabled && SetupStep.ACCESSIBILITY in memory.modifications && memory.repairAttempts[SetupStep.ACCESSIBILITY] != current
                if (!vendor && !home) return
                if (access.connect().isFailure) return
                if (vendor) {
                    store.markRepairAttempt(SetupStep.VENDOR_BOOT, current)
                    val outcome = operations.grantVendorBoot()
                    if (outcome.getOrNull()?.modified == true) recordRepair(SetupStep.VENDOR_BOOT)
                }
                if (home) {
                    store.markRepairAttempt(SetupStep.ACCESSIBILITY, current)
                    if (operations.rebindAccessibility().isSuccess) recordRepair(SetupStep.ACCESSIBILITY)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            } finally {
                access.close()
                refreshSnapshot()
            }
        }
    }

    private suspend fun followMissingService(current: RepairAttempt) {
        val support = tsuyu ?: return
        val installed = installation()
        val seenIn = store.loadMemory().serviceSeenIn(installed) ?: return
        if (seenIn != installed.last && probeTsuyu()?.installed == true) support.link.awaitBinder(support.binderWaitMs)
        privilegedAccess.withLock {
            val memory = store.loadMemory()
            if (memory.serviceSeenIn(installed) != seenIn || reader.read().getOrThrow().accessibilityEnabled) return
            if (seenIn == installed.last) return forgetService()
            if (memory.repairAttempts[SetupStep.ACCESSIBILITY] == current || !tsuyuActive()) return
            withAccess {
                store.markRepairAttempt(SetupStep.ACCESSIBILITY, current)
                if (operations.settingsRestricted().getOrThrow()) turnServiceOn().also { if (it) recordRepair(SetupStep.ACCESSIBILITY) }
                else { forgetService(); false }
            }
        }
    }

    private suspend fun recordRepair(step: SetupStep) {
        val record = RepairRecord(step, clock())
        store.recordRepair(record)
        mutableState.update { it.copy(lastRepair = record) }
    }

    private suspend fun forgetService() {
        store.recordServiceSeen(null)
        store.recordServiceActivation(false)
    }

    private fun launchPrivileged(block: suspend () -> Unit): Job = scope.launch { privilegedAccess.withLock { block() } }

    suspend fun activateService(): Boolean = scope.async {
        val activated = withTsuyu {
            val current = reader.read().getOrThrow()
            when {
                current.accessibilityConnected -> true
                current.accessibilityEnabled -> operations.rebindAccessibility().isSuccess
                else -> addService().also { if (it) store.recordServiceActivation(false) }
            }
        }
        activated && attempt { verify { it.accessibilityConnected }.accessibilityConnected }.getOrDefault(false)
    }.await()

    suspend fun prepareManualService() {
        if (!tsuyuActive()) return
        val needed: suspend () -> Boolean = { reader.read().getOrNull()?.accessibilityEnabled == false }
        withTimeoutOrNull(PREPARATION_MS) {
            if (needed()) scope.launch { withTsuyu(needed) { operations.allowRestrictedSettings().isSuccess } }.join()
        }
    }

    private suspend fun followService(memory: DefaultLauncherMemory, snapshot: HomeScreenSnapshot) {
        val installed = installation()
        if (snapshot.accessibilityEnabled && memory.serviceSeen != installed.last) privilegedAccess.withLock {
            if (reader.read().getOrThrow().accessibilityEnabled) store.recordServiceSeen(installed.last)
        }
        when {
            memory.serviceActivated == true && !snapshot.accessibilityEnabled && memory.serviceSeenIn(installed) in listOf(null, installed.last) -> privilegedAccess.withLock {
                if (!reader.read().getOrThrow().accessibilityEnabled) store.recordServiceActivation(false)
            }
            memory.serviceActivated == null && snapshot.replacesStockHome ->
                if (snapshot.accessibilityEnabled || SetupStep.ACCESSIBILITY in memory.modifications) store.recordServiceActivation(false)
                else activateServiceOnce()
        }
    }

    private suspend fun activateServiceOnce() {
        val support = tsuyu ?: return
        if (probeTsuyu()?.installed != true) return
        support.link.awaitBinder(support.binderWaitMs)
        withTsuyu(needed = { store.loadMemory().serviceActivated == null && reader.read().getOrThrow().replacesStockHome }) {
            activateServiceForStockHome()
        }
    }

    private suspend fun activateServiceForStockHome(): Boolean {
        if (reader.read().getOrThrow().accessibilityEnabled) {
            if (store.loadMemory().serviceActivated == null) store.recordServiceActivation(false)
            return false
        }
        store.recordServiceActivation(false)
        return addService().also { if (it) store.recordServiceActivation(true) }
    }

    private suspend fun addService(): Boolean {
        if (!turnServiceOn()) return false
        record(SetupStep.ACCESSIBILITY)
        if (tsuyu?.usingTsuyu?.invoke() == true) record(SetupStep.SERVICE_REPAIR)
        return true
    }

    private suspend fun turnServiceOn(): Boolean {
        if (operations.enableAccessibility().isFailure) return false
        store.recordServiceSeen(installation().last)
        return true
    }

    private suspend fun removeServiceForStockHome() {
        if (store.loadMemory().serviceActivated != true || buttonsNeedService()) return
        if (operations.removeAccessibility().isFailure) return
        forgetService()
        val forgotten = setOf(SetupStep.ACCESSIBILITY, SetupStep.SERVICE_REPAIR)
        forgotten.forEach { store.forget(it) }
        mutableState.update { it.copy(modifications = it.modifications - forgotten) }
    }

    private suspend fun withTsuyu(needed: suspend () -> Boolean = { true }, block: suspend () -> Boolean): Boolean = privilegedAccess.withLock {
        tsuyuActive() && needed() && withAccess(block)
    }

    private suspend fun withAccess(block: suspend () -> Boolean): Boolean = try {
        attempt { access.connect().isSuccess && block() }.getOrDefault(false)
    } finally {
        access.close()
        refreshSnapshot()
    }

    private fun tsuyuActive(): Boolean {
        val probe = probeTsuyu() ?: return false
        mutableState.update { it.copy(tsuyu = probe) }
        return probe.active
    }

    private fun setStep(step: SetupStep, value: SetupStepState) { mutableState.update { it.copy(steps = it.steps + (step to value)) } }
    private fun show(screen: SetupScreen, focus: String? = null) {
        mutableState.update { it.copy(screen = screen, focusTarget = focus, focusVersion = it.focusVersion + 1) }
    }

    companion object {
        const val PREPARATION_MS = 1_000L
    }
}
