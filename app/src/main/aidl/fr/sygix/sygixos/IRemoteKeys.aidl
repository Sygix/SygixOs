/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos;

import fr.sygix.sygixos.IRemoteKeysListener;

interface IRemoteKeys {
    boolean start(IRemoteKeysListener listener) = 1;
    oneway void setFiltering(boolean active) = 2;
    void destroy() = 16777114;
}
