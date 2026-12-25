/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput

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
