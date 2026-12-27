/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.media.AudioManager
import android.media.tv.TvContract
import android.media.tv.TvInputService
import android.provider.Settings
import android.speech.RecognitionService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.R
import fr.sygix.sygixos.coldStart
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.domain.TvInput
import fr.sygix.sygixos.domain.tvSources
import fr.sygix.sygixos.ui.MainActivity
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAudioManager
import org.w3c.dom.Element

@Implements(AudioManager::class)
class VolumeAudioManager : ShadowAudioManager() {
    val adjustments = mutableListOf<Pair<Int, Int>>()
    var fixed = false
    var refusal: RuntimeException? = null

    @Implementation
    fun isVolumeFixed(): Boolean = fixed

    @Implementation
    fun adjustVolume(direction: Int, flags: Int) {
        refusal?.let { throw it }
        adjustments += direction to flags
    }
}

class LockingService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [VolumeAudioManager::class], qualifiers = "fr")
class RemoteActionRunnerTest {
    private val base: Context = ApplicationProvider.getApplicationContext()
    private val packages = shadowOf(base.packageManager)
    private val volume = Shadow.extract<VolumeAudioManager>(base.getSystemService(AudioManager::class.java))
    private val started = mutableListOf<Intent>()
    private val messages = mutableListOf<String>()
    private var refusal: RuntimeException? = null
    private val context = object : ContextWrapper(base) {
        override fun startActivity(intent: Intent) {
            refusal?.let { throw it }
            started += intent
        }
    }
    private val launcherIntents = LauncherSystemIntents { Intent(base, MainActivity::class.java) }
    private val sources = MutableStateFlow<TvSourcesState>(TvSourcesState.Loading)
    private val sleep = SleepControl()
    private val port1 = TvInput("tv/.Hdmi/HW1", hdmi = true, name = "HDMI 1")
    private val port2 = TvInput("tv/.Hdmi/HW2", hdmi = true, name = "HDMI 2")
    private val console = TvInput("tv/.Hdmi/HDMI200008", hdmi = true, portId = port1.id, name = "Console")
    private val antenna = TvInput("tv/.Composite/HW9", hdmi = false, name = "AV")

