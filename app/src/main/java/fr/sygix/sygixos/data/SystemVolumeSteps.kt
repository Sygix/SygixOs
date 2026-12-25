/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.SystemClock
import android.view.KeyEvent
import fr.sygix.sygixos.domain.VolumeKey
import fr.sygix.sygixos.domain.VolumeSteps
import java.lang.reflect.Method

class SystemVolumeSteps private constructor(private val service: Any, private val handle: Method) : VolumeSteps {
    override fun repeat(key: VolumeKey, count: Int, pressedAt: Long) = send(KeyEvent.ACTION_DOWN, key, count, pressedAt)

    override fun end(key: VolumeKey, pressedAt: Long) = send(KeyEvent.ACTION_UP, key, 0, pressedAt)

    private fun send(action: Int, key: VolumeKey, count: Int, pressedAt: Long) {
        val code = if (key == VolumeKey.UP) KeyEvent.KEYCODE_VOLUME_UP else KeyEvent.KEYCODE_VOLUME_DOWN
        handle.invoke(service, KeyEvent(pressedAt, SystemClock.uptimeMillis(), action, code, count), true, ShellPackage, "SygixOs")
    }

    companion object {
        private const val ShellPackage = "com.android.shell"

        @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
        fun find(): SystemVolumeSteps? = runCatching {
            val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "audio")
            val service = Class.forName("android.media.IAudioService\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            val handle = Class.forName("android.media.IAudioService").getMethod(
                "handleVolumeKey", KeyEvent::class.java, Boolean::class.javaPrimitiveType, String::class.java, String::class.java,
            )
            SystemVolumeSteps(requireNotNull(service), handle)
        }.getOrNull()
    }
}
