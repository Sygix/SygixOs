/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoRealTimeTest {
    private val forbidden = Regex("""\b(Thread|SystemClock)\.sleep\b|\b(waitUntil\w*|ProcessBuilder|getRuntime)\(""")

    @Test
    fun `no test sleeps, polls the real clock or starts a process`() {
        val sources = File("src/test/java").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(sources.any { it.name == "NoRealTimeTest.kt" })
        assertEquals(emptyList<String>(), sources.flatMap { file ->
            file.readLines().filter(forbidden::containsMatchIn).map { "${file.name}: ${it.trim()}" }
        })
    }
}
