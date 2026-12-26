/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import fr.sygix.sygixos.R
import fr.sygix.sygixos.data.inAppLanguage
import fr.sygix.sygixos.model.TvApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class AppUninstaller(private val scope: CoroutineScope, private val refreshApp: suspend (String) -> Unit) {
    private var requested: String? = null
    val inProgress: Boolean get() = requested != null

    fun request(context: Context, app: TvApp) {
        val started = try {
            context.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (started) requested = app.packageName
        else Toast.makeText(context, context.inAppLanguage().getString(R.string.uninstall_error, app.label), Toast.LENGTH_SHORT).show()
    }

    fun onReturn() {
        val packageName = requested ?: return
        requested = null
        scope.launch { refreshApp(packageName) }
    }
}
