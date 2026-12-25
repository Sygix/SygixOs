/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

sealed interface PackageChange {
    data class One(val packageName: String) : PackageChange
    data object All : PackageChange
}
