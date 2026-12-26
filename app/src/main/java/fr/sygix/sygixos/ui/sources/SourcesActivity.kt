/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.sources

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.sygixos.core.designsystem.FastNavigationHost
import fr.sygix.sygixos.core.designsystem.SygixOsTheme
import fr.sygix.sygixos.ui.sygixViewModel

class SourcesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SygixOsTheme {
                FastNavigationHost {
                    val viewModel = sygixViewModel(::sourcesViewModel)
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    SourcesPanel(state, SourcesActions(viewModel::onFocused, viewModel::open, viewModel::read, ::finish))
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        finish()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }
}
