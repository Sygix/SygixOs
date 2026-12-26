/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.search

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.R
import fr.sygix.sygixos.assertNoTextIsCut
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.domain.VoiceFailure
import fr.sygix.sygixos.domain.VoiceInput
import fr.sygix.sygixos.domain.VoiceState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DictationTextsTest {
    @get:Rule
    val compose = createComposeRule()

    private val voice = object : VoiceInput {
        lateinit var tell: (VoiceState) -> Unit
        override fun available() = true
        override fun start(onState: (VoiceState) -> Unit) {
            tell = onState
        }
        override fun stop() = Unit
    }

    @Test
    @Config(qualifiers = "en-w960dp-h540dp-xhdpi")
    fun `no text is cut in English`() = checkEachText()

    @Test
    @Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
    fun `no text is cut in French`() = checkEachText()

    @Test
    @Config(qualifiers = "de-w960dp-h540dp-xhdpi")
    fun `no text is cut in German`() = checkEachText()

    @Test
    @Config(qualifiers = "es-w960dp-h540dp-xhdpi")
    fun `no text is cut in Spanish`() = checkEachText()

    @Test
    @Config(qualifiers = "it-w960dp-h540dp-xhdpi")
    fun `no text is cut in Italian`() = checkEachText()

    private fun checkEachText() {
        val search = SearchState()
        val dictation = Dictation(voice, search)
        compose.setContent {
            DictationField(search, dictation, stringResource(R.string.search_apps), Modifier.width(536.dp))
        }
        compose.onNodeWithTag("search-mic").assertExists()
        compose.assertNoTextIsCut("hint")
        compose.runOnIdle(dictation::start)
        (VoiceFailure.entries.map { VoiceState.Ended(failure = it) } + VoiceState.Listening("")).forEach { state ->
            compose.runOnIdle { voice.tell(state) }
            compose.assertNoTextIsCut("$state")
        }
    }
}
