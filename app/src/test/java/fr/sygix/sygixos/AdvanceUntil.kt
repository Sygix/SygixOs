/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import androidx.compose.ui.test.junit4.ComposeTestRule

fun ComposeTestRule.advanceUntil(condition: () -> Boolean) = mainClock.advanceTimeUntil(5_000) {
    waitForIdle()
    condition()
}
