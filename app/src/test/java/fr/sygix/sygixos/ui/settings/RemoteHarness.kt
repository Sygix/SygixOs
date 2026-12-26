/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.data.KeyApp
import fr.sygix.sygixos.data.TvSourcesState
import fr.sygix.sygixos.domain.FakeRemoteActions
import fr.sygix.sygixos.domain.FirmwareKeys
import fr.sygix.sygixos.domain.KeyCapture
import fr.sygix.sygixos.domain.KeyCodes
import fr.sygix.sygixos.domain.KnownKeys
import fr.sygix.sygixos.domain.PackageChange
import fr.sygix.sygixos.domain.PackageState
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteButtons
import fr.sygix.sygixos.domain.RemoteChoices
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.RemoteKeyEvent
import fr.sygix.sygixos.domain.RemoteKeyFilter
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.domain.StockHomePackages
import fr.sygix.sygixos.domain.TsuyuProbe
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.domain.TvSource
import fr.sygix.sygixos.model.DefaultLauncherState
import fr.sygix.sygixos.model.HomeScreenSnapshot
import fr.sygix.sygixos.model.LauncherSystemState
import fr.sygix.sygixos.model.SystemControlState
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.home.SetupAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertTrue
import java.io.IOException

internal class FakeRemoteChoices : RemoteChoices {
    val reads = MutableSharedFlow<Map<RemoteKey, RemoteAction?>?>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    var stored = emptyMap<RemoteKey, RemoteAction?>()
        private set
    var failing = false
    var readAgains = 0

    fun read(choices: Map<RemoteKey, RemoteAction?> = emptyMap()) {
        stored = choices
        reads.tryEmit(choices)
    }

    fun failToRead() { reads.tryEmit(null) }

    override suspend fun add(key: RemoteKey) = write { if (key in it) it else it + (key to null) }
    override suspend fun choose(key: RemoteKey, action: RemoteAction) = write { it + (key to action) }
    override suspend fun remove(key: RemoteKey) = write { it - key }
    override suspend fun restoreAll() = write { choices -> choices.mapValues { null } }
    override fun readAgain() { readAgains++ }

    private fun write(change: (Map<RemoteKey, RemoteAction?>) -> Map<RemoteKey, RemoteAction?>) {
        if (failing) throw IOException("full")
        read(change(stored))
    }
}

internal class RemoteHarness(table: Boolean = true) {
    val stockHome = StockHomePackages.first()
    val settingsKey = key(KeyCodes.SETTINGS)
    val guideKey = key(KeyCodes.GUIDE)
    val menuKey = key(KeyEvent.KEYCODE_MENU)
    val addedKey = key(KeyCodes.UNKNOWN, 4056)
    val player = TvApp("com.example.player", "Player")
    val music = TvApp("com.example.music", "Music")
    val console = TvSource("console", "hdmi1", hdmi = true, name = "Console", portName = "HDMI 1", rank = 1)
    val unnamed = TvSource("hw2", "hdmi2", hdmi = true, name = null, portName = null, rank = 2)

    val system = MutableStateFlow(
        LauncherSystemState(
            accessibility = SystemControlState.ACTIVE,
            defaultLauncher = DefaultLauncherState(
                tsuyu = TsuyuProbe(installed = true, binder = true, apiVersion = 13, authorized = true),
                snapshot = HomeScreenSnapshot(effective = true),
            ),
        ),
    )
    val choices = FakeRemoteChoices()
    val helper = MutableStateFlow(RemoteKeysState.CONNECTED)
    val otherApps = MutableStateFlow<List<KeyApp>?>(emptyList())
    val gamepads = MutableStateFlow(emptySet<Int>())
    val upNext = MutableStateFlow(true)
    val foreground = MutableStateFlow(true)
    val volume = MutableSharedFlow<Unit>()
    val remoteActions = FakeRemoteActions()
    val packages = mutableMapOf(stockHome to PackageState.DISABLED)
    val setups = mutableListOf<SetupAction>()
    var tsuyuSetups = 0
    var activation: suspend () -> Boolean = { false }
    var open by mutableStateOf(false)
        private set

