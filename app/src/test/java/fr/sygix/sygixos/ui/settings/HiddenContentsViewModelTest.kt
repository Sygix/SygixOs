/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.MainDispatcherRule
import fr.sygix.sygixos.await
import fr.sygix.sygixos.model.UpNextContentType
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HiddenContentsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val background = HeldDispatcher()
    private val harness = SettingsHarness(track = mainDispatcher::track, io = background)

    @After
    fun clear() = harness.clear()

    @Test
    fun `a new visit folds the group and asks for no focus`() = runTest(mainDispatcher.dispatcher) {
        background.release()
        val keys = (1..4).map { harness.removeContent("S$it") }.reversed()
        val vm = harness.contents
        vm.actions.onEnter()
        assertEquals(1, vm.state.await { it.rows.size == 4 }.more)
        vm.actions.onFocused(HiddenContentsState.MORE)
        vm.actions.onExpand()
        val expanded = vm.state.await { it.expanded }
        assertEquals(0, expanded.more)
        assertEquals(expanded.rows.single { it.key == keys[3] }.line, expanded.refocus?.key)
        vm.actions.onEnter()
        assertNull(vm.state.await { !it.expanded && it.refocus == null }.refocus)
    }

    @Test
    fun `the names of the apps of a removed title are read away from the main thread`() = runTest(mainDispatcher.dispatcher) {
        val films = harness.packageOf("Films")
        shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager).installPackage(
            PackageInfo().apply {
                packageName = films
                applicationInfo = ApplicationInfo().apply { packageName = films; nonLocalizedLabel = "Films" }
            },
        )
        harness.removeContent("Premier", UpNextContentType.MOVIE, films)
        val vm = harness.contents
        runCurrent()
        assertTrue(vm.state.value.rows.isEmpty())
        background.release()
        runCurrent()
        assertEquals(listOf("Films"), vm.state.value.rows.single().apps)
    }

    private class HeldDispatcher : CoroutineDispatcher() {
        private val held = ArrayDeque<Runnable>()
        private var holding = true

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (holding) held.addLast(block) else block.run()
        }

        fun release() {
            holding = false
            while (held.isNotEmpty()) held.removeFirst().run()
        }
    }
}
