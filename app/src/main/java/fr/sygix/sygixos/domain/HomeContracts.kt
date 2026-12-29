/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import fr.sygix.sygixos.model.AdbAccessState
import fr.sygix.sygixos.model.HomeScreenSnapshot
import kotlinx.coroutines.flow.StateFlow

const val SygixHomeComponent = "fr.sygix.sygixos/.ui.MainActivity"
const val SygixHomeService = "fr.sygix.sygixos/.data.HomeAccessibilityService"
const val GoogleTvHomePackage = "com.google.android.apps.tv.launcherx"
val StockHomePackages = listOf("com.google.android.tungsten.setupwraith", GoogleTvHomePackage)
val HomeScreenSnapshot.googleTvHome: String? get() = enabledHomes.firstOrNull { it.substringBefore('/') == GoogleTvHomePackage }

interface AdbAccess {
    val state: StateFlow<AdbAccessState>
    fun debugEnabled(): Boolean
    fun previouslyAuthorized(): Boolean = false
    suspend fun connect(): Result<Unit>
    suspend fun execute(command: String): Result<String>
    fun close()
}

fun interface HomeStateReader {
    suspend fun read(): Result<HomeScreenSnapshot>
}

data class VendorBootOutcome(val present: Boolean, val modified: Boolean = false)

interface HomeOperations {
    suspend fun grantVendorBoot(): Result<VendorBootOutcome>
    suspend fun previousHome(): Result<String?>
    suspend fun setHome(component: String = SygixHomeComponent): Result<Unit>
    suspend fun disable(packageName: String): Result<Unit>
    suspend fun restore(packageName: String): Result<Unit>
    suspend fun grantOverlay(): Result<Unit>
    suspend fun settingsRestricted(): Result<Boolean> = Result.failure(UnsupportedOperationException("Restricted settings unavailable"))
    suspend fun allowRestrictedSettings(): Result<Unit> = Result.failure(UnsupportedOperationException("Restricted settings unavailable"))
    suspend fun enableAccessibility(): Result<Unit>
    suspend fun rebindAccessibility(): Result<Unit> = Result.failure(UnsupportedOperationException("Rebind unavailable"))
    suspend fun removeAccessibility(): Result<Unit> = Result.failure(UnsupportedOperationException("Removal unavailable"))
}
