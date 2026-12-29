/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.widget.TextView
import fr.sygix.sygixos.R
import fr.sygix.sygixos.TestSygixOsApp
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteDecision
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.holdUntilItWaits
import fr.sygix.sygixos.model.HomeScreenSnapshot
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowToast
import org.robolectric.shadows.ShadowWindowManagerImpl
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
class HomeAccessibilityServiceTest {
    private val app = RuntimeEnvironment.getApplication() as TestSygixOsApp
    private val system = FakeSystem()
    private val controller = Robolectric.buildService(HomeAccessibilityService::class.java).create()
    private val service = controller.get()
    private val keys get() = shadowOf(app.graph.keyThread.looper)

    private fun connect() {
        bind()
        settle()
    }

    private fun bind() {
        system.connect(checkNotNull(service.onBind(Intent())))
        keys.idle()
    }

    private fun settle() {
        keys.idle()
        shadowOf(Looper.getMainLooper()).idle()
        keys.idle()
    }

    private fun event(action: Int, keyCode: Int, repeatCount: Int = 0): KeyEvent {
        val time = SystemClock.uptimeMillis()
        return KeyEvent(time, time, action, keyCode, repeatCount, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)
    }

    private fun answer(action: Int, keyCode: Int, repeatCount: Int = 0): Boolean {
        system.send(event(action, keyCode, repeatCount))
        keys.idle()
        return system.answers.last()
    }

