/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import java.util.UUID

internal fun TestScope.testIo(): CoroutineDispatcher = StandardTestDispatcher(testScheduler)

internal fun TestScope.trackingDatabase(name: String = "${UUID.randomUUID()}.db"): TrackingDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.databaseBuilder(context, TrackingDatabase::class.java, context.noBackupFilesDir.resolve(name).absolutePath)
        .addMigrations(TrackingDatabase.MIGRATION_1_2, TrackingDatabase.MIGRATION_2_3, TrackingDatabase.MIGRATION_3_4)
        .setQueryCoroutineContext(testIo())
        .allowMainThreadQueries()
        .build()
}
