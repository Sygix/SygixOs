/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.data

import android.content.Context
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.util.Xml
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import fr.sygix.sygixos.domain.FirmwareKeys
import fr.sygix.sygixos.domain.RemoteKey
import java.io.StringReader
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirmwareKeyTableTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val codes = mapOf(
        "KEYCODE_GUIDE" to KeyEvent.KEYCODE_GUIDE,
        "KEYCODE_TV_INPUT" to KeyEvent.KEYCODE_TV_INPUT,
        "KEYCODE_PAIRING" to KeyEvent.KEYCODE_PAIRING,
        "KEYCODE_HOME" to KeyEvent.KEYCODE_HOME,
    )
    private val table = FirmwareKeyTable(resources, keyCodeOf = { codes[it] ?: KeyEvent.KEYCODE_UNKNOWN })

    private fun parse(xml: String) = table.parse(
        Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(StringReader(xml))
        },
    )

    private fun key(code: Int) = checkNotNull(RemoteKey.of(code))

    @Suppress("DEPRECATION")
    private open class FakeResources(base: Resources, private val id: Int) :
        Resources(base.assets, base.displayMetrics, base.configuration) {
        override fun getIdentifier(name: String?, defType: String?, defPackage: String?) = id
    }

    @Test
    fun `each key is read with the package that handles it`() {
        val packages = parse(
            """
            <global_keys version="1">
                <key keyCode="KEYCODE_GUIDE" component="com.google.android.tv/.receiver.GlobalKeyReceiver" />
                <key keyCode="KEYCODE_TV_INPUT" component="com.google.android.tv/.receiver.GlobalKeyReceiver" />
                <key keyCode="KEYCODE_PAIRING" component="com.android.tv.settings/.GlobalKeyReceiver" dispatchWhenNonInteractive="true" />
            </global_keys>
            """,
        )
        assertEquals(
            mapOf(
                key(KeyEvent.KEYCODE_GUIDE) to "com.google.android.tv",
                key(KeyEvent.KEYCODE_TV_INPUT) to "com.google.android.tv",
                key(KeyEvent.KEYCODE_PAIRING) to "com.android.tv.settings",
            ),
            packages,
        )
    }

    @Test
    fun `entries that Android or SygixOs cannot use are skipped without losing the others`() {
        val packages = parse(
            """
            <global_keys version="1">
                <key keyCode="KEYCODE_VENDOR_ONLY" component="com.example/.Keys" />
                <key keyCode="KEYCODE_HOME" component="com.example/.Keys" />
                <key component="com.example/.Keys" />
                <key keyCode="KEYCODE_TV_INPUT" />
                <key keyCode="KEYCODE_PAIRING" component="not a component" />
                <other keyCode="KEYCODE_TV_INPUT" component="com.example/.Keys" />
                <key keyCode="KEYCODE_GUIDE" component="com.example/.Keys" />
            </global_keys>
            """,
        )
        assertEquals(mapOf(key(KeyEvent.KEYCODE_GUIDE) to "com.example"), packages)
    }

    @Test
    fun `a version Android ignores gives no key`() {
        val entry = """<key keyCode="KEYCODE_GUIDE" component="com.example/.Keys" />"""
        assertTrue(parse("""<global_keys version="2">$entry</global_keys>""").isEmpty())
        assertTrue(parse("<global_keys>$entry</global_keys>").isEmpty())
    }

    @Test
    fun `a damaged or foreign document is an error`() {
        listOf(
            """<global_keys version="1"><key keyCode="KEYCODE_GUIDE" """,
            """<shortcuts version="1" />""",
        ).forEach { xml -> assertThrows(XmlPullParserException::class.java) { parse(xml) } }
    }

    @Test
    fun `the empty table shipped by plain Android is a table`() = runTest {
        assertEquals(FirmwareKeys.Table(emptyMap()), FirmwareKeyTable(resources).read())
    }

    @Test
    fun `a firmware without the table differs from a table that cannot be read`() = runTest {
        assertEquals(FirmwareKeys.Absent, FirmwareKeyTable(FakeResources(resources, id = 0)).read())

        val failure = Resources.NotFoundException()
        val broken = object : FakeResources(resources, id = 1) {
            override fun getXml(id: Int): XmlResourceParser = throw failure
        }
        val result = FirmwareKeyTable(broken).read()
        assertSame(failure, (result as FirmwareKeys.Unreadable).cause)
    }
}
