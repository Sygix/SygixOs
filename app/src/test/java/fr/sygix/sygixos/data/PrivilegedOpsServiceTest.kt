/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivilegedOpsServiceTest {
    private val received = mutableListOf<String>()
    private val runner = CommandRunner { received += it; CommandOutcome(0, "done") }

    @Test fun commandOutsideTheListIsRefusedWithoutRunning() {
        val reply = PrivilegedReply.decode(PrivilegedReply.handle("reboot", runner))
        assertEquals(PrivilegedReply.Refused, reply?.code)
        val injected = PrivilegedReply.decode(PrivilegedReply.handle("cmd appops write-settings; reboot", runner))
        assertEquals(PrivilegedReply.Refused, injected?.code)
        assertTrue(received.isEmpty())
    }

    @Test fun allowedCommandRunsAndReturnsCodeThenOutput() {
        assertEquals("0\ndone", PrivilegedReply.handle("cmd appops write-settings", runner))
        assertEquals(listOf("cmd appops write-settings"), received)
    }

    @Test fun replyKeepsMultilineOutputAndRejectsGarbage() {
        assertEquals(CommandOutcome(2, "a\nb"), PrivilegedReply.decode(PrivilegedReply.encode(CommandOutcome(2, "a\nb"))))
        assertEquals(CommandOutcome(0, ""), PrivilegedReply.decode("0"))
        assertNull(PrivilegedReply.decode("oops\nx"))
        assertNull(PrivilegedReply.decode(null))
    }

    @Test fun processRunnerSendsTheCommandToAShellAndReturnsExitCodeAndCombinedOutput() {
        val started = mutableListOf<ProcessBuilder>()
        val process = FakeProcess("out\nerr\n", exitCode = 3)
        val outcome = ProcessCommandRunner(timeoutMs = 200, outputMs = 0) { started += it; process }.run("cmd appops write-settings")
        assertEquals(listOf("sh", "-c", "cmd appops write-settings"), started.single().command())
        assertTrue(started.single().redirectErrorStream())
        assertEquals(CommandOutcome(3, "out\nerr\n"), outcome)
        assertFalse(process.killed)
    }

    @Test fun processRunnerKillsCommandsPastTheDeadline() {
        val process = FakeProcess("begun", exitCode = null)
        val outcome = ProcessCommandRunner(timeoutMs = 200, outputMs = 0) { process }.run("cmd appops write-settings")
        assertEquals(CommandOutcome(PrivilegedReply.Timeout, "begun"), outcome)
        assertEquals(200L, process.waitedMs)
        assertTrue(process.killed)
    }

    private class FakeProcess(output: String, private val exitCode: Int?) : Process() {
        var waitedMs = 0L
        var killed = false
        private val output = output.byteInputStream()
        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean = (exitCode != null).also { waitedMs = unit.toMillis(timeout) }
        override fun destroyForcibly(): Process = apply { killed = true }
        override fun getInputStream(): InputStream = output
        override fun getErrorStream(): InputStream = InputStream.nullInputStream()
        override fun getOutputStream(): OutputStream = OutputStream.nullOutputStream()
        override fun waitFor(): Int = error("Waits without a deadline")
        override fun exitValue(): Int = exitCode ?: throw IllegalThreadStateException()
        override fun destroy() = error("Not forcible")
    }
}
