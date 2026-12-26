/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

@ConsistentCopyVisibility
data class RemoteKey private constructor(val keyCode: Int, val scanCode: Int?) {

    companion object {
        private const val LINUX_KEY_UNKNOWN = 240
        internal val navigation = setOf(
            KeyCodes.HOME,
            KeyCodes.BACK,
            KeyCodes.DPAD_UP,
            KeyCodes.DPAD_DOWN,
            KeyCodes.DPAD_LEFT,
            KeyCodes.DPAD_RIGHT,
            KeyCodes.DPAD_CENTER,
            KeyCodes.ENTER,
            KeyCodes.NUMPAD_ENTER,
        )

        fun of(keyCode: Int, scanCode: Int = 0): RemoteKey? {
            val distinctive = scanCode.takeIf { it != 0 && it != LINUX_KEY_UNKNOWN }
            return when {
                keyCode in navigation -> null
                keyCode == KeyCodes.UNKNOWN && distinctive == null -> null
                else -> RemoteKey(keyCode, distinctive)
            }
        }
    }
}

fun <T> Map<RemoteKey, T>.matching(key: RemoteKey): T? = this[key] ?: RemoteKey.of(key.keyCode)?.let(::get)

fun RemoteKey.among(listed: Set<RemoteKey>): RemoteKey =
    listed.filter { it.keyCode == keyCode }.singleOrNull()?.takeIf { it.scanCode == null } ?: this
