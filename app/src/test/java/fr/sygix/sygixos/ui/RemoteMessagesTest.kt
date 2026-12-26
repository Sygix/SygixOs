/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class RemoteMessagesTest {
    private class Windows(private val manager: WindowManager) : WindowManager by manager {
        val shown = linkedMapOf<View, WindowManager.LayoutParams>()
        var refused = false

        override fun addView(view: View, params: android.view.ViewGroup.LayoutParams) {
            if (refused) throw WindowManager.BadTokenException()
            shown[view] = params as WindowManager.LayoutParams
        }

        override fun removeViewImmediate(view: View) {
            checkNotNull(shown.remove(view))
        }
    }

    private class Service(context: Context, private val windows: Windows) : ContextWrapper(context) {
        override fun getSystemService(name: String): Any? =
            if (name == WINDOW_SERVICE) windows else super.getSystemService(name)
    }

    private val app: Application = RuntimeEnvironment.getApplication()
    private val windows = Windows(app.getSystemService(WindowManager::class.java))
    private val service = Service(app, windows)

    private fun TestScope.messages() = RemoteMessages(app, backgroundScope)

    private fun texts() = windows.shown.keys.map { (it as TextView).text.toString() }

    @Test
    fun `the service shows the message over any app without taking the focus`() = runTest {
        messages().apply { attach(service) }.showMessage("first")
        assertEquals(listOf("first"), texts())
        val params = windows.shown.values.single()
        assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, params.type)
        val untouched = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        assertEquals(untouched, params.flags and untouched)
        assertEquals(Gravity.BOTTOM, params.gravity and Gravity.VERTICAL_GRAVITY_MASK)
        assertEquals(0, ShadowToast.shownToastCount())
    }

    @Test
    fun `a message leaves after three and a half seconds, counted again for the next one`() = runTest {
        val messages = messages().apply { attach(service) }
        messages.showMessage("first")
        advanceTimeBy(3_000)
        messages.showMessage("second")
        assertEquals(listOf("second"), texts())
        advanceTimeBy(3_499)
        assertEquals(listOf("second"), texts())
        advanceTimeBy(2)
        assertTrue(windows.shown.isEmpty())
    }

    @Test
    fun `a disconnected service leaves no window and the next message is a Toast`() = runTest {
        val messages = messages().apply { attach(service) }
        messages.showMessage("first")
        messages.detach()
        assertTrue(windows.shown.isEmpty())
        messages.showMessage("second")
        assertTrue(windows.shown.isEmpty())
        assertEquals("second", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a window refused by the TV becomes a Toast, replaced by the next message`() = runTest {
        val messages = messages().apply { attach(service) }
        windows.refused = true
        messages.showMessage("first")
        assertEquals("first", ShadowToast.getTextOfLatestToast())
        val toast = ShadowToast.getLatestToast()
        windows.refused = false
        messages.showMessage("second")
        assertTrue(shadowOf(toast).isCancelled)
        assertEquals(listOf("second"), texts())
    }
}
