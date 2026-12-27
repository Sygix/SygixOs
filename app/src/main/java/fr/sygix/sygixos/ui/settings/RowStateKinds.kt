/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.annotation.StringRes
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.RowStateKind

fun rowStateKind(@StringRes state: Int): RowStateKind = when (state) {
    R.string.setup_state_done,
    R.string.setup_state_active,
    R.string.setup_state_active_summary,
    R.string.setup_debug_enabled,
    R.string.tsuyu_state_active,
    R.string.tsuyu_state_installed,
    -> RowStateKind.DONE
    R.string.setup_state_pending,
    R.string.setup_state_running,
    R.string.tsuyu_state_downloading,
    R.string.tsuyu_state_verifying,
    R.string.tsuyu_state_installing,
    -> RowStateKind.RUNNING
    R.string.setup_state_failed,
    R.string.setup_state_blocked,
    R.string.setup_state_blocked_route,
    -> RowStateKind.PROBLEM
    else -> RowStateKind.NEUTRAL
}
