/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.res.Configuration
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import fr.sygix.sygixos.domain.TvInput
import fr.sygix.sygixos.domain.tvSources
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl

@RunWith(RobolectricTestRunner::class)
class TvSourcesTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val hdmi1 = TvInput("tv/.Hdmi/HW1", hdmi = true, name = "HDMI 1")
    private val hdmi2 = TvInput("tv/.Hdmi/HW2", hdmi = true, name = "HDMI 2")
    private val port1 = input("tv/.Hdmi/HW1", TvInputInfo.TYPE_HDMI, "HDMI 1")
    private val port2 = input("tv/.Hdmi/HW2", TvInputInfo.TYPE_HDMI, "HDMI 2")
    private val states = mutableListOf<TvSourcesState>()

    private fun ready(vararg inputs: TvInput, liveTv: Boolean = false) = TvSourcesState.Ready(liveTv, tvSources(inputs.toList()))

    private fun TestScope.watch(sources: TvSources) = backgroundScope.launch { sources.state.toList(states) }.also { runCurrent() }

    private fun TestScope.sources(changes: Flow<Unit> = emptyFlow(), liveTv: Boolean = false, read: () -> List<TvInput>) =
        TvSources(read, changes, { liveTv }, virtualQueries())

    @Test
    fun `the inputs follow the loading state, with live TV only when the TV has it`() = runTest {
        watch(sources(liveTv = true) { listOf(hdmi2, hdmi1) })
        assertEquals(listOf(TvSourcesState.Loading, ready(hdmi1, hdmi2, liveTv = true)), states)
    }

    @Test
    fun `a TV without inputs gives an empty list`() = runTest {
        watch(sources { emptyList() })
        assertEquals(listOf(TvSourcesState.Loading, TvSourcesState.Ready(liveTv = false, sources = emptyList())), states)
    }

    @Test
    fun `a failed read is reported and can be tried again`() = runTest {
        var failing = true
        val sources = sources { if (failing) throw SecurityException() else listOf(hdmi1) }
        watch(sources).cancelAndJoin()
        failing = false
        watch(sources)
        assertEquals(listOf(TvSourcesState.Loading, TvSourcesState.Failed, TvSourcesState.Loading, ready(hdmi1)), states)
    }

    @Test
    fun `a read longer than three seconds fails without waiting for its end`() = runTest {
        val entered = CountDownLatch(1)
        val released = CountDownLatch(1)
        val sources = TvSources({ entered.countDown(); released.await(); emptyList() }, emptyFlow(), { false }, blockingQueries())
        try {
            watch(sources)
            assertTrue(entered.await(30, TimeUnit.SECONDS))
            advanceTimeBy(2_999)
            runCurrent()
            assertEquals(listOf<TvSourcesState>(TvSourcesState.Loading), states)
            advanceTimeBy(2)
            runCurrent()
            assertEquals(listOf(TvSourcesState.Loading, TvSourcesState.Failed), states)
        } finally {
            released.countDown()
        }
    }

    @Test
    fun `the inputs are read while every image thread is blocked`() = runBlocking {
        val threads = 6
        val entered = CountDownLatch(threads)
        val released = CountDownLatch(1)
        try {
            repeat(threads) { ArtworkExecutors.Shared.workers.execute { entered.countDown(); released.await() } }
            assertTrue(entered.await(30, TimeUnit.SECONDS))
            assertEquals(ready(), withTimeout(30_000) { TvSources(context) { false }.state.first { it != TvSourcesState.Loading } })
        } finally {
            released.countDown()
        }
    }

    @Test
    fun `the list follows the changes of the TV and survives a failed update`() = runTest {
        val changes = MutableSharedFlow<Unit>()
        var read = { listOf(hdmi1, hdmi2) }
        watch(sources(changes) { read() })
        suspend fun changeTo(next: () -> List<TvInput>) {
            read = next
            changes.emit(Unit)
            runCurrent()
        }
        changeTo { listOf(hdmi2, hdmi1) }
        changeTo { throw SecurityException() }
        changeTo { listOf(hdmi2) }
        assertEquals(listOf(TvSourcesState.Loading, ready(hdmi1, hdmi2), ready(hdmi2)), states)
    }

    @Test
    fun `an update replaces a failed read`() = runTest {
        val changes = MutableSharedFlow<Unit>()
        var failing = true
        watch(sources(changes) { if (failing) throw SecurityException() else listOf(hdmi1) })
        failing = false
        changes.emit(Unit)
        runCurrent()
        assertEquals(listOf(TvSourcesState.Loading, TvSourcesState.Failed, ready(hdmi1)), states)
    }

    @Test
    fun `a TV without input service has no source`() = runTest {
        watch(androidSources())
        assertEquals(listOf(TvSourcesState.Loading, ready()), states)
    }

    @Test
    fun `physical inputs are read from Android and followed until the list is closed`() = runTest {
        val tuner = input("tv/.Tuner", TvInputInfo.TYPE_TUNER, "Channels")
        val service = tvInputs(tuner, input("tv/.Av/HW3", TvInputInfo.TYPE_COMPOSITE, "AV"), port1)
        val watching = watch(androidSources())
        assertEquals(listOf("HDMI 1" to null, "AV" to null), rows())
        assertEquals(1, service.callbacks)

        service.inputs += input("tv/.Hdmi/HDMI100004", TvInputInfo.TYPE_HDMI, "Player", parent = port1.id)
        service.notifyAdded("tv/.Hdmi/HDMI100004")
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        assertEquals(listOf("Player" to "HDMI 1", "AV" to null), rows())

        watching.cancelAndJoin()
        runCurrent()
        assertEquals(0, service.callbacks)
    }

    @Test
    fun `an unnamed input is labelled in the language of the interface, never with its id`() {
        val sources = tvSources(listOf(hdmi1.copy(name = null), hdmi2, TvInput("tv/.Av/HW3", hdmi = false)))
        fun labels(language: String) = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale(language)) })
            .let { localized -> sources.map { it.label(localized.resources) } }
        assertEquals(listOf("HDMI 1", "HDMI 2", "Source 1"), labels("fr"))
        assertEquals(listOf("HDMI 1", "HDMI 2", "Quelle 1"), labels("de"))
    }

    @Test
    fun `a renamed input is followed by its port, numbered when the TV leaves the port unnamed`() {
        val unnamed = hdmi1.copy(name = null)
        val av = TvInput("tv/.Av/HW3", hdmi = false, customName = "Magnétoscope")
        fun port(vararg inputs: TvInput) = tvSources(inputs.toList()).map { it.port(context.resources) }
        assertEquals(listOf("HDMI 1", "HDMI 2"), port(unnamed.copy(customName = "Console"), hdmi2.copy(customName = "Barre de son")))
        assertEquals(listOf("HDMI 1"), port(unnamed, TvInput("tv/.Hdmi/HDMI100004", hdmi = true, portId = unnamed.id, name = "Player")))
        assertEquals(listOf(null, null), port(unnamed.copy(customName = "HDMI 1"), hdmi2))
        assertEquals(listOf(null, "AV"), port(av, av.copy(id = "tv/.Av/HW4", name = "AV")))
    }

    @Test
    fun `inputs hidden or named by the user in the TV are followed`() = runTest {
        tvInputs(port1, port2)
        userSetting("tv_input_hidden_inputs", Uri.encode(port2.id))
        watch(androidSources())
        assertEquals(listOf("HDMI 1" to null), rows())

        userSetting("tv_input_hidden_inputs", "")
        advanceTimeBy(501)
        runCurrent()
        assertEquals(listOf("HDMI 1" to null, "HDMI 2" to null), rows())

        userSetting("tv_input_custom_labels", "${Uri.encode(port1.id)},${Uri.encode("Living room")}")
        advanceTimeBy(501)
        runCurrent()
        assertEquals(listOf("Living room" to "HDMI 1", "HDMI 2" to null), rows())
    }

    private fun TestScope.androidSources() =
        TvSources(AndroidTvInputs(context, StandardTestDispatcher(testScheduler)), { false }, virtualQueries())

    private fun tvInputs(vararg inputs: TvInputInfo) = FakeTvInputService(inputs.toList()).also {
        Shadow.extract<ShadowContextImpl>(RuntimeEnvironment.getApplication().baseContext).setSystemService(Context.TV_INPUT_SERVICE, it.manager)
    }

    private fun rows() = (states.last() as TvSourcesState.Ready).sources.map { it.label(context.resources) to it.port(context.resources) }

    private fun userSetting(name: String, value: String) {
        Settings.Secure.putString(context.contentResolver, name, value)
        context.contentResolver.notifyChange(Settings.Secure.getUriFor(name), null)
    }

    private fun input(id: String, type: Int, label: String, parent: String? = null): TvInputInfo {
        val constructor = TvInputInfo::class.java.declaredConstructors.single { it.parameterCount == 18 }.apply { isAccessible = true }
        return constructor.newInstance(
            null, id, type, true, label, 0, null, null, null, null, false, false, 0, null, false, 0, parent, null,
        ) as TvInputInfo
    }

    private class FakeTvInputService(var inputs: List<TvInputInfo>) {
        private var callback: Any? = null
        val manager: TvInputManager = manager()

        val callbacks: Int
            get() = TvInputManager::class.java.getDeclaredField("mCallbackRecords").apply { isAccessible = true }
                .let { it.get(manager) as List<*> }.size

        fun notifyAdded(id: String) {
            Class.forName("android.media.tv.ITvInputManagerCallback").getMethod("onInputAdded", String::class.java).invoke(callback, id)
        }

        private fun manager(): TvInputManager {
            val service = Class.forName("android.media.tv.ITvInputManager")
            val answers = InvocationHandler { _, method, arguments ->
                when (method.name) {
                    "getTvInputList" -> inputs
                    "getTvInputState" -> TvInputManager.INPUT_STATE_CONNECTED
                    "registerCallback" -> null.also { callback = arguments[0] }
                    else -> error("Unexpected call: ${method.name}")
                }
            }
            val proxy = Proxy.newProxyInstance(service.classLoader, arrayOf(service), answers)
            return TvInputManager::class.java.getDeclaredConstructor(service, Int::class.javaPrimitiveType)
                .apply { isAccessible = true }.newInstance(proxy, 0)
        }
    }
}
