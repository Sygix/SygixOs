/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import java.util.concurrent.atomic.AtomicBoolean

fun Thread.holdUntilItWaits(released: AtomicBoolean) {
    while (!released.get() && state != Thread.State.WAITING && state != Thread.State.TIMED_WAITING) Thread.onSpinWait()
}
