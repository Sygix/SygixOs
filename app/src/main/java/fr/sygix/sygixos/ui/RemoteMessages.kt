/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.SygixColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class RemoteMessages(private val context: Context, private val scope: CoroutineScope) {
    private var service: Context? = null
    private var hide: (() -> Unit)? = null
    private var hiding: Job? = null

    fun attach(service: Context) {
        detach()
        this.service = service
    }

    fun detach() {
        hideMessage()
        service = null
    }

    fun showMessage(text: String) {
        hideMessage()
        hide = service?.let { runCatching { showWindow(it, text) }.getOrNull() } ?: showToast(text)
        hiding = scope.launch {
            delay(SHOWN_MS)
            hideMessage()
        }
    }

    private fun hideMessage() {
        hiding?.cancel()
        hide?.let { runCatching(it) }
        hide = null
    }

    private fun showToast(text: String): () -> Unit {
        val toast = Toast.makeText(context, text, Toast.LENGTH_LONG)
        toast.show()
        return toast::cancel
    }

    private fun showWindow(service: Context, text: String): () -> Unit {
        val windows = service.getSystemService(WindowManager::class.java)
        val message = message(service, text)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = service.dp(BOTTOM_DP)
            windowAnimations = android.R.style.Animation_Toast
        }
        windows.addView(message, params)
        return { windows.removeViewImmediate(message) }
    }

    private fun message(service: Context, text: String): View = TextView(service).apply {
        this.text = text
        typeface = resources.getFont(R.font.figtree)
        fontVariationSettings = "'wght' 600"
        gravity = Gravity.CENTER
        maxWidth = service.dp(MAX_WIDTH_DP)
        accessibilityPaneTitle = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        setTextColor(SygixColors.OnDark.toArgb())
        setPadding(service.dp(SIDE_DP), service.dp(EDGE_DP), service.dp(SIDE_DP), service.dp(EDGE_DP))
        background = GradientDrawable().apply {
            setColor(SygixColors.MenuFallback.toArgb())
            setStroke(service.dp(1), SygixColors.GlassBorder.toArgb())
            cornerRadius = service.dp(CORNER_DP).toFloat()
        }
    }

    private fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val SHOWN_MS = 3_500L
        const val TEXT_SP = 14f
        const val MAX_WIDTH_DP = 560
        const val BOTTOM_DP = 40
        const val SIDE_DP = 20
        const val EDGE_DP = 12
        const val CORNER_DP = 16
    }
}
