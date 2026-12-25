/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import android.content.Context
import kotlinx.coroutines.Dispatchers

class TrackingSyncServices private constructor(context: Context) {
    val repository = TrackingRepository(TrackingDatabase.open(context), Dispatchers.IO)
    val session = CoordinatedTrackingSessionStore(KeystoreTrackingSession(context))
    val scheduler: TrackingWorkScheduler = AndroidTrackingScheduler(context)
    private val lifecycle = TrackingAccountLifecycle(repository, session, scheduler,
        FileTrackingPurgeMarker(context.noBackupFilesDir.resolve("tracking-invalidated")), Dispatchers.IO)
    private val transport = BoundedTrackingTransport(TrackingHttpsTransport())
    internal val api = BetaSeriesApi(transport, BetaSeriesConfigurationSource(transport,
        context.noBackupFilesDir.resolve("tracking-configuration"), System::currentTimeMillis, Dispatchers.Default))
    internal val betaProvider = BetaSeriesProvider(api) { java.time.LocalDate.now() }
    internal val traktApi = TraktApi(transport, TraktConfigurationSource(transport,
        context.noBackupFilesDir.resolve("tracking-configuration-trakt"), System::currentTimeMillis, Dispatchers.Default), session)
    internal val traktProvider = TraktProvider(traktApi)
    val provider = TrackingProviderRegistry(betaProvider, traktProvider)
    val coordinator = TrackingSyncCoordinator(repository, provider, session, Dispatchers.IO, allowed = { lifecycle.allowed },
        departure = { incarnation, token, block -> lifecycle.depart { repository.depart(incarnation, token, block) } })

    fun invalidate() = lifecycle.invalidate()
    suspend fun recoverPurge(): Boolean = lifecycle.recoverPurge()

    companion object {
        @Volatile private var instance: TrackingSyncServices? = null
        fun get(context: Context): TrackingSyncServices = instance ?: synchronized(this) {
            instance ?: TrackingSyncServices(context.applicationContext).also { instance = it }
        }
    }
}
