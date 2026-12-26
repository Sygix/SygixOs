/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.search

import android.Manifest.permission.RECORD_AUDIO
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.SearchField
import fr.sygix.sygixos.core.designsystem.SearchMessage
import fr.sygix.sygixos.core.designsystem.SearchState
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.focusPill
import fr.sygix.sygixos.core.designsystem.rememberPillPaint
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.core.designsystem.tvFocusable
import fr.sygix.sygixos.domain.VoiceFailure
import fr.sygix.sygixos.domain.VoiceState

@Composable
internal fun DictationField(
    search: SearchState,
    dictation: Dictation?,
    hint: String,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    enabled: Boolean = true,
    onFieldFocused: (Boolean) -> Unit = {},
    onMicFocused: (Boolean) -> Unit = {},
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(MicGap)) {
        SearchField(search, hint, fieldModifier.focusProperties { canFocus = enabled }.weight(1f), onFieldFocused, dictation?.message())
        if (dictation != null) MicButton(dictation, enabled, onMicFocused)
    }
}

@Composable
private fun Dictation.message(): SearchMessage? = when (val state = state) {
    VoiceState.Starting -> null
    is VoiceState.Listening -> if (state.text.isEmpty()) SearchMessage(stringResource(R.string.dictation_speak), prompt = true) else null
    is VoiceState.Ended -> state.failure?.let { SearchMessage(stringResource(it.message)) }
}

@get:StringRes
private val VoiceFailure.message: Int
    get() = when (this) {
        VoiceFailure.NOTHING_HEARD -> R.string.dictation_nothing_heard
        VoiceFailure.NOT_ALLOWED -> R.string.dictation_not_allowed
        VoiceFailure.NO_ANSWER -> R.string.dictation_no_answer
    }

@Composable
private fun MicButton(dictation: Dictation, enabled: Boolean, onFocused: (Boolean) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val colors = rememberPillPaint(focused, rest = SygixColors.PillRest)
    val description = stringResource(R.string.dictation_mic)
    val listening = stringResource(R.string.dictation_listening)
    val focus = LocalFocusManager.current
    DictationLife(dictation)
    Box(
        Modifier
            .testTag("search-mic")
            .semantics {
                role = Role.Button
                contentDescription = description
                if (dictation.listening) stateDescription = listening
                onClick { dictation.toggle() }
            }
            .size(Dimens.SearchFieldHeight)
            .focusPill(colors, RoundedCornerShape(Dimens.SettingsRowCorner))
            .drawBehind {
                if (!dictation.listening) return@drawBehind
                val halo = MicHalo.toPx()
                inset(-halo) { drawRoundRect(SygixColors.PillFocus, alpha = HALO_ALPHA, cornerRadius = CornerRadius(Dimens.SettingsRowCorner.toPx() + halo)) }
            }
            .onKeyEvent { event ->
                val toField = event.key == Key.DirectionLeft
                if (toField && event.type == KeyEventType.KeyDown) focus.moveFocus(FocusDirection.Left)
                toField || event.key == Key.DirectionRight
            }
            .tvFocusable(
                focusRequester = dictation.mic,
                onFocused = {
                    focused = it
                    dictation.onMic = it
                    if (!it) dictation.stop()
                    onFocused(it)
                },
                admits = { enabled || dictation.wanted },
            )
            .tvClickable(onClick = { dictation.toggle() }),
        contentAlignment = Alignment.Center,
    ) {
        MicGlyph(Modifier.size(MicSize), colors.content)
    }
}

@Composable
private fun DictationLife(dictation: Dictation) {
    val context = LocalContext.current
    val window = LocalWindowInfo.current
    val permission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (!granted) dictation.refuse() else if (dictation.wanted && window.isWindowFocused) dictation.start()
    }
    LaunchedEffect(dictation, dictation.wanted, window.isWindowFocused) {
        when {
            !window.isWindowFocused -> dictation.pause()
            !dictation.wanted -> Unit
            context.checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED -> dictation.start()
            else -> permission.launch(RECORD_AUDIO)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { dictation.pause() }
    DisposableEffect(dictation) { onDispose { dictation.stop() } }
}

@Composable
private fun MicGlyph(modifier: Modifier, color: ColorProducer) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        val stroke = Stroke(unit * 1.4f, cap = StrokeCap.Round)
        drawRoundRect(color(), Offset(unit * 9, unit * 2), Size(unit * 6, unit * 12), CornerRadius(unit * 2), stroke)
        drawArc(color(), 0f, 180f, false, Offset(unit * 5, unit * 4.5f), Size(unit * 14, unit * 14), style = stroke)
        drawLine(color(), Offset(unit * 12, unit * 18.5f), Offset(unit * 12, unit * 22), stroke.width, StrokeCap.Round)
    }
}

private val MicGap = 8.dp
private val MicSize = 18.dp
private val MicHalo = 5.dp
private const val HALO_ALPHA = 0.3f
