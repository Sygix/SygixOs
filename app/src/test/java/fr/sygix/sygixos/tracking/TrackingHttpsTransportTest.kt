/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.Timeout
import okio.buffer
import org.junit.Assert.*
import org.junit.Test

class TrackingHttpsTransportTest {
    @get:org.junit.Rule val guard = fr.sygix.sygixos.StuckTestGuard()

    @Test fun jsonMutationsPreserveTheBodyAndPaginationResponseHeaders() = runTest {
        val payload = """{"episodes":[]}"""
        val transport = TrackingHttpsTransport(Call.Factory { request ->
            assertEquals("POST", request.method)
            assertEquals("application/json", request.body?.contentType()?.toString()?.substringBefore(';'))
            val buffer = Buffer()
            request.body!!.writeTo(buffer)
            assertEquals(payload, buffer.readUtf8())
            TestCall(request) { call, callback -> callback.onResponse(call,
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("Fixture")
                    .header("X-Pagination-Page-Count", "2").body("[]".toResponseBody("application/json".toMediaType())).build()) }
        }, dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        val response = transport.execute(TrackingRequest("https://api.trakt.tv/sync/history", "POST", jsonBody = payload))
        assertEquals("2", response.headers.entries.single().value)
    }

    @Test fun successfulJsonArraysAreNotRetriedAsMalformedObjects() = runTest {
        var reads = 0
        val transport = BoundedTrackingTransport({ testScheduler.currentTime }, TrackingTransport {
            reads++
            TrackingResponse(200, "[]")
        })
        assertEquals("[]", transport.execute(TrackingRequest("https://api.trakt.tv/sync/watchlist", headers = mapOf("Accept" to "application/json"))).body)
        assertEquals(1, reads)
    }

    @Test fun oversizedResponseIsRejectedAndItsBodyIsClosed() = runTest {
        val closed = AtomicBoolean()
        val source = object : ForwardingSource(Buffer().write(ByteArray(64))) {
            override fun close() { closed.set(true); super.close() }
        }.buffer()
        val body = object : ResponseBody() {
            override fun contentType(): MediaType? = null
            override fun contentLength() = 64L
            override fun source() = source
        }
        val transport = TrackingHttpsTransport(Call.Factory { request ->
            TestCall(request) { call, callback -> callback.onResponse(call,
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("Fixture").body(body).build()) }
        }, clock = { 0 }, dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        try { transport.execute(TrackingRequest("https://api.betaseries.com/fixture", maxBytes = 32)); fail() }
        catch (error: TrackingException) { assertEquals(TrackingFailure.PROTOCOL, error.failure) }
        assertTrue(closed.get())
    }

    @Test fun cancellationCancelsTheUnderlyingCallWithoutWaitingForAResponse() = runTest {
        val started = CompletableDeferred<Call>()
        val transport = TrackingHttpsTransport(Call.Factory { request -> TestCall(request) { call, _ -> started.complete(call) } }, clock = { 0 }, dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        val job = launch { transport.execute(TrackingRequest("https://api.betaseries.com/fixture")) }
        val call = started.await()
        job.cancelAndJoin()
        assertTrue(call.isCanceled())
    }

    @Test fun departureAuthorizationIsCheckedAtTheActualEnqueueBoundary() = runTest {
        var invalidated = false
        var enqueued = false
        val transport = TrackingHttpsTransport(Call.Factory { request ->
            invalidated = true
            TestCall(request) { _, _ -> enqueued = true }
        }, dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        val authorization = TrackingRequestAuthorization({ true }, { dispatch ->
            if (invalidated) throw TrackingSessionChangedException()
            dispatch()
        })
        try {
            kotlinx.coroutines.withContext(authorization) { transport.execute(TrackingRequest("https://api.betaseries.com/fixture", "POST")) }
            fail()
        } catch (_: TrackingSessionChangedException) { }
        assertFalse(enqueued)
    }

    @Test fun transportFailureKeepsItsUnderlyingCause() = runTest {
        val failure = java.io.IOException("fixture")
        val transport = TrackingHttpsTransport(Call.Factory { request -> TestCall(request) { call, callback -> callback.onFailure(call, failure) } },
            dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        try { transport.execute(TrackingRequest("https://api.trakt.tv/fixture")); fail() }
        catch (error: TrackingException) {
            assertEquals(TrackingFailure.NETWORK, error.failure)
            assertSame(failure, error.cause)
        }
    }

    @Test fun serverCuttingTheConnectionInTheMiddleOfTheBodyIsANetworkFailure() = runTest {
        val loopback = java.net.InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        java.net.ServerSocket(0, 1, loopback).use { server ->
            val serving = kotlin.concurrent.thread {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) continue
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 64\r\n\r\n{\"shows\":[".toByteArray())
                }
            }
            val client = trackingHttpClient().newBuilder().proxy(java.net.Proxy.NO_PROXY)
                .callTimeout(java.time.Duration.ofMinutes(2)).connectTimeout(java.time.Duration.ofMinutes(2)).readTimeout(java.time.Duration.ofMinutes(2)).build()
            val address = okhttp3.HttpUrl.Builder().scheme("http").host(loopback.hostAddress!!).port(server.localPort).build()
            val transport = TrackingHttpsTransport(Call.Factory { request -> client.newCall(request.newBuilder().url(address).build()) },
                dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
            try { transport.execute(TrackingRequest("https://api.betaseries.com/fixture")); fail() }
            catch (error: TrackingException) {
                assertEquals(TrackingFailure.NETWORK, error.failure)
                assertTrue(error.cause is java.io.IOException)
            }
            serving.join()
        }
    }

    @Test fun readInterruptedInTheMiddleOfTheBodyIsRetried() = runTest {
        val calls = mutableListOf<String>()
        val transport = interruptedOnce(calls)
        assertEquals("{}", transport.execute(TrackingRequest("https://api.betaseries.com/fixture")).body)
        assertEquals(listOf("GET", "GET"), calls)
    }

    @Test fun writeInterruptedInTheMiddleOfTheBodyIsNotSentAgain() = runTest {
        val calls = mutableListOf<String>()
        val transport = interruptedOnce(calls)
        try { transport.execute(TrackingRequest("https://api.trakt.tv/sync/history", "POST", jsonBody = "{}")); fail() }
        catch (error: TrackingException) { assertEquals(TrackingFailure.NETWORK, error.failure) }
        assertEquals(listOf("POST"), calls)
    }

    @Test fun cancellationInTheMiddleOfTheBodyStaysACancellation() = runTest {
        val calls = mutableListOf<String>()
        lateinit var reading: Deferred<TrackingResponse>
        val transport = interruptedOnce(calls) { reading.cancel() }
        reading = async { transport.execute(TrackingRequest("https://api.betaseries.com/fixture")) }
        reading.join()
        assertTrue(reading.getCompletionExceptionOrNull() is CancellationException)
        assertEquals(listOf("GET"), calls)
    }

    @Test fun silentIpv6AddressFallsBackToIpv4BeforeTheConnectTimeout() {
        val loopback = java.net.InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val silent = java.net.InetAddress.getByName("2001:db8::1")
        java.net.ServerSocket(0, 1, loopback).use { server ->
            val serving = kotlin.concurrent.thread {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) continue
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}".toByteArray())
                }
            }
            val sockets = SilentAddressSockets(silent)
            val client = trackingHttpClient().newBuilder().proxy(java.net.Proxy.NO_PROXY)
                .callTimeout(java.time.Duration.ofMinutes(2)).readTimeout(java.time.Duration.ofMinutes(2))
                .dns { listOf(silent, loopback) }
                .socketFactory(sockets).build()
            client.newCall(Request.Builder().url("http://fixture.invalid:${server.localPort}/").build()).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("{}", response.body.string())
            }
            assertFalse(sockets.timedOut.get())
            serving.join()
        }
    }

