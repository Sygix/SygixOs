/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.sygix.sygixos.data.FakeInstalledApps.Companion.ORDINARY
import fr.sygix.sygixos.data.FakeInstalledApps.Companion.TV
import fr.sygix.sygixos.domain.InstalledApps
import fr.sygix.sygixos.domain.PackageChange
import fr.sygix.sygixos.model.TvApp
import java.util.Locale
import fr.sygix.sygixos.testDataStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppCatalogRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val tv = TvApp("com.tv", "Tv")
    private val phone = TvApp("com.phone", "Phone", forTv = false)
    private val apps = FakeInstalledApps(tv, phone)
    private val changes = MutableSharedFlow<PackageChange>(extraBufferCapacity = Int.MAX_VALUE)
    private val published = mutableListOf<Catalog>()

    private fun TestScope.follow(store: DataStore<Preferences> = testDataStore()): AppCatalogRepository {
        val repo = AppCatalogRepository(apps, LauncherPrefs(store), UnconfinedTestDispatcher(testScheduler), changes)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.catalog.collect { published += it } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.follow() }
        runCurrent()
        return repo
    }

    private fun readsOf(block: () -> Unit): List<String> {
        apps.reads.clear()
        block()
        return apps.reads.toList()
    }

    @Test
    fun `every app is read once at the start and with the language, then only the one that changed`() = runTest {
        val news = TvApp("com.news", "News")
        val repo = follow()
        fun publish(change: PackageChange) = readsOf { changes.tryEmit(change); runCurrent() }
        assertEquals(listOf(TV, ORDINARY), apps.reads)
        assertEquals(listOf(Catalog(emptyList(), listOf(tv)), Catalog(emptyList(), listOf(tv), listOf(phone))), published)
        apps.install(news)
        assertEquals(listOf("com.news"), publish(PackageChange.One("com.news")))
        assertEquals(listOf(news, tv), published.last().grid)
        apps.install(news.copy(label = "Zebra"))
        assertEquals(listOf("com.news"), publish(PackageChange.One("com.news")))
        assertEquals(listOf("Tv", "Zebra"), published.last().grid.map { it.label })
        apps.uninstall("com.news")
        assertEquals(listOf("com.news"), readsOf { backgroundScope.launch { repo.refreshApp("com.news") }; runCurrent() })
        assertEquals(listOf(tv), published.last().grid)
        apps.install(phone.copy(forTv = true))
        assertEquals(listOf("com.phone"), publish(PackageChange.One("com.phone")))
        assertEquals(Catalog(emptyList(), listOf(phone.copy(forTv = true), tv)), published.last())
        assertEquals(listOf(TV, ORDINARY), publish(PackageChange.All))
    }

    @Test
    fun `the grid follows the language even when no name changes`() = runTest {
        apps.install(TvApp("com.open", "Öppen"), TvApp("com.zoo", "Zoo"))
        val repo = follow()
        assertEquals(listOf("Öppen", "Tv", "Zoo"), published.last().grid.map { it.label })
        apps.locale = Locale.forLanguageTag("sv")
        changes.tryEmit(PackageChange.All)
        runCurrent()
        assertEquals(listOf("Tv", "Zoo", "Öppen"), published.last().grid.map { it.label })
        repo.moveInGrid("com.tv", 1)
        runCurrent()
        assertEquals(listOf("Zoo", "Tv", "Öppen"), published.last().grid.map { it.label })
    }

    @Test
    fun `an unchanged app publishes nothing`() = runTest {
        follow()
        val before = published.size
        changes.emit(PackageChange.One("com.tv"))
        changes.emit(PackageChange.All)
        runCurrent()
        assertEquals(before, published.size)
    }

    @Test
    fun `an app installed alone keeps its rank when everything is read again`() = runTest {
        apps.install(TvApp("com.same", "News"))
        val repo = follow()
        val listed = mutableListOf<List<TvApp>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.allApps.collect { listed += it } }
        apps.install(TvApp("com.news", "News"))
        changes.emit(PackageChange.One("com.news"))
        runCurrent()
        assertEquals(listOf("com.news", "com.same", "com.tv"), published.last().grid.map { it.packageName })
        val before = published.size to listed.size
        changes.emit(PackageChange.All)
        runCurrent()
        assertEquals(before, published.size to listed.size)
    }

    @Test
    fun `an app that is not made for TV is removed and never hidden`() = runTest {
        val repo = follow()
        repo.addToGrid("com.phone")
        repo.removeFromGrid("com.phone")
        runCurrent()
        assertEquals(Catalog(emptyList(), listOf(tv), listOf(phone)), published.last())
        assertEquals(emptyMap<String, Long?>(), repo.hiddenWithDates.first())
        repo.removeFromGrid("com.tv")
        assertEquals(setOf("com.tv"), repo.hiddenWithDates.first().keys)
        repo.addToGrid("com.tv")
        runCurrent()
        assertEquals(Catalog(emptyList(), listOf(tv), listOf(phone)), published.last())
    }

    @Test
    fun `an app put back in the dock keeps its place in the storage`() = runTest {
        val file = File(folder.root, "launcher.preferences_pb")
        suspend fun opened(block: suspend (AppCatalogRepository) -> Unit) {
            val scope = CoroutineScope(coroutineContext + Job())
            val repo = AppCatalogRepository(apps, LauncherPrefs(PreferenceDataStoreFactory.create(scope = scope) { file }), UnconfinedTestDispatcher(testScheduler))
            repo.refreshApps()
            block(repo)
            scope.coroutineContext.job.cancelAndJoin()
        }
        apps.install(TvApp("com.a", "A"), TvApp("com.b", "B"))
        opened { repo ->
            for (name in listOf("com.tv", "com.a", "com.b")) repo.togglePin(name)
            repo.restoreToGrid("com.a", repo.removeFromGrid("com.a"))
        }
        opened { repo -> assertEquals(listOf("com.tv", "com.a", "com.b"), repo.catalog.first().dock.map { it.packageName }) }
    }

    @Test
    fun `an added app enters the grid and the lists of apps, an app to add enters none`() = runTest {
        val repo = follow()
        val listed = mutableListOf<List<TvApp>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.allApps.collect { listed += it } }
        apps.reads.clear()
        repo.addToGrid("com.phone")
        runCurrent()
        assertEquals(Catalog(emptyList(), listOf(tv, phone)), published.last())
        repo.removeFromGrid("com.tv")
        runCurrent()
        assertEquals(Catalog(emptyList(), listOf(phone), listOf(tv)), published.last())
        repo.removeFromGrid("com.phone")
        runCurrent()
        assertEquals(Catalog(emptyList(), emptyList(), listOf(tv, phone)), published.last())
        assertEquals(listOf(listOf(tv), listOf(tv, phone), listOf(tv)), listed)
        assertEquals(emptyList<String>(), apps.reads)
    }

    @Test
    fun `the first catalog comes complete from the lists kept at the last start`() = runTest {
        val store = testDataStore()
        LauncherPrefs(store).setCachedApps(InstalledApps(listOf(tv.copy(system = true)), listOf(phone)))
        follow(store)
        assertEquals(listOf(tv.copy(system = true), tv).map { Catalog(emptyList(), listOf(it), listOf(phone)) }, published)
        assertEquals(InstalledApps(listOf(tv), listOf(phone)), LauncherPrefs(store).cachedApps.first())
    }

    @Test
    fun `the lists kept by the previous version still show the grid at once`() = runTest {
        val store = testDataStore()
        store.edit { it[stringPreferencesKey("cached_apps")] = "com.tv\tTv\tcom.tv.Main\ncom.bare\tBare\t" }
        assertEquals(InstalledApps(listOf(tv.copy(activityName = "com.tv.Main"), TvApp("com.bare", "Bare"))), LauncherPrefs(store).cachedApps.first())
        store.edit { it[stringPreferencesKey("cached_apps")] = "" }
        assertEquals(null, LauncherPrefs(store).cachedApps.first())
    }

    @Test
    fun `a name on several lines is kept without breaking the list`() = runTest {
        val prefs = LauncherPrefs(testDataStore())
        prefs.setCachedApps(InstalledApps(listOf(tv.copy(label = "Two\nlines")), listOf(phone)))
        assertEquals(InstalledApps(listOf(tv.copy(label = "Two lines")), listOf(phone)), prefs.cachedApps.first())
    }

    @Test
    fun `a reading that fails keeps what is known`() = runTest {
        val repo = follow()
        val known = published.last()
        apps.install(tv.copy(label = "Renamed"), phone.copy(label = "Renamed"))
        apps.failing = setOf("com.tv", TV, ORDINARY)
        changes.emit(PackageChange.One("com.tv"))
        changes.emit(PackageChange.All)
        runCurrent()
        assertEquals(known, published.last())
        apps.failing = setOf(ORDINARY)
        apps.install(TvApp("com.phone", "Phone"))
        changes.emit(PackageChange.All)
        runCurrent()
        assertEquals(Catalog(emptyList(), listOf(TvApp("com.phone", "Phone"), tv.copy(label = "Renamed"))), repo.catalog.first())
    }

    @Test
    fun `an empty reading does not empty a known grid`() = runTest {
        val store = testDataStore()
        LauncherPrefs(store).setCachedApps(InstalledApps(listOf(tv), listOf(phone)))
        apps.uninstall("com.tv")
        follow(store)
        assertEquals(listOf(Catalog(emptyList(), listOf(tv), listOf(phone))), published)
        assertEquals(InstalledApps(listOf(tv), listOf(phone)), LauncherPrefs(store).cachedApps.first())
    }

    @Test
    fun `without any known list only the hidden apps can be added and the grid does not wait`() = runTest {
        apps.failing = setOf(ORDINARY)
        val repo = follow()
        repo.removeFromGrid("com.tv")
        assertEquals(Catalog(emptyList(), emptyList(), listOf(tv)), repo.catalog.first())
    }

    @Test
    fun `without any reading the grid is empty and keeps nothing for the next start`() = runTest {
        apps.failing = setOf(TV)
        val store = testDataStore()
        follow(store)
        assertEquals(listOf(Catalog(emptyList(), emptyList())), published)
        assertEquals(null, LauncherPrefs(store).cachedApps.first())
    }

    @Test
    fun `apps that cannot be kept for the next start are still shown`() = runTest {
        val stored = testDataStore()
        follow(object : DataStore<Preferences> by stored {
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw IOException("full")
        })
        apps.install(TvApp("com.news", "News"))
        changes.emit(PackageChange.One("com.news"))
        runCurrent()
        assertEquals(listOf("com.news", "com.tv"), published.last().grid.map { it.packageName })
    }
}
