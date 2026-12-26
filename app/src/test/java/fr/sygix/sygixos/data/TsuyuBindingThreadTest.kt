/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.IRemoteKeys
import fr.sygix.sygixos.IRemoteKeysListener
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.domain.RemoteKeysState
import fr.sygix.sygixos.holdUntilItWaits
import fr.sygix.sygixos.model.AdbAccessState
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import moe.shizuku.server.IShizukuApplication
import moe.shizuku.server.IShizukuService
import moe.shizuku.server.IShizukuServiceConnection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuApiConstants

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TsuyuBindingThreadTest {
    private class Keys : IRemoteKeys.Stub() {
        override fun start(listener: IRemoteKeysListener?) = true
        override fun setFiltering(active: Boolean) = Unit
        override fun destroy() = Unit
    }

    private class Server : IShizukuService.Stub(), IShizukuService by IShizukuService.Default() {
        val calls = mutableListOf<Pair<String, Boolean>>()
        private var connections = emptyList<IShizukuServiceConnection>()

        override fun asBinder(): IBinder = this

        override fun attachApplication(application: IShizukuApplication, args: Bundle?) = application.bindApplication(Bundle().apply {
            putInt(ShizukuApiConstants.BIND_APPLICATION_SERVER_VERSION, 13)
            putBoolean(ShizukuApiConstants.BIND_APPLICATION_PERMISSION_GRANTED, true)
        })

        override fun addUserService(connection: IShizukuServiceConnection, args: Bundle?): Int {
            record("bind")
            connections += connection
            connection.connected(Keys())
            return 0
        }

        override fun removeUserService(connection: IShizukuServiceConnection?, args: Bundle?): Int {
            record("unbind")
            connections.forEach { it.died() }
            connections = emptyList()
            return 0
        }

        private fun record(call: String) {
            calls += call to Looper.getMainLooper().isCurrentThread
        }
    }

    private val elsewhere = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) = thread { block.run() }.join()
    }
    private val app = ApplicationProvider.getApplicationContext<SygixOsApp>()
    private val server = Server()
    private val api = AndroidShizukuApi(app)

    @Before fun startTsuyu() = Shizuku.onBinderReceived(server, app.packageName)

    @After fun stopTsuyu() {
        Shizuku.onBinderReceived(null, null)
        deliver()
    }

    private fun deliver() = shadowOf(Looper.getMainLooper()).idle()

    private fun TestScope.settle() {
        runCurrent()
        deliver()
        runCurrent()
    }

    @Test fun operationsAreNeverBoundOrUnboundOnTheMainThread() = runTest {
        val access = TsuyuAccess(api, elsewhere, io = elsewhere)
        repeat(2) {
            val connected = async(UnconfinedTestDispatcher(testScheduler)) { access.connect() }
            settle()
            assertTrue(connected.await().isSuccess)
            access.close()
            settle()
            assertEquals(AdbAccessState.LOST, access.state.value)
        }
        assertEquals(listOf("bind" to false, "unbind" to false, "bind" to false, "unbind" to false), server.calls)
    }

    @Test fun keysAreNeverBoundOrUnboundOnTheMainThread() = runTest {
        val link = RemoteKeysLink(api, elsewhere)
        link.start()
        settle()
        assertEquals(RemoteKeysState.CONNECTED, link.state.value)
        link.stop()
        settle()
        assertEquals(listOf("bind" to false, "unbind" to false), server.calls)
    }

    @Test fun aClosedApplicationReleasesTheKeysAndNeverBindsThemAgain() {
        app.graph.remoteKeysLink.start()
        settleApplication()
        assertEquals(RemoteKeysState.CONNECTED, app.graph.remoteKeysLink.state.value)
        app.onTerminate()
        settleApplication()
        assertEquals(RemoteKeysState.DISCONNECTED, app.graph.remoteKeysLink.state.value)
        stopTsuyu()
        startTsuyu()
        settleApplication()
        assertEquals(listOf("bind" to false, "unbind" to false), server.calls)
    }

    @Test fun closingTheGraphWaitsForASlowReleaseOfTheKeys() {
        app.graph.remoteKeysLink.start()
        settleApplication()
        val closed = AtomicBoolean()
        val closing = Thread.currentThread()
        app.graph.tsuyuBindings.dispatch(EmptyCoroutineContext) { closing.holdUntilItWaits(closed) }
        app.graph.close()
        val calls = server.calls.toList()
        closed.set(true)
        assertEquals(listOf("bind" to false, "unbind" to false), calls)
    }

    private fun settleApplication() = repeat(3) {
        runBlocking(app.graph.tsuyuBindings) { }
        deliver()
    }
}
