/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

class FakeShizukuApi : ShizukuApi {
    var binder = true
    var apiVersion = 13
    var permission = true
    var denied = false
    var connectOnBind = true
    var reply: (String) -> String? = { "0\nok" }
    val requests = mutableListOf<Int>()
    val sent = mutableListOf<String>()
    var binds = 0
    var unbinds = 0
    var duringBind: () -> Unit = {}
    val received = mutableListOf<() -> Unit>()
    val dead = mutableListOf<() -> Unit>()
    val results = mutableListOf<(Int, Boolean) -> Unit>()
    var connected: ((PrivilegedOpsRemote) -> Unit)? = null
    var lost: (() -> Unit)? = null

    override fun running() = binder
    override fun version(): Int { check(binder); return apiVersion }
    override fun granted() = binder && permission
    override fun permanentlyDenied() = binder && denied
    override fun request(requestCode: Int) { requests += requestCode }

    override fun onBinderReceived(listener: () -> Unit): AutoCloseable {
        received += listener
        if (binder) listener()
        return AutoCloseable { received -= listener }
    }

    override fun onBinderDead(listener: () -> Unit): AutoCloseable {
        dead += listener
        return AutoCloseable { dead -= listener }
    }

    override fun onPermissionResult(listener: (Int, Boolean) -> Unit): AutoCloseable {
        results += listener
        return AutoCloseable { results -= listener }
    }

    override fun bindOps(connected: (PrivilegedOpsRemote) -> Unit, lost: () -> Unit): AutoCloseable {
        check(binder)
        binds++
        this.connected = connected
        this.lost = lost
        duringBind()
        if (connectOnBind) connect()
        return AutoCloseable { unbinds++ }
    }

    val remoteKeys = mutableListOf<FakeRemoteKeys>()
    var remoteKeysStarts: () -> Boolean = { true }
    var remoteKeysRefused = false

    override fun bindRemoteKeys(connected: (RemoteKeysRemote) -> Unit, lost: () -> Unit): AutoCloseable {
        check(binder && !remoteKeysRefused)
        val service = FakeRemoteKeys(connected, lost, remoteKeysStarts)
        remoteKeys += service
        if (connectOnBind) service.connect()
        return AutoCloseable { service.closed = true }
    }

    fun connect() = connected?.invoke(PrivilegedOpsRemote { sent += it; reply(it) })

    fun receive() { binder = true; received.toList().forEach { it() } }
    fun die() { binder = false; dead.toList().forEach { it() } }
    fun answer(code: Int, granted: Boolean) = results.toList().forEach { it(code, granted) }
}

class FakeRemoteKeys(
    private val connected: (RemoteKeysRemote) -> Unit,
    val lose: () -> Unit,
    private val starts: () -> Boolean,
) : RemoteKeysRemote {
    var closed = false
    var refuse: () -> Unit = {}
    val filtering = mutableListOf<Boolean>()

    fun connect() = connected(this)
    override fun start(unavailable: () -> Unit): Boolean { refuse = unavailable; return starts() }
    override fun setFiltering(active: Boolean) { filtering += active }
}
