/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

data class KeyService(val packageName: String, val system: Boolean, val canFilterKeys: Boolean) {
    fun isOtherKeyApp(ownPackage: String): Boolean = canFilterKeys && !system && packageName != ownPackage
}
