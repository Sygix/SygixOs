/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteActionTest {
    private val stored = mapOf(
        "app:com.netflix.ninja" to RemoteAction.OpenApp("com.netflix.ninja"),
        "screen:home" to RemoteAction.OpenScreen(SygixScreen.HOME),
        "screen:up_next" to RemoteAction.OpenScreen(SygixScreen.UP_NEXT),
        "screen:apps" to RemoteAction.OpenScreen(SygixScreen.APPS),
        "screen:settings" to RemoteAction.OpenScreen(SygixScreen.SETTINGS),
        "resume" to RemoteAction.ResumeWatching,
        "tv:settings" to RemoteAction.UseTv(TvFunction.SETTINGS),
        "tv:sources" to RemoteAction.UseTv(TvFunction.SOURCES),
        "tv:live" to RemoteAction.UseTv(TvFunction.LIVE_TV),
        "tv:sleep" to RemoteAction.UseTv(TvFunction.SLEEP),
        "tv:play_pause" to RemoteAction.UseTv(TvFunction.PLAY_PAUSE),
        "tv:mute" to RemoteAction.UseTv(TvFunction.MUTE),
        "tv:assistant" to RemoteAction.UseTv(TvFunction.ASSISTANT),
        "tv:input:com.example.tv/.Hdmi:1/HW15" to RemoteAction.OpenInput("com.example.tv/.Hdmi:1/HW15"),
        "none" to RemoteAction.DoNothing,
        "origin" to RemoteAction.KeepOriginal,
    )

    @Test
    fun `every action keeps its stored form in both directions`() {
        stored.forEach { (value, action) ->
            assertEquals(value, action.stored)
            assertEquals(action, RemoteAction.fromStored(value))
        }
        assertEquals(SygixScreen.entries.size, stored.keys.count { it.startsWith("screen:") })
        assertEquals(TvFunction.entries.size, stored.values.count { it is RemoteAction.UseTv })
    }

    @Test
    fun `a value that cannot be understood is no action`() {
        listOf(
            "", " ", "listed", "app", "app:", "app: ", "screen:", "screen:search", "screen:home:1", "resume:1",
            "tv:", "tv:picture", "tv:input", "tv:input:", "tv:mute:1", "NONE", "macro:1",
        ).forEach { assertNull(it, RemoteAction.fromStored(it)) }
    }
}
