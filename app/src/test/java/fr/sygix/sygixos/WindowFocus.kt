/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.view.View
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

fun View.changeWindowFocus(focused: Boolean) = Shadow.extract<ShadowViewRootImpl>(rootView.parent).callWindowFocusChanged(focused)
