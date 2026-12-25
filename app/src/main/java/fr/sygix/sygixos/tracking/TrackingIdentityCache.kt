/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.tracking

import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class LocalTrackingIdentity(val identity: TrackingIdentity, val parent: TrackingIdentity)

class TrackingIdentityCache(private val file: File?, private val dispatcher: CoroutineDispatcher) {
    private val mutex = Mutex()
    private var values: JSONObject? = null
    private fun values(): JSONObject = values ?: runCatching {
        file?.takeIf { it.exists() && it.length() <= 512 * 1024 }?.readText()?.let(::JSONObject)
    }.getOrNull()?.takeIf { it.optInt("version") == VERSION }?.optJSONObject("entries").orEmptyJson().also { values = it }

    suspend fun get(key: String, fingerprint: String, provider: String = "betaseries"): LocalTrackingIdentity? = withContext(dispatcher) { mutex.withLock {
        val entry = values().optJSONObject("$provider:$key")?.takeIf { it.optString("fingerprint") == fingerprint && it.optString("provider") == provider } ?: return@withLock null
        runCatching {
            val identity = TrackingIdentity(provider, TrackingType.valueOf(entry.getString("type")), entry.getString("id"))
            LocalTrackingIdentity(identity, if (identity.type == TrackingType.EPISODE) TrackingIdentity(provider, TrackingType.SHOW, entry.getString("parent")) else identity)
        }.getOrNull()
    } }

    suspend fun put(key: String, fingerprint: String, content: TrackingContent) = withContext(dispatcher) { mutex.withLock {
        val data = values()
        require(content.identity.provider == content.parent.provider)
        data.put("${content.identity.provider}:$key", JSONObject().put("provider", content.identity.provider).put("fingerprint", fingerprint).put("type", content.identity.type.name).put("id", content.identity.id).put("parent", content.parent.id))
        while (data.length() > 200) data.remove(data.keys().next())
        file?.let {
            val atomic = android.util.AtomicFile(it)
            val output = try { atomic.startWrite() }
            catch (_: Exception) { throw TrackingException(TrackingFailure.STORAGE) }
            try { output.write(JSONObject().put("version", VERSION).put("entries", data).toString().toByteArray()); atomic.finishWrite(output) }
            catch (error: Exception) { atomic.failWrite(output); throw TrackingException(TrackingFailure.STORAGE) }
        }
    } }

    private fun JSONObject?.orEmptyJson() = this ?: JSONObject()

    private companion object {
        const val VERSION = 3
    }
}
