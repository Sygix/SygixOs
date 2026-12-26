/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

data class TvInput(
    val id: String,
    val hdmi: Boolean,
    val portId: String? = null,
    val hidden: Boolean = false,
    val customName: String? = null,
    val name: String? = null,
)

data class TvSource(
    val id: String,
    val portId: String,
    val hdmi: Boolean,
    val name: String?,
    val portName: String?,
    val rank: Int,
)

fun tvSources(inputs: List<TvInput>): List<TvSource> {
    val byId = inputs.associateBy { it.id }
    val groups = inputs.groupBy { byId[it.portId] ?: it }
    return groups.keys.groupBy { it.hdmi }.values
        .flatMap { ports -> ports.sortedWith(tvOrder).mapIndexed { index, port -> port to index + 1 } }
        .filter { (port) -> !port.hidden }
        .map { (port, rank) -> source(port, groups.getValue(port).filter { it != port && !it.hidden }.singleOrNull(), rank) }
        .sortedBy { !it.hdmi }
}

private fun source(port: TvInput, device: TvInput?, rank: Int): TvSource {
    val name = device?.customName ?: port.customName ?: device?.name ?: port.name
    return TvSource(
        id = (device ?: port).id,
        portId = port.id,
        hdmi = port.hdmi,
        name = name,
        portName = port.name?.takeIf { it != name },
        rank = rank,
    )
}

private val tvOrder = compareBy<TvInput>(
    { it.id.trimEnd(Char::isDigit) },
    { it.id.takeLastWhile(Char::isDigit).toLongOrNull() },
    { it.id },
)
