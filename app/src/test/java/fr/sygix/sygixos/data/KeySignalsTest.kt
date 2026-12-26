/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.hardware.input.InputManager
import android.os.Looper
import android.view.InputDevice
import fr.sygix.sygixos.domain.KnownKeys
import fr.sygix.sygixos.domain.PackageState
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.InputDeviceBuilder
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
class KeySignalsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `a package is active, disabled, absent when it is declared, and unknown otherwise`() {
        val packages = shadowOf(context.packageManager)
        fun install(name: String, enabled: Boolean) = packages.installPackage(
            PackageInfo().apply {
                packageName = name
                applicationInfo = ApplicationInfo().apply { packageName = name; this.enabled = enabled }
            },
        )
        val (active, disabled, absent) = KnownKeys.packages.toList()
        install(active, enabled = true)
        install(disabled, enabled = false)
        val states = PackageStates(context.packageManager)
        assertEquals(PackageState.ACTIVE, states.read(active))
        assertEquals(PackageState.DISABLED, states.read(disabled))
        assertEquals(PackageState.ABSENT, states.read(absent))
        assertEquals(PackageState.UNKNOWN, states.read("com.example.undeclared"))
    }

    @Test
    fun `every package whose absence is used is declared in the manifest`() {
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val nodes = (manifest.getElementsByTagName("queries").item(0) as Element).getElementsByTagName("package")
        val declared = (0 until nodes.length).map { (nodes.item(it) as Element).getAttribute("android:name") }
        assertEquals(emptySet<String>(), KnownKeys.packages - declared.toSet())
    }

    @Test
    fun `gamepads are followed, and a remote with a joystick is not one`() = runTest {
        val manager = context.getSystemService(InputManager::class.java)
        val devices = shadowOf(manager)
        fun device(id: Int, sources: Int) = InputDeviceBuilder.newBuilder().setId(id).setName("Device $id").setSources(sources).build()
        devices.addInputDevice(device(11, InputDevice.SOURCE_KEYBOARD or InputDevice.SOURCE_JOYSTICK))
        val published = mutableListOf<Set<Int>>()
        val watching = launch { manager.gamepads().toList(published) }
        runCurrent()
        announceDevices(11, 12)
        devices.addInputDevice(device(12, InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK))
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        announceDevices(11)
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        assertEquals(listOf(emptySet(), setOf(12), emptySet()), published)
        watching.cancelAndJoin()
    }

    private fun announceDevices(vararg ids: Int) {
        val global = Class.forName("android.hardware.input.InputManagerGlobal")
        global.getDeclaredMethod("onInputDevicesChanged", IntArray::class.java).apply { isAccessible = true }
            .invoke(global.getMethod("getInstance").invoke(null), ids.flatMap { listOf(it, 1) }.toIntArray())
    }

    @Test
    fun `a system broadcast is followed only while it is needed`() = runTest {
        var received = 0
        val watching = launch { context.broadcasts(Intent.ACTION_SCREEN_ON).collect { received++ } }
        runCurrent()
        context.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        assertEquals(1, received)
        watching.cancelAndJoin()
        assertTrue(shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers.none { it.intentFilter.hasAction(Intent.ACTION_SCREEN_ON) })
    }
}
