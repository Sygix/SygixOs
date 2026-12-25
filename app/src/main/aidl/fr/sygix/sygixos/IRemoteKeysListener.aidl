/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos;

oneway interface IRemoteKeysListener {
    void onUnavailable() = 1;
}
