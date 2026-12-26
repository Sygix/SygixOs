/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

sealed interface FirmwareKeys {
    data class Table(val packages: Map<RemoteKey, String>) : FirmwareKeys
    data object Absent : FirmwareKeys
    data class Unreadable(val cause: Exception) : FirmwareKeys
}
