/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_SEARCH
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress

interface RemoteKeys {
    val compose: ComposeTestRule
    val keyTarget: String? get() = null

    fun afterKey() = compose.waitForIdle()

    fun send(key: Key, tag: String? = keyTarget) {
        val node = if (tag == null) compose.onRoot() else compose.onNodeWithTag(tag)
        node.performKeyInput {
            keyDown(key)
            keyUp(key)
        }
    }

    fun press(key: Key, tag: String? = keyTarget) {
        send(key, tag)
        afterKey()
    }
}

fun SemanticsNodeInteraction.pressSearch(repeats: Int = 0): List<Boolean> {
    val sent = (0..repeats).map { android.view.KeyEvent(0, 0, ACTION_DOWN, KEYCODE_SEARCH, it) } + android.view.KeyEvent(ACTION_UP, KEYCODE_SEARCH)
    return sent.map { performKeyPress(KeyEvent(it)) }
}
