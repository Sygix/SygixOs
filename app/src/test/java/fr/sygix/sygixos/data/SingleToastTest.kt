/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.widget.Toast
import fr.sygix.sygixos.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class SingleToastTest {
    @Test
    fun `a new message replaces the previous one`() {
        val message = SingleToast(RuntimeEnvironment.getApplication(), R.string.remote_key_without_effect)
        message.show()
        val first: Toast = ShadowToast.getLatestToast()
        assertFalse(shadowOf(first).isCancelled)
        message.show()
        assertTrue(shadowOf(first).isCancelled)
        assertFalse(shadowOf(ShadowToast.getLatestToast()).isCancelled)
    }
}
