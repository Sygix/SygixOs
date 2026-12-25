/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.PackageChange
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class PackageChanges {
    private val mutableEvents = MutableSharedFlow<PackageChange>(extraBufferCapacity = Int.MAX_VALUE)
    val events: SharedFlow<PackageChange> = mutableEvents.asSharedFlow()

    fun publish(change: PackageChange) {
        mutableEvents.tryEmit(change)
    }
}
