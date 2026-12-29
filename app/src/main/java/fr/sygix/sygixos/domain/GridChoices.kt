/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

data class GridPlace(val nextInGrid: List<String>, val nextInDock: List<String>?)

data class GridChoices(
    val pinned: List<String> = emptyList(),
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val added: Set<String> = emptySet(),
) {
    fun hide(packageName: String): GridChoices =
        copy(hidden = hidden + packageName, added = added - packageName, pinned = pinned - packageName)

    fun unhide(packages: Collection<String>): GridChoices = copy(hidden = hidden - packages.toSet())

    fun add(packageName: String, installed: InstalledApps, names: Comparator<String>): GridChoices {
        if (!installed.isOrdinary(packageName)) return unhide(listOf(packageName))
        val unplaced = installed.ofLauncher(added).filter { it.packageName !in order }
        val shown = order + AppCatalog.grid(unplaced, names).map { it.packageName }
        return copy(order = shown - packageName + packageName, added = added + packageName, hidden = hidden - packageName)
    }

    fun remove(packageName: String, installed: InstalledApps): GridChoices =
        if (!installed.isOrdinary(packageName)) hide(packageName)
        else copy(order = order - packageName, added = added - packageName, pinned = pinned - packageName)

    fun placeOf(packageName: String): GridPlace = GridPlace(
        nextInGrid = order.after(packageName),
        nextInDock = if (packageName in pinned) pinned.after(packageName) else null,
    )

    fun restore(packageName: String, place: GridPlace, installed: InstalledApps, names: Comparator<String>): GridChoices {
        val added = add(packageName, installed, names)
        val back = if (installed.isOrdinary(packageName)) added.copy(order = added.order.moveBefore(place.nextInGrid, packageName)) else added
        val dock = AppCatalog.dock(installed.shown(back), back.pinned)
        return if (place.nextInDock == null || dock.size >= AppCatalog.MAX_DOCK) back
        else back.copy(pinned = back.pinned.moveBefore(place.nextInDock, packageName))
    }

    private fun List<String>.after(packageName: String): List<String> = dropWhile { it != packageName }.drop(1)

    private fun List<String>.moveBefore(next: List<String>, packageName: String): List<String> {
        val others = this - packageName
        val index = others.indexOfFirst { it in next }
        return if (index < 0) others + packageName else others.take(index) + packageName + others.drop(index)
    }
}
