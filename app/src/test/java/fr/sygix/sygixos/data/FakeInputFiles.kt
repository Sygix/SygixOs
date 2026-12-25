/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import java.io.FileDescriptor

class FakeInputFiles(private val slept: (Int) -> Unit = {}) : InputFiles {
    var listed: List<String>? = listOf("event0", "event1")
    val refused = mutableSetOf<String>()
    val opened = linkedMapOf<FileDescriptor, String>()
    val pending = mutableMapOf<String, ByteArray?>()
    val timeouts = mutableListOf<Int>()
    var changed: (() -> Unit)? = null
    var opens = 0

    override fun list() = listed
    override fun open(path: String) = if (path in refused) null else FileDescriptor().also { opened[it] = path; opens++ }
    override fun close(file: FileDescriptor) { opened.remove(file) }
    override fun wake() = Unit
    override fun watch(changed: () -> Unit): AutoCloseable { this.changed = changed; return AutoCloseable { this.changed = null } }

    override fun read(file: FileDescriptor, into: ByteArray): Int {
        val bytes = pending.remove(opened.getValue(file)) ?: return -1
        bytes.copyInto(into)
        return bytes.size
    }

    override fun await(files: Collection<FileDescriptor>, timeoutMs: Int): Set<FileDescriptor> {
        timeouts += timeoutMs
        val ready = files.filter { opened[it] in pending }.toSet()
        if (ready.isEmpty()) slept(timeoutMs)
        return ready
    }
}
