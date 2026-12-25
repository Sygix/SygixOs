/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

suspend inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (failure: Exception) {
    currentCoroutineContext().ensureActive()
    if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
    Result.failure(failure)
}
