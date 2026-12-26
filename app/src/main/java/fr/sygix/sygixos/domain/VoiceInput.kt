/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import java.util.Locale

interface VoiceInput {
    fun available(): Boolean
    fun start(onState: (VoiceState) -> Unit)
    fun stop()
}

sealed interface VoiceState {
    val text: String

    data object Starting : VoiceState {
        override val text = ""
    }

    data class Listening(override val text: String) : VoiceState
    data class Ended(override val text: String = "", val failure: VoiceFailure? = null) : VoiceState
}

enum class VoiceFailure { NOTHING_HEARD, NOT_ALLOWED, NO_ANSWER }

fun AppLanguage.spokenOn(tvLocales: List<Locale>): String =
    tvLocales.firstOrNull { it.language == tag && it.country.isNotEmpty() }?.stripExtensions()?.toLanguageTag() ?: speechTag
