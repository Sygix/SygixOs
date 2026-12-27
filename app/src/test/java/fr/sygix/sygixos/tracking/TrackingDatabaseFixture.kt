/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import androidx.sqlite.SQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import java.util.UUID

internal fun TestScope.testIo(): CoroutineDispatcher = StandardTestDispatcher(testScheduler)

internal fun TestScope.trackingDatabase(name: String = "${UUID.randomUUID()}.db", driver: SQLiteDriver? = null): TrackingDatabase =
    TrackingDatabase.builder(ApplicationProvider.getApplicationContext(), name)
        .setQueryCoroutineContext(testIo())
        .allowMainThreadQueries()
        .apply { driver?.let(::setDriver) }
        .build()
