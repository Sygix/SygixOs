/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopbackOnlyTest {
    @Test
    fun `a test can only reach the servers it starts itself`() {
        val host = "${UUID.randomUUID()}.invalid"
        val refused = assertThrows(UnknownHostException::class.java) { InetAddress.getByName(host) }
        assertEquals("Tests have no network: $host", refused.message)
        assertTrue(InetAddress.getByName("localhost").isLoopbackAddress)
    }
}