    private fun TestScope.interruptedOnce(calls: MutableList<String>, onInterrupted: () -> Unit = {}): TrackingTransport = BoundedTrackingTransport({ testScheduler.currentTime },
        TrackingHttpsTransport(Call.Factory { request ->
            calls += request.method
            val source = if (calls.size > 1) Buffer().writeUtf8("{}") else object : ForwardingSource(Buffer().writeUtf8("{\"shows\":[")) {
                override fun read(sink: Buffer, byteCount: Long): Long =
                    super.read(sink, byteCount).also { if (it == -1L) { onInterrupted(); throw java.io.IOException("Connection reset") } }
            }.buffer()
            TestCall(request) { call, callback -> callback.onResponse(call,
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("Fixture").body(source.asResponseBody()).build()) }
        }, dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)))

    private class SilentAddressSockets(private val silent: java.net.InetAddress) : javax.net.SocketFactory() {
        val timedOut = AtomicBoolean()
        override fun createSocket(): java.net.Socket = object : java.net.Socket() {
            private val released = java.util.concurrent.CountDownLatch(1)
            override fun connect(endpoint: java.net.SocketAddress, timeout: Int) {
                if ((endpoint as java.net.InetSocketAddress).address != silent) return super.connect(endpoint, 0)
                if (!released.await(30, java.util.concurrent.TimeUnit.SECONDS)) {
                    timedOut.set(true)
                    throw java.net.SocketTimeoutException("Silent address timed out")
                }
                throw java.net.SocketException("Silent address released")
            }
            override fun close() { released.countDown(); super.close() }
        }
        override fun createSocket(host: String, port: Int): java.net.Socket = throw UnsupportedOperationException()
        override fun createSocket(host: String, port: Int, localHost: java.net.InetAddress, localPort: Int): java.net.Socket = throw UnsupportedOperationException()
        override fun createSocket(host: java.net.InetAddress, port: Int): java.net.Socket = throw UnsupportedOperationException()
        override fun createSocket(address: java.net.InetAddress, port: Int, localAddress: java.net.InetAddress, localPort: Int): java.net.Socket = throw UnsupportedOperationException()
    }

    private class TestCall(private val value: Request, private val enqueue: (Call, Callback) -> Unit) : Call {
        private val cancelled = AtomicBoolean()
        override fun request() = value
        override fun execute(): Response = error("Only asynchronous fixture calls are supported")
        override fun enqueue(responseCallback: Callback) { enqueue(this, responseCallback) }
        override fun cancel() { cancelled.set(true) }
        override fun isExecuted() = true
        override fun isCanceled() = cancelled.get()
        override fun timeout(): Timeout = Timeout.NONE
        override fun addEventListener(eventListener: okhttp3.EventListener) = Unit
        override fun <T : Any> tag(type: kotlin.reflect.KClass<T>): T? = null
        override fun <T> tag(type: Class<out T>): T? = null
        override fun <T : Any> tag(type: kotlin.reflect.KClass<T>, computeIfAbsent: () -> T): T = computeIfAbsent()
        override fun <T : Any> tag(type: Class<T>, computeIfAbsent: () -> T): T = computeIfAbsent()
        override fun clone(): Call = TestCall(value, enqueue)
    }
}
