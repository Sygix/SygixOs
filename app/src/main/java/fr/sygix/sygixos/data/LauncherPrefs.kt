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
    private val appsKey = stringPreferencesKey("cached_apps")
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

    val pinned: Flow<Set<String>> = projection { it[pinnedKey] ?: emptySet() }

    val disabledSources: Flow<Set<String>> = projection { it[disabledSourcesKey] ?: emptySet() }

    val hidden: Flow<Set<String>> = projection { it[hiddenKey] ?: emptySet() }

    val hiddenWithDates: Flow<Map<String, Long?>> = projection { prefs ->
        val dates = hiddenDates(prefs)
        (prefs[hiddenKey] ?: emptySet()).associateWith { dates[it] }
    }

    suspend fun updateDisabledSources(transform: (Set<String>) -> Set<String>) {
        store.edit { prefs -> prefs[disabledSourcesKey] = transform(prefs[disabledSourcesKey] ?: emptySet()) }
    }

    suspend fun updatePinned(transform: (Set<String>) -> Set<String>) {
        store.edit { prefs -> prefs[pinnedKey] = transform(prefs[pinnedKey] ?: emptySet()) }
    }

    suspend fun updateGridOrder(transform: (order: List<String>, hidden: Set<String>) -> List<String>) {
        store.edit { prefs ->
            val current = prefs[orderKey]?.split(LINE)?.filter { it.isNotEmpty() } ?: emptyList()
            prefs[orderKey] = transform(current, prefs[hiddenKey] ?: emptySet()).joinToString(LINE)
        }
    }

    val gridOrder: Flow<List<String>> = projection { prefs ->
        prefs[orderKey]?.split(LINE)?.filter { it.isNotEmpty() } ?: emptyList()
    }

    val cachedApps: Flow<List<TvApp>> = projection { prefs ->
        prefs[appsKey]?.split(LINE).orEmpty().mapNotNull { line ->
            val parts = line.split(FIELD)
            if (parts.size < 2 || parts[0].isEmpty()) null
            else TvApp(packageName = parts[0], label = parts[1], activityName = parts.getOrNull(2)?.takeIf { it.isNotEmpty() })
        }
    }

    suspend fun hideApps(vararg packages: String) {
        val now = clock()
        store.edit { prefs -> hide(prefs, packages.toSet(), now) }
    }

    suspend fun unhideApps(vararg packages: String) {
        store.edit { prefs -> unhide(prefs, packages.toSet()) }
    }

    suspend fun toggleHidden(packageName: String) {
        val now = clock()
        store.edit { prefs ->
            val packages = setOf(packageName)
            if (packageName in (prefs[hiddenKey] ?: emptySet())) unhide(prefs, packages) else hide(prefs, packages, now)
        }
    }

    private fun hide(prefs: MutablePreferences, packages: Set<String>, now: Long) {
        writeHidden(prefs, (prefs[hiddenKey] ?: emptySet()) + packages, hiddenDates(prefs) + packages.associateWith { now })
        prefs[pinnedKey] = (prefs[pinnedKey] ?: emptySet()) - packages
    }

    private fun unhide(prefs: MutablePreferences, packages: Set<String>) {
        writeHidden(prefs, (prefs[hiddenKey] ?: emptySet()) - packages, hiddenDates(prefs))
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

    suspend fun setGridOrder(order: List<String>) {
        store.edit { it[orderKey] = order.joinToString(LINE) }
    }

    suspend fun setCachedApps(apps: List<TvApp>) {
        store.edit { prefs ->
            prefs[appsKey] = apps.joinToString(LINE) { listOf(it.packageName, it.label, it.activityName.orEmpty()).joinToString(FIELD) }
        }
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
