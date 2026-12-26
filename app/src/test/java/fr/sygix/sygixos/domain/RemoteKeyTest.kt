/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteKeyTest {
    @Test
    fun `two buttons sharing an Android code are two keys when their scan codes differ`() {
        assertNotEquals(RemoteKey.of(196, 485), RemoteKey.of(196, 490))
        assertEquals(RemoteKey.of(196, 485), RemoteKey.of(196, 485))
    }

    @Test
    fun `scan codes that carry no information are ignored`() {
        assertNull(RemoteKey.of(83, 0)?.scanCode)
        assertEquals(RemoteKey.of(83), RemoteKey.of(83, 240))
        assertEquals(233, RemoteKey.of(83, 233)?.scanCode)
    }

    @Test
    fun `an unknown key exists only through a distinctive scan code`() {
        assertNull(RemoteKey.of(KeyEvent.KEYCODE_UNKNOWN, 0))
        assertNull(RemoteKey.of(KeyEvent.KEYCODE_UNKNOWN, 240))
        assertNotNull(RemoteKey.of(KeyEvent.KEYCODE_UNKNOWN, 377))
    }

    @Test
    fun `navigation keys can never be a remote key whatever their scan code`() {
        listOf(
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
        ).forEach {
            assertNull(RemoteKey.of(it))
            assertNull(RemoteKey.of(it, 353))
        }
    }

    @Test
    fun `a lookup prefers the exact button then the Android code alone`() {
        val values = mapOf(key(196, 485) to "exact", key(196) to "code", key(0, 377) to "unmapped")
        assertEquals("exact", values.matching(key(196, 485)))
        assertEquals("code", values.matching(key(196, 490)))
        assertEquals("code", values.matching(key(196)))
        assertEquals("unmapped", values.matching(key(0, 377)))
        assertNull(values.matching(key(0, 378)))
        assertNull(mapOf(key(196, 485) to "exact").matching(key(196)))
    }

    @Test
    fun `a pressed button already listed with its scan code is this line`() {
        assertEquals(key(176, 141), key(176, 141).among(setOf(key(176), key(176, 141))))
        assertEquals(key(176, 141), key(176, 141).among(setOf(key(176, 141))))
    }

    @Test
    fun `a pressed button is the line of its Android code when no scan code tells them apart`() {
        assertEquals(key(176), key(176, 141).among(setOf(key(176), key(191, 141))))
        assertEquals(key(176), key(176).among(setOf(key(176))))
    }

    @Test
    fun `a pressed button is a new key when nothing listed matches it`() {
        assertEquals(key(176, 141), key(176, 141).among(emptySet()))
        assertEquals(key(176, 141), key(176, 141).among(setOf(key(176, 200))))
        assertEquals(key(176, 141), key(176, 141).among(setOf(key(176), key(176, 200))))
        assertEquals(key(0, 377), key(0, 377).among(setOf(key(0, 378))))
    }

    @Test
    fun `key codes are the ones Android defines`() {
        assertEquals(
            listOf(
                KeyEvent.KEYCODE_UNKNOWN, KeyEvent.KEYCODE_NOTIFICATION, KeyEvent.KEYCODE_TV, KeyEvent.KEYCODE_GUIDE,
                KeyEvent.KEYCODE_SETTINGS, KeyEvent.KEYCODE_TV_INPUT, KeyEvent.KEYCODE_BUTTON_3, KeyEvent.KEYCODE_BUTTON_4,
                KeyEvent.KEYCODE_BUTTON_6, KeyEvent.KEYCODE_BUTTON_7, KeyEvent.KEYCODE_BUTTON_8,
            ),
            listOf(
                KeyCodes.UNKNOWN, KeyCodes.NOTIFICATION, KeyCodes.TV, KeyCodes.GUIDE,
                KeyCodes.SETTINGS, KeyCodes.TV_INPUT, KeyCodes.BUTTON_3, KeyCodes.BUTTON_4,
                KeyCodes.BUTTON_6, KeyCodes.BUTTON_7, KeyCodes.BUTTON_8,
            ),
        )
    }

    private fun key(keyCode: Int, scanCode: Int = 0) = checkNotNull(RemoteKey.of(keyCode, scanCode))
}
