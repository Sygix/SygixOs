/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RowStateTest {

    @get:Rule
    val compose = createComposeRule()

    private val paint = mutableStateOf(SygixColors.OnDarkSecondary)

    private fun show() {
        compose.setContent {
            Column(Modifier.background(Color.Black)) {
                RowStateKind.entries.forEach { kind ->
                    Box(Modifier.testTag("row-$kind").size(200.dp, 48.dp).semantics(mergeDescendants = true) {}, contentAlignment = Alignment.CenterEnd) {
                        RowState("Fait", kind, ColorProducer { paint.value }, "$kind")
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String): Rect = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun icon(kind: RowStateKind): Rect = bounds("$kind-icon-${kind.name.lowercase()}")

    private fun screen(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()

    private fun Bitmap.drawnAt(kind: RowStateKind, x: Float, y: Float): Int =
        icon(kind).let { getPixel((it.left + x).toInt(), (it.top + y).toInt()) }

    @Test
    fun `each kind has its own icon and the neutral one has none`() {
        show()
        RowStateKind.entries.forEach { compose.assertStateIcon("$it", it) }
    }

    @Test
    fun `the text stays on the right edge, five pixels after the icon frame`() {
        show()
        RowStateKind.entries.forEach { kind ->
            val text = bounds("$kind-state")
            assertEquals(bounds("row-$kind").right, text.right, 0.5f)
            if (kind == RowStateKind.NEUTRAL) return@forEach
            val icon = icon(kind)
            assertEquals(28f, icon.width, 0.5f)
            assertEquals(28f, icon.height, 0.5f)
            assertEquals(5f, text.left - icon.right, 0.5f)
            assertEquals(text.center.y, icon.center.y, 1f)
        }
    }

    @Test
    fun `the icons are the lines of the mockup, in the colour of the text`() {
        show()
        listOf(SygixColors.OnDarkSecondary, SygixColors.OnPillTertiary).forEach { text ->
            compose.runOnIdle { paint.value = text }
            val line = text.compositeOver(Color.Black).toArgb()
            val screen = screen()
            assertEquals(line, screen.drawnAt(RowStateKind.DONE, 11f, 19f))
            assertEquals(line, screen.drawnAt(RowStateKind.RUNNING, 21f, 14f))
            assertEquals(Color.Black.toArgb(), screen.drawnAt(RowStateKind.RUNNING, 8f, 8f))
            assertEquals(line, screen.drawnAt(RowStateKind.PROBLEM, 14f, 13f))
            assertEquals(Color.Black.toArgb(), screen.drawnAt(RowStateKind.PROBLEM, 11f, 18f))
        }
    }

    @Test
    fun `the arc does not move`() {
        compose.mainClock.autoAdvance = false
        show()
        val before = screen()
        compose.mainClock.advanceTimeBy(5_000)
        assertTrue(before.sameAs(screen()))
    }

    @Test
    fun `only the text is read`() {
        show()
        RowStateKind.entries.forEach {
            compose.onNodeWithTag("row-$it").assertTextEquals("Fait").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        }
    }
}

fun ComposeTestRule.assertStateIcon(tag: String, kind: RowStateKind) {
    val shown = (RowStateKind.entries - RowStateKind.NEUTRAL).filter {
        onAllNodesWithTag("$tag-icon-${it.name.lowercase()}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }
    assertEquals(tag, listOf(kind) - RowStateKind.NEUTRAL, shown)
}
