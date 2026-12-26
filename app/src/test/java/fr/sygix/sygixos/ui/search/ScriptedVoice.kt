/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.search

import fr.sygix.sygixos.domain.VoiceInput
import fr.sygix.sygixos.domain.VoiceState

internal class ScriptedVoice : VoiceInput {
    lateinit var tell: (VoiceState) -> Unit
        private set

    override fun available() = true

    override fun start(onState: (VoiceState) -> Unit) {
        tell = onState
    }

    override fun stop() = Unit
}
