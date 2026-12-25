/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

data class InputKey(val code: Int, val usages: Set<Int>)

enum class KeyMotion { PRESSED, REPEATED, RELEASED }

data class InputKeyEvent(val source: Int, val key: InputKey, val motion: KeyMotion)
