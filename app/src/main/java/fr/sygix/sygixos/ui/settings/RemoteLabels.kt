/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.view.KeyEvent
import androidx.annotation.StringRes
import fr.sygix.sygixos.R
import fr.sygix.sygixos.data.inAppLanguage
import fr.sygix.sygixos.data.label
import fr.sygix.sygixos.data.port
import fr.sygix.sygixos.domain.KeyOrigin
import fr.sygix.sygixos.domain.KnownKey
import fr.sygix.sygixos.domain.KnownKeys
import fr.sygix.sygixos.domain.RemoteAction
import fr.sygix.sygixos.domain.RemoteButton
import fr.sygix.sygixos.domain.RemoteDecision
import fr.sygix.sygixos.domain.RemoteKey
import fr.sygix.sygixos.domain.SygixScreen
import fr.sygix.sygixos.domain.TvFunction
import fr.sygix.sygixos.domain.TvSource
import java.text.Collator

data class RemoteKeyName(val text: String, val numbered: Boolean = false)

class RemoteLabels(context: Context, private val knownKeys: Map<Int, KnownKey>) {
    private val context = context.inAppLanguage()

    fun text(@StringRes id: Int, vararg arguments: Any): String = context.getString(id, *arguments)

    fun source(source: TvSource): String = source.label(context.resources)

    fun port(source: TvSource): String? = source.port(context.resources)

    val alphabetical: Comparator<String> get() {
        val collator = Collator.getInstance(context.resources.configuration.locales[0])
        return Comparator { first, second -> collator.compare(first, second) }
    }

    fun name(key: RemoteKey): RemoteKeyName {
        val function = knownKeys[key.keyCode]?.takeUnless { it.ambiguous }?.function
        val brand = (function as? RemoteAction.OpenApp)?.let { BrandNames[it.packageName] }
        if (brand != null) return RemoteKeyName(brand)
        KeyNames[key.keyCode]?.let { return RemoteKeyName(text(it)) }
        if (key.keyCode in Digits) return RemoteKeyName((key.keyCode - Digits.first).toString())
        return when (function) {
            KnownKeys.sources -> RemoteKeyName(text(R.string.remote_key_source))
            is RemoteAction.UseTv -> RemoteKeyName(text(if (function.function == TvFunction.SETTINGS) R.string.remote_key_settings else function(function.function)))
            else -> RemoteKeyName(text(R.string.remote_key_number, key.scanCode?.takeIf { key.keyCode == KeyEvent.KEYCODE_UNKNOWN } ?: key.keyCode), numbered = true)
        }
    }

    fun detail(button: RemoteButton, otherApp: String?, sources: List<TvSource>): String {
        val choice = button.choice
        val origin = button.origin
        return when {
            choice != null && button.targetMissing -> missing(choice)
            choice == RemoteAction.KeepOriginal -> original(origin)
            choice == null && origin is KeyOrigin.LeftToOtherApp && otherApp != null -> text(R.string.remote_detail_left, otherApp)
            else -> when (val decision = button.decision) {
                is RemoteDecision.Run -> action(decision.action, sources)
                RemoteDecision.NoEffect -> text(R.string.remote_detail_no_effect)
                RemoteDecision.LeaveToTv -> original(origin)
            }
        }
    }

    fun originalName(origin: KeyOrigin): String? = (origin as? KeyOrigin.Original)?.function?.let(::target)

    fun screen(screen: SygixScreen): String = text(when (screen) {
        SygixScreen.HOME -> R.string.remote_screen_home
        SygixScreen.UP_NEXT -> R.string.upnext_title
        SygixScreen.APPS -> R.string.applications_title
        SygixScreen.SETTINGS -> R.string.settings_title
    })

    @StringRes
    fun function(function: TvFunction): Int = when (function) {
        TvFunction.SETTINGS -> R.string.tv_function_settings
        TvFunction.SOURCES -> R.string.tv_function_sources
        TvFunction.LIVE_TV -> R.string.tv_function_live_tv
        TvFunction.SLEEP -> R.string.tv_function_sleep
        TvFunction.PLAY_PAUSE -> R.string.tv_function_play_pause
        TvFunction.MUTE -> R.string.tv_function_mute
        TvFunction.ASSISTANT -> R.string.tv_function_assistant
    }

    private fun original(origin: KeyOrigin): String =
        originalName(origin)?.let { text(R.string.remote_detail_original, it) } ?: text(R.string.remote_action_origin)

