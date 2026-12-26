/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.util.Log
import androidx.datastore.core.CorruptionException
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withTimeoutOrNull

private const val FIRST_RETRY_MS = 1_000L
private const val LAST_RETRY_MS = 60_000L

fun <T> Flow<T>.retryingReads(requests: Flow<Unit> = MutableSharedFlow()): Flow<T> = retryWhen { failure, attempt ->
    val retry = failure is IOException && failure !is CorruptionException
    if (retry) {
        Log.w("SygixOs", "cause=storage-read-failed", failure)
        withTimeoutOrNull((FIRST_RETRY_MS shl attempt.coerceAtMost(6).toInt()).coerceAtMost(LAST_RETRY_MS)) { requests.first() }
    }
    retry
}
