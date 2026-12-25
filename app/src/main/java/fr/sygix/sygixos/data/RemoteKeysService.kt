/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import android.os.SystemClock
import android.view.ViewConfiguration
import androidx.annotation.Keep
import fr.sygix.sygixos.IRemoteKeys
import fr.sygix.sygixos.IRemoteKeysListener
import fr.sygix.sygixos.domain.VolumeHold
import fr.sygix.sygixos.domain.VolumeKey
import kotlin.concurrent.thread
import kotlin.system.exitProcess

@Keep
class RemoteKeysService @Keep constructor(private val context: Context) : IRemoteKeys.Stub() {
    @Volatile private var loop: RemoteKeysLoop? = null

    @Synchronized
    override fun start(listener: IRemoteKeysListener): Boolean {
        if (loop != null) return true
        val created = runCatching(::create).getOrNull() ?: return false
        listener.asBinder().linkToDeath({ exitProcess(0) }, 0)
        loop = created
        thread(name = "remote-keys") {
            runCatching { while (true) created.step() }
            runCatching { listener.onUnavailable() }
        }
        return true
    }

    override fun setFiltering(active: Boolean) {
        loop?.setFiltering(active)
    }

    override fun destroy() {
        exitProcess(0)
    }

    private fun create(): RemoteKeysLoop? {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return null
        val steps = SystemVolumeSteps.find() ?: return null
        val reader = InputKeyReader(SystemInputFiles(), VolumeKey.entries.mapTo(mutableSetOf(), VolumeKey::input), Process.is64Bit())
        val hold = VolumeHold(steps, ViewConfiguration.getKeyRepeatTimeout().toLong(), ViewConfiguration.getKeyRepeatDelay().toLong())
        return RemoteKeysLoop(reader, hold, SystemClock::uptimeMillis).takeIf { reader.readable() }
    }
}
