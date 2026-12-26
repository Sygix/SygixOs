/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

fun View.changeWindowFocus(focused: Boolean) = Shadow.extract<ShadowViewRootImpl>(rootView.parent).callWindowFocusChanged(focused)

fun ComposeTestRule.focusWindowOf(tag: String) {
    val root = onNodeWithTag(tag).fetchSemanticsNode().root as ViewRootForTest
    runOnIdle { root.view.changeWindowFocus(true) }
}
