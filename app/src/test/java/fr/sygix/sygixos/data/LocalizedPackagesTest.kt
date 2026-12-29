/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.content.res.Resources
import android.database.MatrixCursor
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import android.media.tv.TvContract.WatchNextPrograms as W
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.R
import fr.sygix.sygixos.TestSygixOsApp
import fr.sygix.sygixos.chooseLanguage
import fr.sygix.sygixos.coldStart
import fr.sygix.sygixos.domain.KeyOrigin
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.installLeanbackActivity
import fr.sygix.sygixos.ui.settings.RemoteLabels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocalizedPackagesTest {
    private val context = ApplicationProvider.getApplicationContext<TestSygixOsApp>()
    private val imageWiderInEnglish = Resources.getSystem().getIdentifier("sym_keyboard_delete", "drawable", "android")

    private fun install(packageName: String, activityLabel: Int = 0, appLabel: Int = 0, name: String? = null) {
        context.packageManager.installLeanbackActivity(ResolveInfo().apply {
            nonLocalizedLabel = name
            activityInfo = ActivityInfo().apply {
                this.packageName = packageName
                this.name = "$packageName.Main"
                labelRes = activityLabel
                applicationInfo = ApplicationInfo().apply {
                    this.packageName = packageName
                    labelRes = appLabel
                    banner = imageWiderInEnglish
                    sourceDir = context.applicationInfo.sourceDir
                    publicSourceDir = context.applicationInfo.publicSourceDir
                }
            }
        })
        val onTheTv = shadowOf(context.packageManager)
        onTheTv.addStringResource(packageName, R.string.setup_debug_label, "Débogage")
        onTheTv.addStringResource(packageName, R.string.setup_home, "Écran d'accueil")
        onTheTv.addDrawableResolution(packageName, imageWiderInEnglish, ShapeDrawable(RectShape()).apply {
            intrinsicWidth = 32
            intrinsicHeight = 32
        })
    }

    private fun names() = InstalledAppsSource(context).tvApps().getOrThrow().associate { it.packageName to it.label }

    @Test
    fun `app names follow the language of SygixOs and not the one of the TV`() {
        install("com.activity", activityLabel = R.string.setup_debug_label, appLabel = R.string.setup_home)
        install("com.app", appLabel = R.string.setup_debug_label)
        install("com.fixed", appLabel = R.string.setup_debug_label, name = "Fixe")
        coldStart(tv = "fr", language = "es")
        assertEquals(mapOf("com.activity" to "Depuración", "com.app" to "Depuración", "com.fixed" to "Fixe"), names())
        chooseLanguage("it")
        assertEquals("Debug", names()["com.app"])
        chooseLanguage("")
        assertEquals("Débogage", names()["com.app"])
    }

    @Test
    fun `app banners follow the language of SygixOs and not the one of the TV`() {
        install("com.banner", appLabel = R.string.setup_debug_label)
        val app = InstalledAppsSource(context).tvApps().getOrThrow().single()
        val artwork = context.graph.appArtwork
        coldStart(tv = "fr", language = "en")
        val english = requireNotNull(artwork.load(app))
        assertTrue(english.isBanner)
        assertTrue(english.bitmap.width > english.bitmap.height)
        chooseLanguage("fr")
        context.sendBroadcast(Intent(Intent.ACTION_LOCALE_CHANGED))
        shadowOf(context.mainLooper).idle()
        val french = requireNotNull(artwork.load(app))
        assertEquals(french.bitmap.width, french.bitmap.height)
    }

    @Test
    fun `the app of a key is named in the language of SygixOs`() = runTest {
        install("com.app", appLabel = R.string.setup_debug_label)
        val open = RemoteAction.OpenApp("com.app")
        val messages = mutableListOf<String>()
        val refusing = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) = throw ActivityNotFoundException()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val runner = RemoteActionRunner(refusing, LauncherSystemIntents { Intent() }, TvIntents(refusing), MutableStateFlow(TvSourcesState.Loading), SleepControl(),
            CoroutineScope(backgroundScope.coroutineContext + dispatcher), messages::add, io = dispatcher, main = dispatcher, sourcePanel = { null })
        for ((language, name) in listOf("es" to "Depuración", "it" to "Debug")) {
            coldStart(tv = "fr", language = language)
            assertEquals(name, RemoteLabels(context, emptyMap()).originalName(KeyOrigin.Original(open)))
            runner.run(open)
            assertTrue(messages.last(), messages.last().endsWith(" $name"))
        }
    }

    @Test
    fun `the app of a key keeps its name when Android puts the process back in the language of the TV`() {
        install("com.app", appLabel = R.string.setup_debug_label)
        chooseLanguage("fr")
        coldStart(tv = context.localizedPackages().locales.toLanguageTags(), language = "fr")
        val labels = RemoteLabels(context, emptyMap())
        val key = KeyOrigin.Original(RemoteAction.OpenApp("com.app"))
        assertEquals("Débogage", labels.originalName(key))
        coldStart(tv = "es", language = "fr")
        shadowOf(context.packageManager).addStringResource("com.app", R.string.setup_debug_label, "Depuración")
        assertEquals("Débogage", labels.originalName(key))
    }

    @Test
    fun `the app a program comes from is named in the language of SygixOs`() = runTest {
        install("com.programs", appLabel = R.string.setup_debug_label)
        val io = StandardTestDispatcher(testScheduler)
        fun rows(columns: Array<String>) = MatrixCursor(columns).apply {
            addRow(columns.map { column ->
                when (column) {
                    W._ID -> 1L
                    W.COLUMN_PACKAGE_NAME -> "com.programs"
                    W.COLUMN_TITLE -> "Fiction"
                    W.COLUMN_TYPE -> W.TYPE_MOVIE
                    W.COLUMN_INTENT_URI -> "intent://fiction"
                    W.COLUMN_POSTER_ART_URI -> "content://artwork/poster"
                    else -> null
                }
            })
        }
        val hero = TvProviderHeroSource(context, installed = { true }, query = { _, columns, _ -> rows(columns) }, queries = virtualQueries(), io = io)
        val upNext = TvProviderUpNextSource(context, query = { rows(TvProviderUpNextSource.PROJECTION) }, installed = { true }, queries = virtualQueries(), io = io)
        for ((language, name) in listOf("es" to "Depuración", "it" to "Debug")) {
            coldStart(tv = "fr", language = language)
            assertEquals(setOf<String?>(name), hero.load().map { it.sourceLabel }.toSet())
            assertEquals(listOf(name), upNext.load().getOrThrow().map { it.source.label })
        }
    }
}
