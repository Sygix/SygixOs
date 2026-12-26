/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import androidx.core.content.ContextCompat
import fr.sygix.sygixos.domain.KeyFiltering
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

fun Context.broadcasts(action: String): Flow<Unit> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(Unit)
        }
    }
    ContextCompat.registerReceiver(this@broadcasts, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
    awaitClose { unregisterReceiver(receiver) }
}.conflate()

fun InputManager.gamepads(): Flow<Set<Int>> = callbackFlow {
    fun read() = inputDeviceIds.filterTo(mutableSetOf()) { id ->
        getInputDevice(id)?.let { KeyFiltering.isGamepad(it.sources, it.isVirtual) } == true
    }
    val listener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) { trySend(read()) }
        override fun onInputDeviceRemoved(deviceId: Int) { trySend(read()) }
        override fun onInputDeviceChanged(deviceId: Int) { trySend(read()) }
    }
    registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
    send(read())
    awaitClose { unregisterInputDeviceListener(listener) }
}.conflate().distinctUntilChanged()
