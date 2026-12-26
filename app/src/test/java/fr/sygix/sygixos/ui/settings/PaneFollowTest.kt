/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.core.designsystem.FocusTargets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaneFollowTest {
    @get:Rule
    val compose = createComposeRule()

    private val lines = List(40) { "line-$it" }
    private val list = LazyListState()
    private var refocus by mutableStateOf<PaneRefocus?>(null)
    private lateinit var scope: CoroutineScope

    @Before
    fun show() {
        val targets = FocusTargets()
        compose.setContent {
            scope = rememberCoroutineScope()
            targets.Follow(refocus, list, enabled = true, lines::indexOf)
            SettingsPaneScaffold("pane", {}, list) {
                items(lines, key = { it }) {
                    Box(Modifier.testTag(it).lineOf(targets, it).focusRequester(targets.bind(it)).focusable().size(100.dp))
                }
            }
        }
    }

    private fun scroll(priority: MutatePriority, block: suspend ScrollScope.() -> Unit) {
        compose.runOnIdle { scope.launch { list.scroll(priority, block) } }
        compose.waitForIdle()
    }

    private fun follow(request: Long) {
        compose.runOnIdle { refocus = PaneRefocus("line-30", request) }
        compose.waitForIdle()
    }

    private fun line(index: Int) = compose.onNodeWithTag("line-$index")

    @Test
    fun `a line that an interrupted scroll never showed leaves the focus to the others`() {
        scroll(MutatePriority.UserInput) { awaitCancellation() }
        follow(request = 1)
        line(30).assertDoesNotExist()
        line(1).requestFocus()
        line(1).assertIsFocused()
    }

    @Test
    fun `a request that ends late leaves the next one its line`() {
        val end = CompletableDeferred<Unit>()
        scroll(MutatePriority.Default) { withContext(NonCancellable) { end.await() } }
        follow(request = 1)
        follow(request = 2)
        line(1).requestFocus()
        line(1).assertIsNotFocused()
        end.complete(Unit)
        line(30).assertIsFocused()
    }
}
