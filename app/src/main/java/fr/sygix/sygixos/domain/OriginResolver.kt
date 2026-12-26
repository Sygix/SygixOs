/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

enum class PackageState { ACTIVE, DISABLED, ABSENT, UNKNOWN }

sealed interface KeyOrigin {
    data class Original(val function: RemoteAction?) : KeyOrigin
    data class Remapped(val action: RemoteAction) : KeyOrigin
    data object NoEffect : KeyOrigin
    data object LeftToOtherApp : KeyOrigin
}

class OriginResolver(
    firmware: FirmwareKeys,
    private val knownKeys: Map<Int, KnownKey>,
    private val packageState: (String) -> PackageState,
    private val available: (RemoteAction) -> Boolean,
) {
    private val handlers = (firmware as? FirmwareKeys.Table)?.packages.orEmpty()

    fun resolve(key: RemoteKey, stockHomeDisabled: Boolean, otherKeyApp: Boolean): KeyOrigin {
        val origin = origin(key, stockHomeDisabled)
        return if (otherKeyApp && origin !is KeyOrigin.Original) KeyOrigin.LeftToOtherApp else origin
    }

    fun decide(choice: RemoteAction?, origin: KeyOrigin): RemoteDecision = when {
        choice == RemoteAction.KeepOriginal -> RemoteDecision.LeaveToTv
        choice != null && available(choice) -> RemoteDecision.Run(choice)
        else -> when (origin) {
            is KeyOrigin.Remapped -> RemoteDecision.Run(origin.action)
            KeyOrigin.NoEffect -> RemoteDecision.NoEffect
            is KeyOrigin.Original, KeyOrigin.LeftToOtherApp -> RemoteDecision.LeaveToTv
        }
    }

    private fun origin(key: RemoteKey, stockHomeDisabled: Boolean): KeyOrigin {
        val known = knownKeys[key.keyCode]
        val certain = known?.function?.takeUnless { known.ambiguous }
        val handler = handlers.matching(key) ?: return when {
            stockHomeDisabled -> remap(certain) ?: KeyOrigin.Original(null)
            else -> KeyOrigin.Original(certain)
        }
        val relay = KnownKeys.isRelay(handler, key.keyCode)
        val original = KeyOrigin.Original(
            when {
                relay || KnownKeys.isStockHome(handler) -> known?.function
                packageState(handler) == PackageState.ACTIVE -> RemoteAction.OpenApp(handler)
                else -> null
            },
        )
        if (!stockHomeDisabled) return original
        val equivalent = known?.function ?: KnownKeys.whenHandlerIsGone[key.keyCode]
        val lost = !mayBeActive(handler) || (relay && equivalent != null && equivalent != KnownKeys.liveTv)
        return when {
            lost -> remap(equivalent) ?: KeyOrigin.NoEffect
            certain == KnownKeys.liveTv || (certain is RemoteAction.OpenApp && certain != RemoteAction.OpenApp(handler)) ->
                remap(certain) ?: original
            else -> original
        }
    }

    private fun remap(function: RemoteAction?): KeyOrigin? = when {
        function == null -> null
        function == KnownKeys.sources && KnownKeys.sourcePanels.any(::mayBeActive) -> KeyOrigin.Original(function)
        available(function) -> KeyOrigin.Remapped(function)
        else -> null
    }

    private fun mayBeActive(packageName: String): Boolean = when (packageState(packageName)) {
        PackageState.ACTIVE, PackageState.UNKNOWN -> true
        PackageState.DISABLED, PackageState.ABSENT -> false
    }
}