    private fun TestScope.runner(io: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler), panel: Intent? = null): RemoteActionRunner {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        return RemoteActionRunner(context, launcherIntents, TvIntents(context), sources, sleep, CoroutineScope(backgroundScope.coroutineContext + dispatcher),
            messages::add, io = io, main = dispatcher, sourcePanel = { panel })
    }

    private fun ready(vararg inputs: TvInput) = TvSourcesState.Ready(liveTv = false, sources = tvSources(inputs.toList()))

    private fun install(packageName: String, system: Boolean = true, exported: Boolean = true, permission: String? = null, label: String = packageName, filter: IntentFilter) {
        packages.addOrUpdateActivity(ActivityInfo().apply {
            this.packageName = packageName
            name = "$packageName.Main"
            enabled = true
            this.exported = exported
            this.permission = permission
            applicationInfo = ApplicationInfo().apply {
                this.packageName = packageName
                processName = packageName
                enabled = true
                nonLocalizedLabel = label
                flags = ApplicationInfo.FLAG_INSTALLED or if (system) ApplicationInfo.FLAG_SYSTEM else 0
            }
        })
        packages.addIntentFilterForActivity(ComponentName(packageName, "$packageName.Main"), filter.apply { addCategory(Intent.CATEGORY_DEFAULT) })
    }

    private fun installApp(packageName: String, label: String) =
        install(packageName, system = false, label = label, filter = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) })

    private fun view(vararg types: String) = IntentFilter(Intent.ACTION_VIEW).apply {
        addDataScheme("content")
        types.forEach(::addDataType)
    }

    private fun assertOpened(packageName: String, action: String) {
        val intent = started.single()
        assertEquals(ComponentName(packageName, "$packageName.Main"), intent.component)
        assertEquals(action, intent.action)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals(emptyList<String>(), messages)
        started.clear()
    }

    private fun assertRefused(name: String) {
        assertEquals(emptyList<Intent>(), started)
        assertEquals(listOf(base.getString(R.string.upnext_open_error, name)), messages)
        messages.clear()
    }

    private fun use(function: TvFunction) = RemoteAction.UseTv(function)

    @Test
    fun `an app opens its TV screen and is unavailable once it is gone`() = runTest {
        val open = RemoteAction.OpenApp("com.films")
        val runner = runner()
        assertFalse(runner.available(open))
        runner.run(open)
        assertRefused("l'application")
        installApp("com.films", "Films")
        assertTrue(runner.available(open))
        runner.run(open)
        assertOpened("com.films", Intent.ACTION_MAIN)
        packages.deletePackage("com.films")
        assertFalse(runner.available(open))
        runner.run(open)
        assertRefused("Films")
    }

    @Test
    fun `a refused opening shows the message of the home and opens nothing`() = runTest {
        installApp("com.films", "Films")
        install("com.settings", filter = IntentFilter(Settings.ACTION_SETTINGS))
        val runner = runner()
        for (error in listOf(ActivityNotFoundException(), SecurityException())) {
            refusal = error
            runner.run(RemoteAction.OpenApp("com.films"))
            assertRefused("Films")
            runner.run(use(TvFunction.SETTINGS))
            assertRefused("Réglages Android")
            runner.run(RemoteAction.OpenScreen(SygixScreen.APPS))
            assertRefused(base.applicationInfo.loadLabel(base.packageManager).toString())
        }
    }

    @Test
    fun `the messages are in the language of SygixOs, not in the one of the TV`() = runTest {
        coldStart(tv = "en", language = "fr")
        val runner = runner()
        runner.run(use(TvFunction.SETTINGS))
        runner.run(RemoteAction.OpenApp("com.films"))
        assertEquals(listOf("Impossible d'ouvrir Réglages Android", "Impossible d'ouvrir l'application"), messages)
    }

    @Test
    fun `a button without effect says so in the language of SygixOs`() = runTest {
        coldStart(tv = "en", language = "fr")
        runner().signalNoEffect()
        assertEquals(listOf("Cette touche n’a plus d’effet. Réglez-la dans Réglages › Télécommande."), messages)
    }

    @Test
    fun `a try tells whether the TV accepted, without a message`() = runTest {
        installApp("com.films", "Films")
        val runner = runner()
        assertTrue(runner.tryRun(RemoteAction.OpenApp("com.films")))
        assertOpened("com.films", Intent.ACTION_MAIN)
        assertFalse(runner.tryRun(RemoteAction.OpenInput(port1.id)))
        refusal = SecurityException()
        assertFalse(runner.tryRun(RemoteAction.OpenApp("com.films")))
        assertEquals(emptyList<String>(), messages)
    }

    @Test
    fun `an opening that never answers is reported after three seconds`() = runTest {
        installApp("com.films", "Films")
        var stuck = true
        val runner = runner(io = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                if (stuck) stuck = false else block.run()
            }
        })
        runner.run(RemoteAction.OpenApp("com.films"))
        assertEquals(3_000L, currentTime)
        assertRefused("Films")
    }

    @Test
    fun `SygixOs screens and playback go through one trusted request each and are always available`() = runTest {
        val runner = runner()
        for (action in SygixScreen.entries.map { RemoteAction.OpenScreen(it) } + RemoteAction.ResumeWatching) {
            assertTrue(runner.available(action))
            runner.run(action)
            val intent = started.single()
            assertEquals(MainActivity::class.java.name, intent.component?.className)
            assertEquals(action, launcherIntents.takeRequest(intent))
            started.clear()
        }
    }

    @Test
    fun `Android settings open the settings of the TV`() = runTest {
        val runner = runner()
        assertFalse(runner.available(use(TvFunction.SETTINGS)))
        install("com.settings", filter = IntentFilter(Settings.ACTION_SETTINGS))
        assertTrue(runner.available(use(TvFunction.SETTINGS)))
        runner.run(use(TvFunction.SETTINGS))
        assertOpened("com.settings", Settings.ACTION_SETTINGS)
    }

    @Test
    fun `an activity SygixOs is not allowed to start is never chosen`() = runTest {
        install("com.locked", permission = "com.locked.OPEN", filter = IntentFilter(Settings.ACTION_SETTINGS))
        val runner = runner()
        assertFalse(runner.available(use(TvFunction.SETTINGS)))
        install("com.settings", system = false, filter = IntentFilter(Settings.ACTION_SETTINGS))
        assertTrue(runner.available(use(TvFunction.SETTINGS)))
        runner.run(use(TvFunction.SETTINGS))
        assertNull(started.single().component)
    }

    @Test
    fun `the source choice prefers an active system panel to the one of SygixOs, which needs an input`() = runTest {
        val sourcesFunction = use(TvFunction.SOURCES)
        val panel = Intent(base, MainActivity::class.java).setAction("panel")
        assertFalse(runner().available(sourcesFunction))
        val runner = runner(panel = panel)
        assertTrue(runner.available(sourcesFunction))
        sources.value = ready()
        assertFalse(runner.available(sourcesFunction))
        sources.value = ready(port1)
        install("com.other", system = false, filter = IntentFilter(VIEW_INPUTS))
        runner.run(sourcesFunction)
        assertEquals("panel", started.single().action)
        started.clear()
        install("com.tv", filter = IntentFilter(VIEW_INPUTS))
        sources.value = ready()
        assertTrue(runner.available(sourcesFunction))
        runner.run(sourcesFunction)
        assertOpened("com.tv", VIEW_INPUTS)
    }

    @Test
    fun `an input opens in the TV app, by its port or its device, while the TV declares it`() = runTest {
        install("com.player", system = false, filter = view(CHANNEL))
        install("com.tv", filter = view(CHANNEL))
        val runner = runner()
        assertTrue(runner.available(RemoteAction.OpenInput(port1.id)))
        sources.value = ready(port1, console, port2)
        for (id in listOf(port1.id, console.id)) {
            assertTrue(runner.available(RemoteAction.OpenInput(id)))
            runner.run(RemoteAction.OpenInput(id))
            assertEquals(TvContract.buildChannelUriForPassthroughInput(console.id), started.single().data)
            assertEquals(CHANNEL, started.single().type)
            assertOpened("com.tv", Intent.ACTION_VIEW)
        }
        sources.value = ready(port2)
        assertFalse(runner.available(RemoteAction.OpenInput(port1.id)))
        refusal = SecurityException()
        runner.run(RemoteAction.OpenInput(port2.id))
        assertRefused("HDMI 2")
    }

    @Test
    fun `live TV opens the programs, or the channels when no app shows the programs`() = runTest {
        val liveTv = use(TvFunction.LIVE_TV)
        val runner = runner()
        assertFalse(runner.available(liveTv))
        install("com.channels", filter = view(TvContract.Channels.CONTENT_TYPE))
        assertTrue(runner.available(liveTv))
        runner.run(liveTv)
        assertEquals(TvContract.Channels.CONTENT_URI, started.single().data)
        assertOpened("com.channels", Intent.ACTION_VIEW)
        install("com.guide", filter = view(TvContract.Programs.CONTENT_TYPE))
        runner.run(liveTv)
        assertEquals(TvContract.Programs.CONTENT_URI, started.single().data)
        assertOpened("com.guide", Intent.ACTION_VIEW)
    }

    @Test
    fun `sleep locks the TV through the service that announces it`() = runTest {
        val runner = runner()
        assertFalse(runner.available(use(TvFunction.SLEEP)))
        runner.run(use(TvFunction.SLEEP))
        assertRefused("Veille")
        val service = Robolectric.setupService(LockingService::class.java)
        sleep.connect(service)
        assertFalse(runner.available(use(TvFunction.SLEEP)))
        shadowOf(service).setSystemActions(listOf(AccessibilityAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, null)))
        sleep.connect(service)
        assertTrue(runner.available(use(TvFunction.SLEEP)))
        runner.run(use(TvFunction.SLEEP))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN), shadowOf(service).globalActionsPerformed)
        assertEquals(emptyList<String>(), messages)
        sleep.disconnect()
        assertFalse(runner.available(use(TvFunction.SLEEP)))
    }

    @Test
    fun `play and pause send a full media key press`() = runTest {
        val runner = runner()
        assertTrue(runner.available(use(TvFunction.PLAY_PAUSE)))
        runner.run(use(TvFunction.PLAY_PAUSE))
        assertEquals(listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).map { it to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE },
            volume.dispatchedMediaKeyEvents.map { it.action to it.keyCode })
    }

    @Test
    fun `mute toggles the sound unless the volume is fixed`() = runTest {
        val runner = runner()
        volume.fixed = true
        assertFalse(runner.available(use(TvFunction.MUTE)))
        volume.fixed = false
        assertTrue(runner.available(use(TvFunction.MUTE)))
        runner.run(use(TvFunction.MUTE))
        assertEquals(listOf(AudioManager.ADJUST_TOGGLE_MUTE to AudioManager.FLAG_SHOW_UI), volume.adjustments)
        volume.refusal = SecurityException()
        runner.run(use(TvFunction.MUTE))
        assertRefused("Muet")
    }

    @Test
    fun `the assistant opens by voice command, or by assistance`() = runTest {
        val assistant = use(TvFunction.ASSISTANT)
        val runner = runner()
        assertFalse(runner.available(assistant))
        install("com.helper", system = false, filter = IntentFilter(Intent.ACTION_ASSIST))
        assertTrue(runner.available(assistant))
        runner.run(assistant)
        assertEquals(Intent.ACTION_ASSIST, started.single().action)
        assertNull(started.single().component)
        started.clear()
        install("com.assistant", filter = IntentFilter(Intent.ACTION_VOICE_COMMAND))
        runner.run(assistant)
        assertOpened("com.assistant", Intent.ACTION_VOICE_COMMAND)
    }

    @Test
    fun `doing nothing and keeping the original function start nothing`() = runTest {
        val runner = runner()
        for (action in listOf(RemoteAction.DoNothing, RemoteAction.KeepOriginal)) {
            assertTrue(runner.available(action))
            runner.run(action)
        }
        assertEquals(emptyList<Intent>(), started)
        assertEquals(emptyList<String>(), messages)
    }

    @Test
    fun `only the functions this TV accepts are listed, in order`() = runTest {
        val runner = runner()
        assertEquals(listOf(use(TvFunction.PLAY_PAUSE), use(TvFunction.MUTE)), runner.functions(emptyList()))
        install("com.private", exported = false, filter = IntentFilter(Settings.ACTION_SETTINGS))
        assertFalse(runner.available(use(TvFunction.SETTINGS)))
        install("com.settings", filter = IntentFilter(Settings.ACTION_SETTINGS))
        install("com.tv", filter = IntentFilter(VIEW_INPUTS))
        install("com.channels", filter = view(CHANNEL, TvContract.Programs.CONTENT_TYPE))
        install("com.assistant", filter = IntentFilter(Intent.ACTION_ASSIST))
        val service = Robolectric.setupService(LockingService::class.java)
        shadowOf(service).setSystemActions(listOf(AccessibilityAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, null)))
        sleep.connect(service)
        val declared = ready(antenna, port2, port1, console)
        sources.value = declared
        assertEquals(
            listOf(use(TvFunction.SETTINGS), use(TvFunction.SOURCES), RemoteAction.OpenInput(port1.id), RemoteAction.OpenInput(port2.id), use(TvFunction.LIVE_TV),
                use(TvFunction.SLEEP), use(TvFunction.PLAY_PAUSE), use(TvFunction.MUTE), use(TvFunction.ASSISTANT)),
            runner.functions(declared.sources),
        )
    }

    @Test
    fun `each change of an input or of sleep names the action it concerns`() = runTest {
        val runner = runner()
        val gone = RemoteAction.OpenInput("tv/.Hdmi/HW7")
        assertTrue(runner.available(gone))
        val changes = mutableListOf<RemoteAction>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { runner.changes.toList(changes) }
        fun seen() = changes.toSet().also { changes.clear() }
        assertEquals(setOf(use(TvFunction.SLEEP)), seen())
        sources.value = ready(port1)
        assertEquals(setOf(gone), seen())
        sources.value = ready(port1, port2)
        assertEquals(setOf(RemoteAction.OpenInput(port2.id)), seen())
        sources.value = ready()
        assertEquals(setOf(RemoteAction.OpenInput(port1.id), RemoteAction.OpenInput(port2.id), use(TvFunction.SOURCES)), seen())
        val service = Robolectric.setupService(LockingService::class.java)
        shadowOf(service).setSystemActions(listOf(AccessibilityAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, null)))
        sleep.connect(service)
        assertEquals(setOf(use(TvFunction.SLEEP)), seen())
    }

    @Test
    fun `the manifest makes visible every app an action opens and the services that name the inputs or hear a search`() {
        val queries = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml")).getElementsByTagName("queries").item(0) as Element
        fun Element.values(tag: String, attribute: String) = getElementsByTagName(tag).let { found -> List(found.length) { (found.item(it) as Element).getAttribute(attribute) } }
        val actions = queries.values("action", "android:name")
        val expected = listOf(Settings.ACTION_SETTINGS, VIEW_INPUTS, Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST, TvInputService.SERVICE_INTERFACE, RecognitionService.SERVICE_INTERFACE)
        assertEquals(emptyList<String>(), expected - actions.toSet())
        val types = listOf(TvContract.Programs.CONTENT_TYPE, TvContract.Channels.CONTENT_TYPE, CHANNEL)
        assertEquals(emptyList<String>(), types - queries.values("data", "android:mimeType").toSet())
    }

    @Test
    fun `an input is never named by its id in a message`() = runTest {
        val runner = runner()
        runner.run(RemoteAction.OpenInput(port1.id))
        assertRefused("Choix de la source")
        sources.value = ready(port1.copy(name = null))
        runner.run(RemoteAction.OpenInput(port1.id))
        assertRefused("HDMI 1")
    }

    private companion object {
        const val VIEW_INPUTS = "com.android.tv.action.VIEW_INPUTS"
        const val CHANNEL = "vnd.android.cursor.item/channel"
    }
}
