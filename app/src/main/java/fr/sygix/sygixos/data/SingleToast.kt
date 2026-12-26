/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes

class SingleToast(private val context: Context, @StringRes private val text: Int) {
    private var shown: Toast? = null

    fun show() {
        shown?.cancel()
        shown = Toast.makeText(context, text, Toast.LENGTH_LONG).also(Toast::show)
    }
}