    private fun missing(choice: RemoteAction): String = when (choice) {
        is RemoteAction.OpenApp -> appName(choice.packageName)?.let { text(R.string.remote_detail_app_missing_named, it) }
            ?: text(R.string.remote_detail_app_missing)
        is RemoteAction.UseTv -> text(R.string.remote_detail_unavailable, text(function(choice.function)))
        else -> text(R.string.remote_detail_source_missing)
    }

    private fun action(action: RemoteAction, sources: List<TvSource>): String = when (action) {
        is RemoteAction.OpenApp -> text(R.string.remote_detail_open, target(action))
        is RemoteAction.OpenScreen -> text(R.string.remote_detail_screen, screen(action.screen))
        is RemoteAction.OpenInput -> sources.firstOrNull { it.portId == action.inputId || it.id == action.inputId }?.let(::source) ?: text(R.string.remote_detail_source)
        is RemoteAction.UseTv -> text(function(action.function))
        RemoteAction.ResumeWatching -> text(R.string.remote_action_resume)
        RemoteAction.DoNothing -> text(R.string.remote_action_none)
        RemoteAction.KeepOriginal -> text(R.string.remote_action_origin)
    }

    private fun target(action: RemoteAction): String = when (action) {
        is RemoteAction.OpenApp -> appName(action.packageName) ?: action.packageName
        is RemoteAction.UseTv -> text(function(action.function))
        else -> text(R.string.remote_action_origin)
    }

    private fun appName(packageName: String): String? = context.packageManager.run {
        runCatching { getApplicationLabel(getApplicationInfo(packageName, 0)).toString() }.getOrNull()
    } ?: BrandNames[packageName]

    private companion object {
        val Digits = KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9

        val BrandNames = mapOf(
            "com.google.android.youtube.tv" to "YouTube",
            "com.netflix.ninja" to "Netflix",
            "com.amazon.amazonvideo.livingroom" to "Prime Video",
            "com.disney.disneyplus" to "Disney+",
            "com.tubitv" to "Tubi",
        )

        val KeyNames = mapOf(
            KeyEvent.KEYCODE_NOTIFICATION to R.string.remote_key_notifications,
            KeyEvent.KEYCODE_TV to R.string.remote_key_tv,
            KeyEvent.KEYCODE_GUIDE to R.string.remote_key_guide,
            KeyEvent.KEYCODE_SETTINGS to R.string.remote_key_settings,
            KeyEvent.KEYCODE_TV_INPUT to R.string.remote_key_source,
            KeyEvent.KEYCODE_MENU to R.string.remote_key_menu,
            KeyEvent.KEYCODE_SEARCH to R.string.remote_key_search,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to R.string.tv_function_play_pause,
            KeyEvent.KEYCODE_MEDIA_STOP to R.string.remote_key_stop,
            KeyEvent.KEYCODE_MEDIA_NEXT to R.string.remote_key_next,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS to R.string.remote_key_previous,
            KeyEvent.KEYCODE_MEDIA_REWIND to R.string.remote_key_rewind,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to R.string.remote_key_forward,
            KeyEvent.KEYCODE_MEDIA_PLAY to R.string.remote_key_play,
            KeyEvent.KEYCODE_MEDIA_PAUSE to R.string.remote_key_pause,
            KeyEvent.KEYCODE_MEDIA_RECORD to R.string.remote_key_record,
            KeyEvent.KEYCODE_VOLUME_MUTE to R.string.tv_function_mute,
            KeyEvent.KEYCODE_INFO to R.string.remote_key_info,
            KeyEvent.KEYCODE_CHANNEL_UP to R.string.remote_key_channel_up,
            KeyEvent.KEYCODE_CHANNEL_DOWN to R.string.remote_key_channel_down,
            KeyEvent.KEYCODE_BOOKMARK to R.string.remote_key_favorites,
            KeyEvent.KEYCODE_CAPTIONS to R.string.remote_key_subtitles,
            KeyEvent.KEYCODE_PROG_RED to R.string.remote_key_red,
            KeyEvent.KEYCODE_PROG_GREEN to R.string.remote_key_green,
            KeyEvent.KEYCODE_PROG_YELLOW to R.string.remote_key_yellow,
            KeyEvent.KEYCODE_PROG_BLUE to R.string.remote_key_blue,
            KeyEvent.KEYCODE_ASSIST to R.string.tv_function_assistant,
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK to R.string.remote_key_audio,
            KeyEvent.KEYCODE_LAST_CHANNEL to R.string.remote_key_last_channel,
            KeyEvent.KEYCODE_VOICE_ASSIST to R.string.tv_function_assistant,
            KeyEvent.KEYCODE_TV_TELETEXT to R.string.remote_key_teletext,
            KeyEvent.KEYCODE_ALL_APPS to R.string.applications_title,
        )
    }
}
