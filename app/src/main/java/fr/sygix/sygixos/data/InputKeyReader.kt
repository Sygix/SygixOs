/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import fr.sygix.sygixos.domain.InputKey
import fr.sygix.sygixos.domain.InputKeyDecoder
import fr.sygix.sygixos.domain.InputKeyEvent
import java.io.FileDescriptor

interface InputFiles {
    fun list(): List<String>?
    fun open(path: String): FileDescriptor?
    fun close(file: FileDescriptor)
    fun read(file: FileDescriptor, into: ByteArray): Int
    fun await(files: Collection<FileDescriptor>, timeoutMs: Int): Set<FileDescriptor>
    fun wake()
    fun watch(changed: () -> Unit): AutoCloseable
}

class InputKeyReader(private val files: InputFiles, private val keys: Set<InputKey>, private val wide: Boolean) {
    private class Device(val path: String, val decoder: InputKeyDecoder)

    private val devices = LinkedHashMap<FileDescriptor, Device>()
    private val bytes = ByteArray(InputKeyDecoder.WideRecord * 64)
    private var watcher: AutoCloseable? = null
    private var opened = 0

    @Volatile private var stale = false

    fun readable(): Boolean {
        val paths = files.list() ?: return false
        return paths.isEmpty() || paths.any { path -> files.open(path)?.let(files::close) != null }
    }

    fun open() {
        watcher = files.watch { stale = true; files.wake() }
        stale = true
    }

    fun close() {
        watcher?.close()
        watcher = null
        stale = false
        devices.keys.toList().forEach(::forget)
    }

    fun wake() = files.wake()

    fun await(timeoutMs: Int): List<InputKeyEvent> {
        if (stale && watcher != null) scan()
        return files.await(devices.keys, timeoutMs).flatMap(::read)
    }

    private fun scan() {
        stale = false
        val known = devices.values.map(Device::path)
        files.list().orEmpty().filterNot(known::contains).forEach { path ->
            val file = files.open(path) ?: return@forEach
            devices[file] = Device(path, InputKeyDecoder(opened++, keys, wide))
        }
    }

    private fun read(file: FileDescriptor): List<InputKeyEvent> {
        val decoder = devices[file]?.decoder ?: return emptyList()
        val length = files.read(file, bytes)
        if (length >= 0) return decoder.decode(bytes, length)
        forget(file)
        stale = true
        return decoder.releaseAll()
    }

    private fun forget(file: FileDescriptor) {
        devices.remove(file)
        files.close(file)
    }
}
