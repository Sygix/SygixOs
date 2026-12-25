/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Intent
import java.util.UUID

class LauncherSystemIntents(private val mainActivity: () -> Intent) {
    private val token = UUID.randomUUID().toString()

    fun boot(): Intent = trustedRequest().putExtra(SOURCE, BOOT)
    fun home(wasForeground: Boolean): Intent =
        trustedRequest().putExtra(SOURCE, ACCESSIBILITY).putExtra(FOREGROUND, wasForeground)
    fun relaunch(): Intent = mainActivity().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun isBoot(intent: Intent): Boolean = trusted(intent) && intent.getStringExtra(SOURCE) == BOOT
    fun isForegroundHome(intent: Intent): Boolean =
        trusted(intent) && intent.getStringExtra(SOURCE) == ACCESSIBILITY && intent.getBooleanExtra(FOREGROUND, false)

    private fun trusted(intent: Intent): Boolean = intent.getStringExtra(TOKEN) == token
    private fun trustedRequest(): Intent = mainActivity()
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(TOKEN, token)

    private companion object {
        const val TOKEN = "fr.sygix.sygixos.LAUNCHER_TOKEN"
        const val SOURCE = "fr.sygix.sygixos.LAUNCHER_SOURCE"
        const val FOREGROUND = "fr.sygix.sygixos.LAUNCHER_FOREGROUND"
        const val BOOT = "boot"
        const val ACCESSIBILITY = "accessibility"
    }
}
