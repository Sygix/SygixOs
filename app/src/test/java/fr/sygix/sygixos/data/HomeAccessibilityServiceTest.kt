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
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.TvFunction
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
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

@RunWith(RobolectricTestRunner::class)
class HomeAccessibilityServiceTest {
    private val app = RuntimeEnvironment.getApplication() as SygixOsApp
    private val system = FakeSystem()
    private val controller = Robolectric.buildService(HomeAccessibilityService::class.java).create()
    private val service = controller.get()

    private fun connect() {
        system.connect(checkNotNull(service.onBind(Intent())))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun shownMessages(): List<String> =
        Shadow.extract<ShadowWindowManagerImpl>(service.getSystemService(WindowManager::class.java)).views.map { (it as TextView).text.toString() }

    private fun send(action: Int, keyCode: Int, repeatCount: Int = 0): Boolean {
        val time = SystemClock.uptimeMillis()
        val event = KeyEvent(time, time, action, keyCode, repeatCount, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)
        return system.send(event).also { shadowOf(Looper.getMainLooper()).idle() }
    }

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

    private class FakeSystem : InvocationHandler {
        var info = AccessibilityServiceInfo()
        var onAnswer: () -> Unit = {}
        private val answers = mutableListOf<Boolean>()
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

        fun send(event: KeyEvent): Boolean {
            clientType.getMethod("onKeyEvent", KeyEvent::class.java, Int::class.javaPrimitiveType).invoke(client, event, answers.size)
            shadowOf(Looper.getMainLooper()).idle()
            return answers.last()
        }

        override fun invoke(proxy: Any?, method: Method, arguments: Array<out Any?>?): Any? {
            when (method.name) {
                "getServiceInfo" -> return info
                "setServiceInfo" -> info = arguments!![0] as AccessibilityServiceInfo
                "setOnKeyEventResult" -> {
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
