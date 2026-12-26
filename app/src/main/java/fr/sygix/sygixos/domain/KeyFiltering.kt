/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

data class FilteringFacts(
    val pressing: Boolean,
    val effectiveHome: Boolean?,
    val addingKey: Boolean,
    val keyHelperConnected: Boolean,
    val gamepad: Boolean,
    val foreground: Boolean,
    val decisions: Collection<RemoteDecision>,
)

class KeyFiltering {
    private var filtering = true

    fun shouldFilter(facts: FilteringFacts): Boolean {
        filtering = when {
            facts.pressing -> filtering
            facts.effectiveHome != true || facts.addingKey -> true
            !facts.keyHelperConnected || facts.gamepad -> false
            else -> facts.decisions.any { it is RemoteDecision.Run || it is RemoteDecision.NoEffect && facts.foreground }
        }
        return filtering
    }

    companion object {
        private const val SOURCE_GAMEPAD = 0x401
        private const val SOURCE_JOYSTICK = 0x1000010
        private const val GAMEPAD_SOURCES = SOURCE_GAMEPAD or SOURCE_JOYSTICK

        fun isGamepad(sources: Int, virtual: Boolean): Boolean =
            !virtual && sources and GAMEPAD_SOURCES == GAMEPAD_SOURCES
    }
}
