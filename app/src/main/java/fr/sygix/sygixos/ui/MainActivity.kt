/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import fr.sygix.sygixos.SygixOsApp
import fr.sygix.sygixos.core.designsystem.FastNavigationHost
import fr.sygix.sygixos.core.designsystem.SygixOsTheme
import fr.sygix.sygixos.data.SpeechVoiceInput
import fr.sygix.sygixos.ui.home.HomeScreen
import fr.sygix.sygixos.ui.home.HomeViewModel
import fr.sygix.sygixos.ui.home.LauncherSystemViewModel
import fr.sygix.sygixos.ui.home.homeViewModel
import fr.sygix.sygixos.ui.home.launcherSystemViewModel
import fr.sygix.sygixos.ui.search.LocalVoiceInput

class MainActivity : ComponentActivity() {

    private companion object {
        const val READ_TV_LISTINGS = "android.permission.READ_TV_LISTINGS"
        const val EXTRA_NO_GLASS = "noglass"
    }

    private val app get() = application as SygixOsApp
    private lateinit var viewModel: HomeViewModel
    private lateinit var launcher: LauncherSystemViewModel
    private var shownSinceStop = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            viewModel.refreshHero()
            viewModel.refreshUpNext()
            launcher.onPermissionFinished()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.onUiStarted()
        splashScreen.setOnExitAnimationListener { it.remove() }
        viewModel = ViewModelProvider(this, sygixViewModelFactory(::homeViewModel))[HomeViewModel::class.java]
        launcher = ViewModelProvider(this, sygixViewModelFactory(::launcherSystemViewModel))[LauncherSystemViewModel::class.java]
        if (app.graph.launcherIntents.isBoot(intent)) launcher.onBootObserved()
        app.graph.launcherIntents.takeRequest(intent)?.let(launcher::onRequest)
        val glassBlur = !intent.getBooleanExtra(EXTRA_NO_GLASS, false)
        val voice = SpeechVoiceInput(this, lifecycleScope)
        setContent {
            SygixOsTheme {
                FastNavigationHost {
                    CompositionLocalProvider(LocalVoiceInput provides voice) {
                        HomeScreen(
                            viewModel,
                            glassBlur = glassBlur,
                            launcher = launcher,
                            onUninstall = { app.graph.appUninstaller.request(this, it) },
                        )
                    }
                }
            }
        }
        window.setBackgroundDrawable(null)
        requestTvListingsPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        shownSinceStop = true
        launcher.onResume()
        viewModel.onForeground()
        app.graph.appUninstaller.onReturn()
    }

    override fun onPause() {
        viewModel.onDeparture()
        super.onPause()
    }

    override fun onStop() {
        shownSinceStop = false
        viewModel.onBackground()
        if (!isChangingConfigurations) launcher.onLeft()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (app.graph.launcherIntents.isBoot(intent)) launcher.onBootObserved()
        app.graph.launcherIntents.takeRequest(intent)?.let(launcher::onRequest)
        val homeKey = intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)
        val fromForeground = (homeKey && shownSinceStop) || app.graph.launcherIntents.isForegroundHome(intent)
        if (fromForeground && !app.graph.appUninstaller.inProgress) launcher.onHome()
    }

    private fun requestTvListingsPermissionIfNeeded() {
        val permission = READ_TV_LISTINGS
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(permission)
        } else {
            launcher.onPermissionFinished()
        }
    }
}
