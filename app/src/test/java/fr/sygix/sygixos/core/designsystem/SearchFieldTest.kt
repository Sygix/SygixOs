/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import android.text.InputType.TYPE_CLASS_TEXT
import android.text.InputType.TYPE_MASK_CLASS
import android.text.InputType.TYPE_MASK_VARIATION
import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.FLAG_SOFT_KEYBOARD
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import fr.sygix.sygixos.changeWindowFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SearchFieldTest(private val window: String) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val search = SearchState()
    private val text get() = search.text
    private lateinit var view: View
    private val inputMethods get() = compose.activity.getSystemService(InputMethodManager::class.java)
    private val keyboard get() = shadowOf(inputMethods)

    @Composable
    private fun Screen() {
        val initial = remember { FocusRequester() }
        view = LocalView.current
        InitialFocus(initial)
        Column(Modifier.width(500.dp)) {
            Target("above")
            Row {
                Target("before")
                SearchField(search, HINT, Modifier.width(300.dp).focusRequester(initial))
                Target("after")
            }
            Target("below")
            if (text.isEmpty()) Target("last")
        }
    }

    @Composable
    private fun Target(tag: String) = Box(Modifier.testTag(tag).size(40.dp).tvFocusable().tvClickable({}))

    private fun open() {
        compose.setContent { if (window == PANEL) TvDialog("window", {}, Dimens.OnboardingWidth) { Screen() } else Screen() }
        compose.runOnIdle { view.changeWindowFocus(true) }
        field().assertIsFocused()
    }

    private fun field() = compose.onNodeWithTag("search-field")

    private fun press(key: Key, on: String = "search-field") {
        compose.onNodeWithTag(on).performKeyInput { keyDown(key); keyUp(key) }
        compose.waitForIdle()
    }

    private fun returnToField() {
        compose.runOnIdle { search.requestFocus() }
        field().assertIsFocused()
    }

    private fun shown(expected: String) = compose.onNodeWithTag("search-text", useUnmergedTree = true).assertTextEquals(expected)

    private fun cursor() = field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange].end

    private fun receives(): Boolean = compose.runOnIdle { view.onCheckIsTextEditor() }

    private fun keyboardSends(sent: String) = compose.runOnIdle {
        val connection = checkNotNull(view.onCreateInputConnection(EditorInfo()))
        assertTrue(connection.commitText(sent, 1))
    }

    @Test
    fun `focus opens nothing and OK opens the keyboard`() {
        open()
        shown(HINT)
        assertFalse(receives())
        assertFalse(keyboard.isSoftInputVisible)
        listOf(Key.DirectionCenter, Key.Enter).forEach { ok ->
            press(ok)
            assertTrue(receives())
            assertTrue(keyboard.isSoftInputVisible)
            field().performImeAction()
            compose.waitForIdle()
            assertFalse(receives())
            assertFalse(keyboard.isSoftInputVisible)
            field().assertIsFocused()
        }
    }

    @Test
    fun `a text sent letter by letter or at once is shown and kept when the keyboard closes`() {
        open()
        press(Key.DirectionCenter)
        "met".forEach { keyboardSends("$it") }
        assertEquals("met", text)
        shown("met")
        keyboardSends("eo france")
        assertEquals("meteo france", text)
        field().performImeAction()
        shown("meteo france")
        field().assertIsFocused()
    }

    @Test
    fun `a text dictated with the keyboard changes the list at once and leaves the keyboard open`() {
        open()
        press(Key.DirectionCenter)
        val info = EditorInfo()
        val connection = compose.runOnIdle { checkNotNull(view.onCreateInputConnection(info)) }
        assertEquals(TYPE_CLASS_TEXT, info.inputType and (TYPE_MASK_CLASS or TYPE_MASK_VARIATION))
        assertNull(info.privateImeOptions)
        fun assertReceived(expected: String) {
            compose.waitForIdle()
            assertEquals(expected, text)
            shown(expected)
            compose.onNodeWithTag("last").assertDoesNotExist()
            field().assertIsFocused()
            assertTrue(keyboard.isSoftInputVisible)
            assertTrue(receives())
        }
        listOf("meteo", "meteo de").forEach { heard ->
            compose.runOnIdle { connection.setComposingText(heard, 1) }
            assertReceived(heard)
        }
        compose.runOnIdle { connection.commitText("Météo de France", 1) }
        assertReceived("Météo de France")
    }

    @Test
    fun `each arrow moves the focus and never the cursor`() {
        open()
        listOf("", "netflix").forEach { typed ->
            compose.runOnIdle { search.write(typed) }
            mapOf(Key.DirectionUp to "above", Key.DirectionDown to "below", Key.DirectionLeft to "before", Key.DirectionRight to "after").forEach { (arrow, target) ->
                press(arrow)
                compose.onNodeWithTag(target).assertIsFocused()
                returnToField()
                assertEquals(typed.length, cursor())
            }
        }
    }

    @Test
    fun `an arrow of the keyboard moves the cursor`() {
        open()
        press(Key.DirectionCenter)
        keyboardSends("arte")
        field().performKeyPress(KeyEvent(android.view.KeyEvent(0, 0, ACTION_DOWN, KEYCODE_DPAD_LEFT, 0, 0, 0, 0, FLAG_SOFT_KEYBOARD)))
        field().assertIsFocused()
        assertEquals(3, cursor())
    }

    @Test
    fun `once back has closed the keyboard OK opens it again and arrows leave the field`() {
        open()
        press(Key.DirectionCenter)
        keyboardSends("arte")
        compose.runOnIdle { inputMethods.hideSoftInputFromWindow(view.windowToken, 0) }
        assertFalse(keyboard.isSoftInputVisible)
        press(Key.DirectionCenter)
        assertTrue(keyboard.isSoftInputVisible)
        compose.runOnIdle { inputMethods.hideSoftInputFromWindow(view.windowToken, 0) }
        press(Key.DirectionLeft)
        compose.onNodeWithTag("before").assertIsFocused()
        returnToField()
        assertFalse(receives())
        shown("arte")
        assertEquals(4, cursor())
    }

    @Test
    fun `a text set by the screen replaces the text and the keyboard goes on after it`() {
        open()
        press(Key.DirectionCenter)
        keyboardSends("arte")
        field().performImeAction()
        compose.runOnIdle { search.write("prime") }
        shown("prime")
        press(Key.DirectionCenter)
        keyboardSends(" video")
        assertEquals("prime video", text)
    }

    @Test
    fun `back clears the text and gives the focus to the field and is left to the screen without text`() {
        open()
        compose.runOnIdle { search.write("arte") }
        press(Key.DirectionDown)
        assertTrue(compose.runOnIdle(search::onBack))
        field().assertIsFocused()
        shown(HINT)
        assertFalse(compose.runOnIdle(search::onBack))
    }

    @Test
    fun `leaving SygixOs closes the keyboard and keeps the text and the focus`() {
        open()
        press(Key.DirectionCenter)
        keyboardSends("arte")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertFalse(receives())
        shown("arte")
        field().assertIsFocused()
    }

    @Test
    fun `a screen reader opens the keyboard`() {
        open()
        press(Key.DirectionDown)
        field().performSemanticsAction(SemanticsActions.OnClick)
        field().assertIsFocused()
        assertTrue(receives())
    }

    companion object {
        private const val HINT = "Rechercher une application"
        private const val PANEL = "panel"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun windows() = listOf("page", PANEL)
    }
}
