/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.sygix.sygixos.domain.GridChoices
import fr.sygix.sygixos.domain.InstalledApps
import fr.sygix.sygixos.domain.LauncherSystemStore
import fr.sygix.sygixos.domain.RemovedUpNextContent
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.domain.UpNextMemory
import fr.sygix.sygixos.model.BootStartState
import fr.sygix.sygixos.model.LauncherSystemPreferences
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.model.UpNextPosition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val Context.dataStore by preferencesDataStore(name = "launcher")

class LauncherPrefs(
    private val store: DataStore<Preferences>,
    private val clock: () -> Long = System::currentTimeMillis,
) : LauncherSystemStore, UpNextMemory {

    constructor(context: Context, clock: () -> Long = System::currentTimeMillis) : this(context.dataStore, clock)

    private fun <T> projection(select: (Preferences) -> T): Flow<T> = store.data.map(select).distinctUntilChanged()

    private val upNextVisibleKey = booleanPreferencesKey("up_next_visible")
    private val upNextPositionKey = stringPreferencesKey("up_next_position")
    private val visualMotionKey = booleanPreferencesKey("visual_motion")

    val upNextVisible: Flow<Boolean> = projection { it[upNextVisibleKey] ?: true }
    val upNextPosition: Flow<UpNextPosition> = projection { prefs ->
        UpNextPosition.entries.firstOrNull { it.name == prefs[upNextPositionKey] }
            ?: UpNextPosition.BEFORE_APPS
    }

    val visualMotion: Flow<Boolean> = projection { it[visualMotionKey] ?: true }

    suspend fun setVisualMotion(enabled: Boolean) {
        store.edit { it[visualMotionKey] = enabled }
    }

    suspend fun setUpNextVisible(visible: Boolean) {
        store.edit { it[upNextVisibleKey] = visible }
    }

    suspend fun setUpNextPosition(position: UpNextPosition) {
        store.edit { it[upNextPositionKey] = position.name }
    }

    private val upNextOpenedKey = stringPreferencesKey("up_next_opened")
    private val upNextRemovedKey = stringPreferencesKey("up_next_removed")

    override val opened: Flow<Map<UpNextContentKey, Long>> = projection(::readOpened).retryingReads()

    override val removed: Flow<List<RemovedUpNextContent>> = projection(::readRemoved).retryingReads()

    override suspend fun recordOpened(key: UpNextContentKey, at: Long) {
        store.edit { prefs -> writeOpened(prefs, readOpened(prefs) + (key to at)) }
    }

    override suspend fun pruneOpened(keep: (UpNextContentKey) -> Boolean) {
        store.edit { prefs ->
            val current = readOpened(prefs)
            val kept = current.filterKeys(keep)
            if (kept.size != current.size) writeOpened(prefs, kept)
        }
    }

    override suspend fun addRemoved(content: RemovedUpNextContent) {
        store.edit { prefs -> writeRemoved(prefs, readRemoved(prefs).filterNot { it.key == content.key } + content) }
    }

    override suspend fun restoreRemoved(key: UpNextContentKey) {
        store.edit { prefs -> writeRemoved(prefs, readRemoved(prefs).filterNot { it.key == key }) }
    }

    override suspend fun enrich(links: List<fr.sygix.sygixos.domain.UpNextIdentityLink>) {
        if (links.isEmpty()) return
        store.edit { prefs ->
            val opened = readOpened(prefs)
            val removed = readRemoved(prefs)
            val nextOpened = fr.sygix.sygixos.domain.UpNextIdentityMigration.opened(opened, links)
            val nextRemoved = fr.sygix.sygixos.domain.UpNextIdentityMigration.removed(removed, links)
            if (opened != nextOpened) writeOpened(prefs, nextOpened)
            if (removed != nextRemoved) writeRemoved(prefs, nextRemoved)
        }
    }

    private fun readOpened(prefs: Preferences): Map<UpNextContentKey, Long> =
        prefs[upNextOpenedKey]?.split(LINE).orEmpty().mapNotNull { line ->
            val parts = line.split(FIELD)
            val key = parts.firstOrNull()?.let(UpNextContentKey::parse)
            val at = parts.getOrNull(1)?.toLongOrNull()
            if (parts.size != 2 || key == null || at == null) null else key to at
        }.toMap()

    private fun writeOpened(prefs: MutablePreferences, opened: Map<UpNextContentKey, Long>) {
        if (opened.isEmpty()) prefs.remove(upNextOpenedKey)
        else prefs[upNextOpenedKey] = opened.entries.joinToString(LINE) { (key, at) -> "${key.serialized}$FIELD$at" }
    }

    private fun readRemoved(prefs: Preferences): List<RemovedUpNextContent> =
        prefs[upNextRemovedKey]?.split(LINE).orEmpty().mapNotNull { line ->
            val parts = line.split(FIELD)
            val key = parts.firstOrNull()?.let(UpNextContentKey::parse)
            val at = parts.getOrNull(4)?.toLongOrNull()
            if (parts.size != 5 || key == null || at == null) {
                null
            } else {
                RemovedUpNextContent(
                    key = key,
                    title = parts[1].ifEmpty { key.title },
                    packages = parts[2].split(LIST).filter { it.isNotEmpty() },
                    imageUrl = parts[3].ifEmpty { null },
                    removedAt = at,
                )
            }
        }.distinctBy { it.key }

    private fun writeRemoved(prefs: MutablePreferences, removed: List<RemovedUpNextContent>) {
        if (removed.isEmpty()) {
            prefs.remove(upNextRemovedKey)
        } else {
            prefs[upNextRemovedKey] = removed.joinToString(LINE) { content ->
                listOf(
                    content.key.serialized,
                    content.title.clean(),
                    content.packages.joinToString(LIST),
                    content.imageUrl.orEmpty().clean(),
                    content.removedAt.toString(),
                ).joinToString(FIELD)
            }
        }
    }

    private fun String.clean(): String = replace(Regex("[\\t\\n\\r]"), " ")

    private val pinnedKey = stringSetPreferencesKey("pinned_apps")
    private val orderKey = stringPreferencesKey("grid_order")
    private val addedKey = stringSetPreferencesKey("added_apps")
    private val appsKey = stringPreferencesKey("cached_apps")
    private val ordinaryAppsKey = stringPreferencesKey("cached_ordinary_apps")
    private val disabledSourcesKey = stringSetPreferencesKey("disabled_sources")
    private val hiddenKey = stringSetPreferencesKey("hidden_apps")
    private val hiddenDatesKey = stringPreferencesKey("hidden_apps_dates")
    private val guideSeenKey = booleanPreferencesKey("launcher_guide_seen")
    private val bootStartEnabledKey = booleanPreferencesKey("boot_start_enabled")
    private val bootStartEnabledAtKey = intPreferencesKey("boot_start_enabled_at_boot")
    private val bootStartObservedAtKey = intPreferencesKey("boot_start_observed_at_boot")
    private val accessibilityConnectedAtKey = intPreferencesKey("accessibility_connected_at_boot")

    override val launcherSystem: Flow<LauncherSystemPreferences> = projection { prefs ->
        LauncherSystemPreferences(
            guideSeen = prefs[guideSeenKey] ?: false,
            bootStart = BootStartState(
                enabled = prefs[bootStartEnabledKey] ?: false,
                enabledAtBoot = prefs[bootStartEnabledAtKey],
                observedAtBoot = prefs[bootStartObservedAtKey],
            ),
            accessibilityConnectedAtBoot = prefs[accessibilityConnectedAtKey],
        )
    }

    override suspend fun markLauncherGuideSeen() {
        store.edit { it[guideSeenKey] = true }
    }

    override suspend fun setBootStartEnabled(enabled: Boolean, currentBoot: Int?) {
        store.edit { prefs ->
            if (enabled && prefs[bootStartEnabledKey] != true) {
                if (currentBoot != null) prefs[bootStartEnabledAtKey] = currentBoot
                else prefs.remove(bootStartEnabledAtKey)
                prefs.remove(bootStartObservedAtKey)
            }
            prefs[bootStartEnabledKey] = enabled
            if (!enabled) {
                prefs.remove(bootStartEnabledAtKey)
                prefs.remove(bootStartObservedAtKey)
            }
        }
    }

    override suspend fun recordBootStartObserved(currentBoot: Int?) {
        if (currentBoot == null) return
        store.edit { it[bootStartObservedAtKey] = currentBoot }
    }

    override suspend fun recordAccessibilityConnected(currentBoot: Int) {
        store.edit { it[accessibilityConnectedAtKey] = currentBoot }
    }

    val disabledSources: Flow<Set<String>> = projection { it[disabledSourcesKey] ?: emptySet() }

    val gridChoices: Flow<GridChoices> = projection(::readGrid)

    val hiddenWithDates: Flow<Map<String, Long?>> = projection { prefs ->
        val dates = hiddenDates(prefs)
        (prefs[hiddenKey] ?: emptySet()).associateWith { dates[it] }
    }

    suspend fun updateDisabledSources(transform: (Set<String>) -> Set<String>) {
        store.edit { prefs -> prefs[disabledSourcesKey] = transform(prefs[disabledSourcesKey] ?: emptySet()) }
    }

    suspend fun updateGrid(transform: (GridChoices) -> GridChoices): GridChoices {
        val now = clock()
        var before = GridChoices()
        store.edit { prefs ->
            before = readGrid(prefs)
            val after = transform(before)
            prefs[pinnedKey] = after.pinned.toSet()
            prefs[orderKey] = after.order.joinToString(LINE)
            prefs[addedKey] = after.added
            writeHidden(prefs, after.hidden, hiddenDates(prefs) + (after.hidden - before.hidden).associateWith { now })
        }
        return before
    }

    private fun readGrid(prefs: Preferences) = GridChoices(
        pinned = prefs[pinnedKey].orEmpty().toList(),
        order = prefs[orderKey]?.split(LINE).orEmpty().filter { it.isNotEmpty() },
        hidden = prefs[hiddenKey].orEmpty(),
        added = prefs[addedKey].orEmpty(),
    )

    val cachedApps: Flow<InstalledApps?> = projection { prefs ->
        val tv = readApps(prefs[appsKey], forTv = true)
        val ordinary = prefs[ordinaryAppsKey]
        if (tv.isEmpty() && ordinary == null) null else InstalledApps(tv, readApps(ordinary, forTv = false))
    }

    private fun readApps(cached: String?, forTv: Boolean): List<TvApp> = cached?.split(LINE).orEmpty().mapNotNull { line ->
        val parts = line.split(FIELD)
        if (parts.size < 2 || parts[0].isEmpty()) null
        else TvApp(
            packageName = parts[0],
            label = parts[1],
            activityName = parts.getOrNull(2)?.takeIf { it.isNotEmpty() },
            system = parts.getOrNull(3).toBoolean(),
            forTv = forTv,
        )
    }

    private fun hiddenDates(prefs: Preferences): Map<String, Long> =
        prefs[hiddenDatesKey]?.split(LINE).orEmpty().mapNotNull { line ->
            val parts = line.split(FIELD)
            val date = parts.getOrNull(1)?.toLongOrNull()
            if (parts[0].isEmpty() || date == null) null else parts[0] to date
        }.toMap()

    private fun writeHidden(prefs: MutablePreferences, hidden: Set<String>, dates: Map<String, Long>) {
        prefs[hiddenKey] = hidden
        val kept = dates.filterKeys { it in hidden }
        if (kept.isEmpty()) {
            prefs.remove(hiddenDatesKey)
        } else {
            prefs[hiddenDatesKey] = kept.entries.joinToString(LINE) { (pkg, date) -> "$pkg$FIELD$date" }
        }
    }

    suspend fun setCachedApps(apps: InstalledApps) {
        store.edit { prefs ->
            prefs[appsKey] = writeApps(apps.tv)
            prefs[ordinaryAppsKey] = writeApps(apps.ordinary)
        }
    }

    private fun writeApps(apps: List<TvApp>): String = apps.joinToString(LINE) {
        listOf(it.packageName, it.label.clean(), it.activityName.orEmpty(), it.system).joinToString(FIELD)
    }

    private companion object {
        const val LINE = "\n"
        const val FIELD = "\t"
        const val LIST = ","
    }
}

fun LauncherPrefs.followedSystem(): LauncherSystemStore = object : LauncherSystemStore by this {
    override val launcherSystem = this@followedSystem.launcherSystem.catch { failure ->
        emit(LauncherSystemPreferences(guideSeen = true))
        throw failure
    }.retryingReads()
}
