/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import android.view.KeyEvent.FLAG_SOFT_KEYBOARD
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Stable
class SearchState {
    internal val field = FocusRequester()
    internal var value by mutableStateOf(TextFieldValue())
    val text: String get() = value.text

    fun write(text: String) {
        value = TextFieldValue(text, TextRange(text.length))
    }

    fun requestFocus(): Boolean = field.tryRequestFocus()

    fun onBack(): Boolean {
        if (text.isEmpty()) return false
        write("")
        requestFocus()
        return true
    }
}

data class SearchMessage(val text: String, val prompt: Boolean = false)

@Composable
fun SearchField(
    state: SearchState,
    hint: String,
    modifier: Modifier = Modifier,
    onFocused: (Boolean) -> Unit = {},
    message: SearchMessage? = null,
) {
    val text = state.text
    var focused by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val colors = rememberPillPaint(focused, rest = SygixColors.PillRest)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { writing = false }

    fun write() {
        state.requestFocus()
        if (writing) keyboard?.show() else writing = true
    }

    fun onRemoteKey(event: KeyEvent): Boolean {
        val direction = Directions[event.key]
        if (direction == null && event.key !in SelectKeys) return false
        val down = event.type == KeyEventType.KeyDown
        if (direction != null) {
            if (down) focus.moveFocus(direction)
        } else {
            if (pressed && !down) write()
            pressed = down
        }
        return true
    }

    BasicTextField(
        value = state.value,
        onValueChange = { state.value = it },
        modifier = modifier
            .testTag("search-field")
            .semantics { onClick { write(); true } }
            .tvFocusable(
                focusRequester = state.field,
                onFocused = {
                    focused = it
                    if (!it) {
                        writing = false
                        pressed = false
                    }
                    onFocused(it)
                },
            )
            .onPreviewKeyEvent { it.nativeKeyEvent.flags and FLAG_SOFT_KEYBOARD == 0 && onRemoteKey(it) },
        readOnly = !writing,
        textStyle = TextStyles.Row.copy(color = if (writing) SygixColors.OnPill else Color.Transparent),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions { writing = false },
        singleLine = true,
        cursorBrush = SolidColor(SygixColors.OnPill),
    ) { input ->
        Row(
            Modifier
                .fillMaxWidth()
                .focusPill(colors, RoundedCornerShape(Dimens.SettingsRowCorner))
                .height(Dimens.SearchFieldHeight)
                .padding(horizontal = Dimens.SettingsRowPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(IconGap),
        ) {
            SearchGlyph(Modifier.size(IconSize)) { lerp(SygixColors.OnDarkSecondary, SygixColors.OnPill, colors.lift) }
            Box(Modifier.weight(1f)) {
                val typed = writing && text.isNotEmpty()
                Box(if (typed) Modifier.testTag(TextTag).semantics { this.text = AnnotatedString(text) } else Modifier) { input() }
                if (!typed) {
                    FocusText(
                        message?.text ?: text.ifEmpty { hint },
                        TextStyles.Row,
                        if (message?.prompt ?: text.isNotEmpty()) colors.content else colors.secondary,
                        Modifier.testTag(TextTag).semantics { if (message != null) liveRegion = LiveRegionMode.Polite },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun SearchNoResult(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        style = SygixTypography.bodyMedium,
        color = SygixColors.OnDarkSecondary,
        modifier = modifier
            .testTag("search-no-result")
            .heightIn(min = Dimens.SettingsRowHeight)
            .wrapContentHeight()
            .padding(horizontal = Dimens.SettingsRowPadding),
    )
}

@Composable
private fun SearchGlyph(modifier: Modifier, color: ColorProducer) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        val stroke = unit * 1.8f
        drawCircle(color(), unit * 6.5f, Offset(unit * 10.5f, unit * 10.5f), style = Stroke(stroke))
        drawLine(color(), Offset(unit * 15.1f, unit * 15.1f), Offset(unit * 21, unit * 21), stroke, StrokeCap.Round)
    }
}

private const val TextTag = "search-text"
private val Directions = mapOf(
    Key.DirectionUp to FocusDirection.Up,
    Key.DirectionDown to FocusDirection.Down,
    Key.DirectionLeft to FocusDirection.Left,
    Key.DirectionRight to FocusDirection.Right,
)
private val SelectKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
private val IconSize = 16.dp
private val IconGap = 10.dp
