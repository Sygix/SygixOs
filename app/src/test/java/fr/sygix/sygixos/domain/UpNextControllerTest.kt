/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.model.UpNextItem
import fr.sygix.sygixos.model.UpNextPosition
import fr.sygix.sygixos.model.UpNextSourceEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpNextControllerTest {
    @Test fun `already displayed programs expire exactly twenty four hours after confirmation despite reload errors`() = runTest {
        val source = Source(Result.success(listOf(item)))
        val controller = UpNextController(source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope, clock = { testScheduler.currentTime })
        controller.refresh()
        runCurrent()
        assertTrue(controller.state.value?.content is UpNextContent.Items)
        source.result = Result.failure(java.io.IOException())
        advanceTimeBy(ArtworkAge.FRESH_MS - 1)
        controller.refresh()
        runCurrent()
        assertTrue(controller.state.value?.content is UpNextContent.Items)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(UpNextContent.Error, controller.state.value?.content)
        source.result = Result.success(listOf(item))
        controller.refresh()
        runCurrent()
        assertTrue(controller.state.value?.content is UpNextContent.Items)
    }

    @Test fun `row projection runs on the injected projection dispatcher`() = runTest {
        val projection = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        var dispatched = 0
        val counting = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { dispatched++; projection.dispatch(context, block) }
        }
        val controller = UpNextController(Source(Result.success(listOf(item))), MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope,
            projectionDispatcher = counting)
        controller.refresh()
        runCurrent()
        assertTrue(controller.state.value?.content is UpNextContent.Items)
        assertTrue(dispatched > 0)
    }

    private val item = UpNextItem(1, UpNextSourceEntry("a"), UpNextContentType.MOVIE, "Film")
    private class Source(var result: Result<List<UpNextItem>>) : UpNextSource {
        val signals = MutableSharedFlow<Unit>()
        var calls = 0
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun load(): Result<List<UpNextItem>> { calls++; gate?.await(); return result }
        override fun changes(): Flow<Unit> = signals
    }

    @Test
    fun `signals reload retaining previous on failure and successful empty removes row`() = runTest {
        val source = Source(Result.success(listOf(item)))
        val controller = UpNextController(source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope)
        backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        source.signals.emit(Unit)
        runCurrent()
        val previous = controller.state.value
        assertTrue(previous?.content is UpNextContent.Items)
        source.result = Result.failure(IllegalStateException())
        source.signals.emit(Unit)
        runCurrent()
        assertEquals(2, source.calls)
        assertEquals(previous, controller.state.value)
        source.result = Result.success(emptyList())
        controller.refresh()
        runCurrent()
        assertNull(controller.state.value)
    }

    @Test
    fun `the first program is the refreshed one, or the loaded one when the refresh is too slow`() = runTest {
        val next = item.copy(id = 0, title = "Suite")
        val source = Source(Result.success(listOf(item)))
        val visible = MutableStateFlow(true)
        val controller = UpNextController(source, visible, MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope, clock = { testScheduler.currentTime })
        source.gate = CompletableDeferred()
        assertNull(controller.first(3_000))
        assertEquals(3_000L, testScheduler.currentTime)
        source.gate = null
        assertEquals(item, controller.first(3_000))
        source.result = Result.success(listOf(next, item))
        assertEquals(next, controller.first(3_000))
        source.result = Result.success(listOf(item))
        source.gate = CompletableDeferred()
        assertEquals(next, controller.first(3_000))
        assertEquals(6_000L, testScheduler.currentTime)
        visible.value = false
        assertNull(controller.first(3_000))
        assertEquals(6_000L, testScheduler.currentTime)
    }

    @Test
    fun `provider changes stay observed during a stop and are read once on return`() = runTest {
        val source = Source(Result.success(listOf(item)))
        val controller = UpNextController(source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope)
        runCurrent()
        assertEquals(0, source.signals.subscriptionCount.value)
        var watching = backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        assertEquals(1, source.signals.subscriptionCount.value)
        source.signals.emit(Unit)
        runCurrent()
        assertEquals(1, source.calls)
        watching.cancel()
        runCurrent()
        assertEquals(1, source.signals.subscriptionCount.value)
        watching = backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        assertEquals(1, source.calls)
        watching.cancel()
        source.signals.emit(Unit)
        source.signals.emit(Unit)
        runCurrent()
        assertEquals(1, source.calls)
        watching = backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        assertEquals(2, source.calls)
        watching.cancel()
    }

    @Test
    fun `content opened from the row is moved first on return even without a provider change`() = runTest {
        val other = item.copy(id = 2, title = "Autre", source = UpNextSourceEntry("b"), sources = listOf(UpNextSourceEntry("b")))
        val source = Source(Result.success(listOf(item, other)))
        val controller = UpNextController(source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope, clock = { testScheduler.currentTime })
        var watching = backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        source.signals.emit(Unit)
        runCurrent()
        val before = (controller.state.value!!.content as UpNextContent.Items).items
        controller.opened(before.last())
        runCurrent()
        assertEquals(before, (controller.state.value!!.content as UpNextContent.Items).items)
        watching.cancel()
        advanceTimeBy(1_000)
        watching = backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        assertEquals(2, source.calls)
        assertEquals(before.last().key, (controller.state.value!!.content as UpNextContent.Items).items.first().key)
        watching.cancel()
    }

    @Test
    fun `tracking state changes are projected without reading the provider again, during a stop or on return`() = runTest {
        val source = Source(Result.success(listOf(item)))
        val tracking = MutableStateFlow(fr.sygix.sygixos.tracking.TrackingState())
        val controller = UpNextController(source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope,
            tracking = tracking)
        var watching = backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        source.signals.emit(Unit)
        runCurrent()
        assertEquals(1, source.calls)
        tracking.value = tracking.value.copy(generation = 1, loading = true)
        runCurrent()
        tracking.value = tracking.value.copy(loading = false, snapshotAt = 1)
        runCurrent()
        assertEquals(1, source.calls)
        assertTrue(controller.state.value?.content is UpNextContent.Items)
        watching.cancel()
        runCurrent()
        tracking.value = tracking.value.copy(generation = 2, snapshotAt = 2)
        runCurrent()
        watching = backgroundScope.launch { controller.updates.collect() }
        runCurrent()
        assertEquals(1, source.calls)
        watching.cancel()
    }

    @Test
    fun `visibility and sources are reactive position remains selected while hidden`() = runTest {
        val source = Source(Result.success(listOf(item, item.copy(id = 2, source = UpNextSourceEntry("b"), sources = listOf(UpNextSourceEntry("b"))))))
        val visible = MutableStateFlow(true)
        val position = MutableStateFlow(UpNextPosition.BEFORE_APPS)
        val disabled = MutableStateFlow(emptySet<String>())
        val controller = UpNextController(source, visible, position, disabled, backgroundScope)
        controller.refresh()
        runCurrent()
        assertEquals(2, (controller.state.value!!.content as UpNextContent.Items).items.single().sources.size)
        disabled.value = setOf("a")
        runCurrent()
        assertEquals("b", (controller.state.value!!.content as UpNextContent.Items).items.single().source.packageName)
        visible.value = false
        position.value = UpNextPosition.AFTER_APPS
        runCurrent()
        assertNull(controller.state.value)
        visible.value = true
        runCurrent()
        assertEquals(UpNextPosition.AFTER_APPS, controller.state.value?.position)
        disabled.value = setOf("a", "b")
        runCurrent()
        assertNull(controller.state.value)
    }

    @Test
    fun `denied permission hides row without error and a later grant reloads`() = runTest {
        val source = Source(Result.failure(SecurityException()))
        val controller = UpNextController(source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope)
        controller.refresh()
        runCurrent()
        assertNull(controller.state.value)
        source.result = Result.success(listOf(item))
        controller.refresh()
        runCurrent()
        assertTrue(controller.state.value?.content is UpNextContent.Items)
    }

    private fun TestScope.controllerOf(source: Source) = UpNextController(
        source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope,
        clock = { testScheduler.currentTime },
    )

    private fun TestScope.display(controller: UpNextController) =
        backgroundScope.launch { controller.updates.collect() }.also { runCurrent() }

    private fun TestScope.pass(milliseconds: Long) {
        advanceTimeBy(milliseconds)
        runCurrent()
    }

    @Test
    fun `a first load that fails is tried again until the programs are there`() = runTest {
        val source = Source(Result.failure(IllegalStateException()))
        val controller = controllerOf(source)
        val home = display(controller)
        controller.refresh()
        pass(3_000)
        assertEquals(3, source.calls)
        assertEquals(UpNextContent.Error, controller.state.value?.content)
        source.result = Result.success(listOf(item))
        pass(3_999)
        assertEquals(UpNextContent.Error, controller.state.value?.content)
        pass(1)
        assertEquals(UpNextContent.Items(listOf(item)), controller.state.value?.content)
        home.cancel()
        display(controller)
        pass(600_000)
        assertEquals(4, source.calls)
    }

    @Test
    fun `the tries stop after a minute and start again on request`() = runTest {
        val source = Source(Result.failure(IllegalStateException()))
        val controller = controllerOf(source)
        display(controller)
        for (request in 1..2) {
            controller.refresh()
            pass(63_000)
            assertEquals(7 * request, source.calls)
            pass(600_000)
            assertEquals(7 * request, source.calls)
        }
        assertEquals(UpNextContent.Error, controller.state.value?.content)
    }

    @Test
    fun `a request during the wait replaces the next try`() = runTest {
        val source = Source(Result.failure(IllegalStateException()))
        val controller = controllerOf(source)
        display(controller)
        controller.refresh()
        pass(1_500)
        assertEquals(2, source.calls)
        controller.refresh()
        pass(999)
        assertEquals(3, source.calls)
        pass(1)
        assertEquals(4, source.calls)
        pass(1_999)
        assertEquals(4, source.calls)
        pass(1)
        assertEquals(5, source.calls)
    }

    @Test
    fun `no try runs while the home screen is hidden and one runs as soon as it is back`() = runTest {
        val source = Source(Result.failure(IllegalStateException()))
        val controller = controllerOf(source)
        val home = display(controller)
        controller.refresh()
        pass(1_000)
        assertEquals(2, source.calls)
        home.cancel()
        pass(600_000)
        assertEquals(2, source.calls)
        display(controller)
        runCurrent()
        assertEquals(3, source.calls)
        pass(1_000)
        assertEquals(4, source.calls)
    }

    @Test
    fun `coming back after the last try reads the programs at once`() = runTest {
        val source = Source(Result.failure(IllegalStateException()))
        val controller = controllerOf(source)
        val home = display(controller)
        controller.refresh()
        pass(600_000)
        assertEquals(7, source.calls)
        home.cancel()
        source.result = Result.success(listOf(item))
        display(controller)
        runCurrent()
        assertEquals(8, source.calls)
        assertEquals(UpNextContent.Items(listOf(item)), controller.state.value?.content)
    }

    @Test
    fun `a button waiting for the programs does not wait for the next try`() = runTest {
        val source = Source(Result.failure(IllegalStateException()))
        val controller = controllerOf(source)
        display(controller)
        controller.refresh()
        runCurrent()
        val asked = testScheduler.currentTime
        assertNull(controller.first(3_000))
        assertEquals(asked, testScheduler.currentTime)
        assertEquals(2, source.calls)
    }

    @Test
    fun `a refused access and a failure behind displayed programs are not tried again`() = runTest {
        val refused = Source(Result.failure(SecurityException()))
        controllerOf(refused).also { display(it) }.refresh()
        val displayed = Source(Result.success(listOf(item)))
        val controller = controllerOf(displayed)
        display(controller)
        controller.refresh()
        runCurrent()
        displayed.result = Result.failure(IllegalStateException())
        controller.refresh()
        pass(600_000)
        assertEquals(1, refused.calls)
        assertEquals(2, displayed.calls)
        assertEquals(UpNextContent.Items(listOf(item)), controller.state.value?.content)
    }

    @Test
    fun `first load skeleton only appears after 300ms and initial failure is retryable`() = runTest {
        val source = Source(Result.failure(IllegalStateException())).apply { gate = CompletableDeferred() }
        val controller = UpNextController(source, MutableStateFlow(true), MutableStateFlow(UpNextPosition.BEFORE_APPS), MutableStateFlow(emptySet()), backgroundScope)
        controller.refresh()
        runCurrent()
        assertEquals(UpNextContent.Pending, controller.state.value?.content)
        advanceTimeBy(299)
        runCurrent()
        assertEquals(UpNextContent.Pending, controller.state.value?.content)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(UpNextContent.Skeleton, controller.state.value?.content)
        source.gate!!.complete(Unit)
        runCurrent()
        assertEquals(UpNextContent.Error, controller.state.value?.content)
        source.result = Result.success(listOf(item))
        controller.refresh()
        runCurrent()
        assertTrue(controller.state.value?.content is UpNextContent.Items)
    }
}
