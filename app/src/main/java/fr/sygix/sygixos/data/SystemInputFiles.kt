/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.os.FileObserver
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.File
import java.io.FileDescriptor

class SystemInputFiles(private val folder: File = File("/dev/input")) : InputFiles {
    private val waker = Os.pipe().onEach { Os.fcntlInt(it, OsConstants.F_SETFL, OsConstants.O_NONBLOCK) }
    private val signal = ByteArray(16)

    override fun list(): List<String>? = folder.list { _, name -> name.startsWith("event") }?.map { File(folder, it).path }

    override fun open(path: String): FileDescriptor? = try {
        Os.open(path, OsConstants.O_RDONLY or OsConstants.O_NONBLOCK or OsConstants.O_CLOEXEC, 0)
    } catch (_: ErrnoException) {
        null
    }

    override fun close(file: FileDescriptor) {
        runCatching { Os.close(file) }
    }

    override fun read(file: FileDescriptor, into: ByteArray): Int = try {
        Os.read(file, into, 0, into.size).takeIf { it > 0 } ?: -1
    } catch (failure: ErrnoException) {
        if (failure.errno == OsConstants.EAGAIN || failure.errno == OsConstants.EINTR) 0 else -1
    }

    override fun await(files: Collection<FileDescriptor>, timeoutMs: Int): Set<FileDescriptor> {
        val polled = (files + waker.first()).map { file -> StructPollfd().apply { fd = file; events = OsConstants.POLLIN.toShort() } }.toTypedArray()
        try {
            Os.poll(polled, timeoutMs)
        } catch (failure: ErrnoException) {
            if (failure.errno != OsConstants.EINTR) throw failure
            return emptySet()
        }
        if (polled.last().revents.toInt() != 0) read(waker.first(), signal)
        return polled.dropLast(1).filter { it.revents.toInt() != 0 }.mapTo(LinkedHashSet()) { it.fd }
    }

    override fun wake() {
        try {
            Os.write(waker.last(), signal, 0, 1)
        } catch (failure: ErrnoException) {
            if (failure.errno != OsConstants.EAGAIN) throw failure
        }
    }

    override fun watch(changed: () -> Unit): AutoCloseable {
        val observer = object : FileObserver(folder, CREATE or ATTRIB) {
            override fun onEvent(event: Int, path: String?) = changed()
        }
        observer.startWatching()
        return AutoCloseable { observer.stopWatching() }
    }
}
