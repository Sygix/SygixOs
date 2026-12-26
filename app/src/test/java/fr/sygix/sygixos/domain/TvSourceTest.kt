/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSourceTest {
    private fun hdmi(number: Int, name: String? = "HDMI $number", customName: String? = null, hidden: Boolean = false) =
        TvInput("tv/.Hdmi/HW$number", hdmi = true, name = name, customName = customName, hidden = hidden)

    private fun device(address: String, port: Int, name: String?, customName: String? = null, hidden: Boolean = false) =
        TvInput("tv/.Hdmi/HDMI$address", hdmi = true, portId = "tv/.Hdmi/HW$port", name = name, customName = customName, hidden = hidden)

    private fun names(vararg inputs: TvInput) = tvSources(inputs.toList()).map { it.name to it.portName }

    @Test
    fun `HDMI ports come first in the order of the TV, then the other inputs`() {
        val inputs = listOf(
            TvInput("tv/.Av/HW3", hdmi = false, name = "AV"),
            hdmi(10),
            TvInput("tv/.Av/HW1", hdmi = false, name = "Component"),
            hdmi(2),
            hdmi(9),
        )
        val expected = listOf("HDMI 2", "HDMI 9", "HDMI 10", "Component", "AV")
        assertEquals(expected, tvSources(inputs).map { it.name })
        assertEquals(expected, tvSources(inputs.reversed()).map { it.name })
    }

    @Test
    fun `a name given by the user wins over the device, then the port`() {
        assertEquals(listOf("HDMI 1" to "HDMI 1"), names(hdmi(1)))
        assertEquals(listOf("Console" to "HDMI 1"), names(hdmi(1, customName = "Console")))
        assertEquals(listOf("Player" to "HDMI 1"), names(hdmi(1), device("100004", 1, "Player")))
        assertEquals(listOf("Console" to "HDMI 1"), names(hdmi(1, customName = "Console"), device("100004", 1, "Player")))
        assertEquals(listOf("Blu-ray" to "HDMI 1"), names(hdmi(1, customName = "Console"), device("100004", 1, "Player", "Blu-ray")))
        assertEquals(listOf("HDMI 1" to "HDMI 1"), names(hdmi(1), device("100004", 1, name = null)))
        assertEquals(listOf("HDMI 1" to "HDMI 1"), names(hdmi(1, customName = "HDMI 1")))
    }

    @Test
    fun `an input the TV leaves unnamed keeps its rank among the inputs of its kind, hidden ones included`() {
        val rows = tvSources(listOf(
            hdmi(7, name = null), hdmi(6, name = null, hidden = true), hdmi(5, name = null), TvInput("tv/.Av/HW1", hdmi = false), device("200004", 7, name = null),
        ))
        assertEquals(listOf(Triple("tv/.Hdmi/HW5", null, 1), Triple("tv/.Hdmi/HW7", null, 3), Triple("tv/.Av/HW1", null, 1)), rows.map { Triple(it.portId, it.name, it.rank) })
        assertEquals(listOf("Player" to null), names(hdmi(1, name = null), device("100004", 1, "Player")))
    }

    @Test
    fun `a connected device takes the only row of its port`() {
        val rows = tvSources(listOf(device("200004", 2, "Player"), hdmi(1), hdmi(2)))
        assertEquals(
            listOf(
                TvSource("tv/.Hdmi/HW1", "tv/.Hdmi/HW1", hdmi = true, name = "HDMI 1", portName = "HDMI 1", rank = 1),
                TvSource("tv/.Hdmi/HDMI200004", "tv/.Hdmi/HW2", hdmi = true, name = "Player", portName = "HDMI 2", rank = 2),
            ),
            rows,
        )
    }

    @Test
    fun `several devices behind one port leave the row to the port`() {
        val rows = tvSources(listOf(hdmi(1), device("110004", 1, "Player"), device("120008", 1, "Console")))
        assertEquals(listOf(TvSource("tv/.Hdmi/HW1", "tv/.Hdmi/HW1", hdmi = true, name = "HDMI 1", portName = "HDMI 1", rank = 1)), rows)
    }

    @Test
    fun `a device whose port is not declared keeps its own row`() {
        assertEquals(listOf("HDMI 1" to "HDMI 1", "Player" to "Player"), names(device("200004", 2, "Player"), hdmi(1)).sortedBy { it.first })
    }

    @Test
    fun `a hidden input is absent`() {
        assertTrue(names(hdmi(1, hidden = true)).isEmpty())
        assertTrue(names(hdmi(1, hidden = true), device("100004", 1, "Player")).isEmpty())
        assertEquals(listOf("HDMI 1" to "HDMI 1"), names(hdmi(1), device("100004", 1, "Player", hidden = true)))
        assertTrue(tvSources(emptyList()).isEmpty())
    }
}
