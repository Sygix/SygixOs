/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.ComponentName
import android.content.res.Resources
import android.view.KeyEvent
import fr.sygix.sygixos.domain.FirmwareKeys
import fr.sygix.sygixos.domain.RemoteKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

class FirmwareKeyTable(
    private val resources: Resources,
    private val keyCodeOf: (String) -> Int = KeyEvent::keyCodeFromString,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun read(): FirmwareKeys = withContext(dispatcher) {
        try {
            val id = resources.getIdentifier("global_keys", "xml", "android")
            if (id == 0) FirmwareKeys.Absent else resources.getXml(id).use { FirmwareKeys.Table(parse(it)) }
        } catch (failure: Exception) {
            FirmwareKeys.Unreadable(failure)
        }
    }

    internal fun parse(xml: XmlPullParser): Map<RemoteKey, String> {
        while (xml.next() != XmlPullParser.START_TAG) {
            if (xml.eventType == XmlPullParser.END_DOCUMENT) throw XmlPullParserException("empty key table")
        }
        if (xml.name != "global_keys") throw XmlPullParserException("unexpected key table")
        if (xml.getAttributeValue(null, "version") != SUPPORTED_VERSION) return emptyMap()
        return buildMap {
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG || xml.name != "key") continue
                val key = xml.getAttributeValue(null, "keyCode")?.let(keyCodeOf)?.let { RemoteKey.of(it) } ?: continue
                val component = xml.getAttributeValue(null, "component")?.let(ComponentName::unflattenFromString) ?: continue
                put(key, component.packageName)
            }
        }
    }

    private companion object {
        const val SUPPORTED_VERSION = "1"
    }
}