    private fun answers(keyCode: Int) = listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).map { answer(it, keyCode) }

    private fun shownMessages(): List<String> =
        Shadow.extract<ShadowWindowManagerImpl>(service.getSystemService(WindowManager::class.java)).views.map { (it as TextView).text.toString() }

    private fun send(action: Int, keyCode: Int, repeatCount: Int = 0): Boolean = answer(action, keyCode, repeatCount).also { settle() }

    @Test
    fun `the service asks for the keys at each connection and opens SygixOs on Home`() {
        connect()
        assertTrue(app.graph.accessibilityConnection.connected.value)
        assertTrue(system.filtersKeys)
        assertTrue(send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME))
        assertEquals(null, shadowOf(app).nextStartedActivity)
        assertTrue(send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_HOME))
        assertFalse(app.graph.launcherIntents.isForegroundHome(checkNotNull(shadowOf(app).nextStartedActivity)))

        service.onUnbind(Intent())
        assertFalse(app.graph.accessibilityConnection.connected.value)
        system.info.flags = 0
        connect()
        assertTrue(system.filtersKeys)
    }

    @Test
    fun `a repeat without its press is left to the TV`() {
        connect()
        assertFalse(send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME, repeatCount = 1))
        assertFalse(send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_HOME))
        assertEquals(null, shadowOf(app).nextStartedActivity)
    }

    @Test
    fun `a disconnected service takes no key`() {
        connect()
        assertFalse(send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        service.onUnbind(Intent())
        assertFalse(send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME))
        assertFalse(send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_HOME))
        assertEquals(null, shadowOf(app).nextStartedActivity)
    }

    @Test
    fun `sleep is offered while the connected service announces it`() {
        val sleep = app.graph.sleepControl
        connect()
        assertFalse(sleep.available.value)
        shadowOf(service).setSystemActions(listOf(AccessibilityAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, null)))
        service.onSystemActionsChanged()
        settle()
        assertTrue(sleep.available.value)
        service.onUnbind(Intent())
        assertFalse(sleep.available.value)
        connect()
        assertTrue(sleep.available.value)
    }

    @Test
    fun `messages use a window of the connected service`() {
        app.graph.remoteMessages.showMessage("before")
        assertEquals("before", ShadowToast.getTextOfLatestToast())
        connect()
        app.graph.remoteMessages.showMessage("connected")
        assertEquals(1, ShadowToast.shownToastCount())
        assertEquals(listOf("connected"), shownMessages())
        service.onUnbind(Intent())
        assertTrue(shownMessages().isEmpty())
    }

    @Test
    fun `an action that fails is reported in the window of the connected service`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            connect()
            app.graph.remoteActions.run(RemoteAction.UseTv(TvFunction.ASSISTANT))
            assertEquals(listOf(app.getString(R.string.upnext_open_error, app.getString(R.string.tv_function_assistant))), shownMessages())
            assertEquals(0, ShadowToast.shownToastCount())
            service.onUnbind(Intent())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `Android gets its answer before SygixOs opens`() {
        val openedAtAnswer = mutableListOf<Boolean>()
        system.onAnswer = { openedAtAnswer += shadowOf(app).peekNextStartedActivity() != null }
        connect()
        send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME)
        send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_HOME)
        assertNotNull(shadowOf(app).nextStartedActivity)
        assertEquals(listOf(false, false), openedAtAnswer)
    }

    @Test
    fun `every answer leaves while the screen thread is busy`() = runBlocking<Unit> {
        val key = checkNotNull(RemoteKey.of(KeyEvent.KEYCODE_SETTINGS))
        app.shizukuApi = FakeShizukuApi()
        bind()
        assertEquals(listOf(false, false), answers(KeyEvent.KEYCODE_DPAD_DOWN))
        app.graph.remoteButtonStore.choose(key, RemoteAction.DoNothing)
        app.graph.remoteButtons.state.first { it?.decisions?.get(key) == RemoteDecision.Run(RemoteAction.DoNothing) }
        app.graph.remoteKeysLink.state.first { it == RemoteKeysState.CONNECTED }

        assertEquals(listOf(true, true), answers(KeyEvent.KEYCODE_SETTINGS))
        assertEquals(listOf(true, true), answers(KeyEvent.KEYCODE_HOME))
        assertEquals(null, shadowOf(app).peekNextStartedActivity())
        assertFalse(app.graph.accessibilityConnection.connected.value)

        settle()
        assertNotNull(shadowOf(app).nextStartedActivity)
        assertTrue(app.graph.accessibilityConnection.connected.value)
        assertEquals(setOf(app.graph.keyThread.looper.thread), system.callers)
    }

    @Test
    fun `filtering pauses and resumes on the thread of the keys`() = runBlocking<Unit> {
        val key = checkNotNull(RemoteKey.of(KeyEvent.KEYCODE_SETTINGS))
        app.shizukuApi = FakeShizukuApi()
        app.home = HomeScreenSnapshot(effective = true)
        bind()
        system.filtering.first { !it }
        app.graph.remoteButtonStore.choose(key, RemoteAction.DoNothing)
        system.filtering.first { it }
        assertEquals(listOf(true, true), answers(KeyEvent.KEYCODE_SETTINGS))
        assertEquals(setOf(app.graph.keyThread.looper.thread), system.callers)
    }

    @Test
    fun `a service that ends while the screen thread is busy stays disconnected`() {
        bind()
        service.onUnbind(Intent())
        settle()
        assertFalse(app.graph.accessibilityConnection.connected.value)
        app.graph.remoteMessages.showMessage("ended")
        assertEquals("ended", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a version of Android that calls the service on the screen thread still gets its answers`() {
        fun call(name: String, vararg values: ClassParameter<*>): Any? = ReflectionHelpers.callInstanceMethod(service, name, *values)
        fun answer(action: Int) = call("onKeyEvent", ClassParameter.from(KeyEvent::class.java, event(action, KeyEvent.KEYCODE_HOME)))
        call("onServiceConnected")
        assertEquals(listOf<Any?>(true, true), listOf(answer(KeyEvent.ACTION_DOWN), answer(KeyEvent.ACTION_UP)))
        settle()
        assertTrue(app.graph.accessibilityConnection.connected.value)
        assertNotNull(shadowOf(app).nextStartedActivity)
        service.onUnbind(Intent())
        assertEquals(false, answer(KeyEvent.ACTION_DOWN))
    }

    @Test
    fun `closing the graph waits for a slow thread of the keys and leaves no receiver`() {
        val followed = listOf(Intent.ACTION_LOCALE_CHANGED, Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON)
        fun received() = shadowOf(app).registeredReceivers.flatMap { it.intentFilter.actionsIterator().asSequence() }.filter { it in followed }.sorted()
        val before = received()
        connect()
        assertEquals((before + followed).sorted(), received())
        val closed = AtomicBoolean()
        val closing = Thread.currentThread()
        app.graph.keyThread.run { closing.holdUntilItWaits(closed) }
        app.graph.close()
        val left = received()
        closed.set(true)
        assertEquals(before, left)
        assertFalse(app.graph.keyThread.looper.thread.isAlive)
    }

    private class FakeSystem : InvocationHandler {
        @Volatile var info = AccessibilityServiceInfo()
        val filtering = MutableStateFlow(true)
        var onAnswer: () -> Unit = {}
        val answers = CopyOnWriteArrayList<Boolean>()
        val callers = CopyOnWriteArraySet<Thread>()
        private var client: Any? = null
        private val connectionType = Class.forName("android.accessibilityservice.IAccessibilityServiceConnection")
        private val clientType = Class.forName("android.accessibilityservice.IAccessibilityServiceClient")

        val filtersKeys get() = info.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0

        fun connect(binder: IBinder) {
            client = Class.forName("android.accessibilityservice.IAccessibilityServiceClient\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            val connection = Proxy.newProxyInstance(connectionType.classLoader, arrayOf(connectionType), this)
            clientType.getMethod("init", connectionType, Int::class.javaPrimitiveType, IBinder::class.java)
                .invoke(client, connection, 1, Binder())
        }

        fun send(event: KeyEvent) {
            clientType.getMethod("onKeyEvent", KeyEvent::class.java, Int::class.javaPrimitiveType).invoke(client, event, answers.size)
        }

        override fun invoke(proxy: Any?, method: Method, arguments: Array<out Any?>?): Any? {
            when (method.name) {
                "getServiceInfo" -> return info
                "setServiceInfo" -> {
                    callers += Thread.currentThread()
                    info = arguments!![0] as AccessibilityServiceInfo
                    filtering.value = filtersKeys
                }
                "setOnKeyEventResult" -> {
                    callers += Thread.currentThread()
                    answers += arguments!![0] as Boolean
                    onAnswer()
                }
            }
            return when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                else -> null
            }
        }
    }
}