    private val timer = TestScope()
    val capture = KeyCapture(timer.backgroundScope + UnconfinedTestDispatcher(timer.testScheduler), SystemClock::uptimeMillis, foreground, MutableStateFlow(true), volume)

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val knownKeys = KnownKeys.forBrand("Example", "Example")
    private val packageChanges = MutableSharedFlow<PackageChange>()
    private val buttons = RemoteButtons(
        firmware = { if (table) FirmwareKeys.Table(mapOf(settingsKey to stockHome, guideKey to "com.example.guide")) else FirmwareKeys.Absent },
        knownKeys = knownKeys,
        choices = choices.reads,
        otherKeyApp = otherApps.map { !it.isNullOrEmpty() },
        packageChanges = packageChanges,
        packageState = { packages.getOrDefault(it, PackageState.ABSENT) },
        actions = remoteActions,
    )
    private val store = ViewModelStore()

    val model by lazy {
        RemoteViewModel(
            signals = RemoteSignals(
                system = system,
                buttons = buttons.state,
                helper = helper,
                otherApps = otherApps,
                gamepads = gamepads,
                apps = MutableStateFlow(listOf(player, music)),
                upNextVisible = upNext,
                tvSources = MutableStateFlow(TvSourcesState.Ready(liveTv = true, sources = listOf(console, unnamed))),
            ),
            choices = choices,
            capture = capture,
            labels = RemoteLabels(context, knownKeys),
            systemActions = LauncherSystemActions(setup = { setups += it }, setUpTsuyu = { tsuyuSetups++ }),
            tvFunctions = { sources ->
                listOf(RemoteAction.UseTv(TvFunction.SETTINGS), RemoteAction.UseTv(TvFunction.SOURCES)) +
                    sources.map { RemoteAction.OpenInput(it.portId) } + RemoteAction.UseTv(TvFunction.MUTE)
            },
            activateService = { activation() },
            io = Dispatchers.Unconfined,
        ).also { store.put("remote", it) }
    }

    init {
        buttons.start(scope, Dispatchers.Unconfined)
    }

    fun openSettings() { open = true }

    fun closeSettings() { open = false }

    suspend fun change(packageName: String, state: PackageState) {
        packages[packageName] = state
        packageChanges.emit(PackageChange.One(packageName))
    }

    fun launcher(change: DefaultLauncherState.() -> DefaultLauncherState) {
        system.value = system.value.run { copy(defaultLauncher = defaultLauncher.change()) }
    }

    fun service(state: SystemControlState) { system.value = system.value.copy(accessibility = state) }

    fun pressButton(keyCode: Int, scanCode: Int = SCAN_CODE): Boolean {
        val now = SystemClock.uptimeMillis()
        return capture.filter(RemoteKeyEvent(keyCode, scanCode, down = true, timeMs = now, downTimeMs = now)).also { settle() }
    }

    fun actionOf(keyCode: Int, scanCode: Int = SCAN_CODE): RemoteAction? {
        var performed: RemoteAction? = null
        val filter = RemoteKeyFilter(
            now = { 0 },
            foreground = { false },
            keyHelperConnected = { true },
            decisions = { buttons.state.value?.decisions.orEmpty() },
            openHome = {},
            perform = { performed = it },
            signalNoEffect = {},
        )
        listOf(true, false).forEach { filter.filter(RemoteKeyEvent(keyCode, scanCode, down = it, timeMs = 0, downTimeMs = 0), connected = true) }
        return performed
    }

    fun settle() = timer.runCurrent()

    fun waitTenSeconds() {
        timer.advanceTimeBy(10_000)
        timer.runCurrent()
    }

    fun clear() {
        store.clear()
        scope.cancel()
        timer.cancel()
    }

    @Composable
    fun Content() {
        if (!open) return
        val state by model.state.collectAsState()
        MaterialTheme {
            SettingsScreen(settingsSections(remote = state, remoteActions = model.actions), onBack = ::closeSettings)
        }
    }

    companion object {
        const val SCAN_CODE = 141

        fun key(keyCode: Int, scanCode: Int = 0): RemoteKey = checkNotNull(RemoteKey.of(keyCode, scanCode))
    }
}

internal fun SemanticsNodeInteraction.texts(): List<String> = buildList {
    val nodes = ArrayDeque(listOf(fetchSemanticsNode()))
    while (nodes.isNotEmpty()) {
        val node = nodes.removeFirst()
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
        nodes += node.children
    }
}

internal fun SemanticsNodeInteraction.shows(vararg expected: String): SemanticsNodeInteraction = apply {
    val texts = texts()
    assertTrue("$texts", texts.containsAll(expected.toList()))
}
