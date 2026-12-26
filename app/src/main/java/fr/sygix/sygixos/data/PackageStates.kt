/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.pm.PackageManager
import fr.sygix.sygixos.domain.KnownKeys
import fr.sygix.sygixos.domain.PackageState

class PackageStates(private val packages: PackageManager) {
    fun read(name: String): PackageState = try {
        val enabled = packages.getApplicationInfo(name, PackageManager.MATCH_DISABLED_COMPONENTS).enabled
        if (enabled) PackageState.ACTIVE else PackageState.DISABLED
    } catch (_: PackageManager.NameNotFoundException) {
        if (name in KnownKeys.packages) PackageState.ABSENT else PackageState.UNKNOWN
    }
}
