/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.coldStart
import fr.sygix.sygixos.installLeanbackActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
class AndroidPlaybackLauncherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `the message of an app opened without its title is in the language of SygixOs`() {
        coldStart(tv = "en", language = "fr")
        context.packageManager.installLeanbackActivity(ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.films"
                name = "com.films.Main"
                applicationInfo = ApplicationInfo().apply { packageName = "com.films" }
            }
        })
        val movie = TrackingContent(TrackingIdentity("provider", TrackingType.MOVIE, "1"), TrackingIdentity("provider", TrackingType.MOVIE, "1"), "Movie")
        val precision = AndroidPlaybackLauncher(context).launch(PlaybackApp("com.films", "Films", video = true), PlaybackRequest(movie, PlaybackOrigin.HERO))
        assertEquals(PlaybackPrecision.APPLICATION, precision)
        assertEquals("Ouverture de l'application ; sélectionnez le contenu dans celle-ci.", ShadowToast.getTextOfLatestToast())
    }
}
