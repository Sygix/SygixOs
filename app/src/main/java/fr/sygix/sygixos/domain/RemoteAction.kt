/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

enum class SygixScreen(val stored: String) {
    HOME("home"),
    UP_NEXT("up_next"),
    APPS("apps"),
    SETTINGS("settings"),
}

enum class TvFunction(val stored: String) {
    SETTINGS("settings"),
    SOURCES("sources"),
    LIVE_TV("live"),
    SLEEP("sleep"),
    PLAY_PAUSE("play_pause"),
    MUTE("mute"),
    ASSISTANT("assistant"),
}

sealed interface RemoteAction {
    val stored: String

    data class OpenApp(val packageName: String) : RemoteAction {
        override val stored get() = APP + packageName
    }

    data class OpenScreen(val screen: SygixScreen) : RemoteAction {
        override val stored get() = SCREEN + screen.stored
    }

    data object ResumeWatching : RemoteAction {
        override val stored get() = RESUME
    }

    data class UseTv(val function: TvFunction) : RemoteAction {
        override val stored get() = TV + function.stored
    }

    data class OpenInput(val inputId: String) : RemoteAction {
        override val stored get() = INPUT + inputId
    }

    data object DoNothing : RemoteAction {
        override val stored get() = NONE
    }

    data object KeepOriginal : RemoteAction {
        override val stored get() = ORIGIN
    }

    companion object {
        private const val APP = "app:"
        private const val SCREEN = "screen:"
        private const val TV = "tv:"
        private const val INPUT = "tv:input:"
        private const val RESUME = "resume"
        private const val NONE = "none"
        private const val ORIGIN = "origin"

        fun fromStored(value: String): RemoteAction? = when {
            value == RESUME -> ResumeWatching
            value == NONE -> DoNothing
            value == ORIGIN -> KeepOriginal
            value.startsWith(APP) -> value.target(APP)?.let(::OpenApp)
            value.startsWith(INPUT) -> value.target(INPUT)?.let(::OpenInput)
            value.startsWith(SCREEN) -> SygixScreen.entries.find { it.stored == value.target(SCREEN) }?.let(::OpenScreen)
            value.startsWith(TV) -> TvFunction.entries.find { it.stored == value.target(TV) }?.let(::UseTv)
            else -> null
        }

        private fun String.target(prefix: String): String? = removePrefix(prefix).ifBlank { null }
    }
}
