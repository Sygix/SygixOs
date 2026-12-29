/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun PanelHeader(
    tag: String,
    title: String,
    description: String? = null,
    descriptionModifier: Modifier = Modifier.testTag("$tag-description"),
    leading: @Composable RowScope.() -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.OnboardingHeaderInsetH, vertical = HeaderPadding),
        verticalArrangement = Arrangement.spacedBy(HeaderGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            leading()
            Text(title, style = TextStyles.SettingsTitle, color = SygixColors.OnDark, modifier = Modifier.testTag("$tag-title"))
        }
        if (description != null) Text(description, style = SygixTypography.bodyMedium, color = SygixColors.OnDarkSecondary, modifier = descriptionModifier)
    }
}

@Composable
fun PanelFooter(tag: String, hint: String, hintTag: String = "$tag-hint", buttons: @Composable RowScope.() -> Unit = {}) {
    val focus = LocalFocusManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .onKeyEvent { event ->
                val direction = when (event.key) {
                    Key.DirectionLeft -> FocusDirection.Left
                    Key.DirectionRight -> FocusDirection.Right
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) focus.moveFocus(direction)
                true
            }
            .heightIn(min = FooterHeight)
            .padding(start = Dimens.OnboardingHeaderInsetH, top = Dimens.OnboardingFooterTop),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FooterGap),
    ) {
        Text(hint, style = TextStyles.RowSecondary, color = SygixColors.OnDarkSecondary, modifier = Modifier.weight(1f).testTag(hintTag))
        buttons()
    }
}

@Composable
fun PanelMessage(
    title: String,
    detail: String?,
    tag: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    background: Color = if (error) ErrorBackground else Color.Transparent,
) {
    Row(
        modifier
            .testTag(tag)
            .semantics(mergeDescendants = true) {}
            .fillMaxWidth()
            .heightIn(min = Dimens.SettingsRowHeight)
            .background(background, RoundedCornerShape(Dimens.SettingsRowCorner))
            .padding(horizontal = Dimens.SettingsRowPadding, vertical = MessagePadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MessageIconGap),
    ) {
        Box(Modifier.size(MessageIcon).background(if (error) SygixColors.Error else SygixColors.PillSelected, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (error) "!" else "i", style = MessageTitle, color = SygixColors.OnDark)
        }
        Column {
            Text(title, style = MessageTitle, color = SygixColors.OnDark, modifier = Modifier.testTag("$tag-title"))
            if (detail != null) Text(detail, style = TextStyles.RowSecondary, color = SygixColors.OnDarkDetails, modifier = Modifier.testTag("$tag-detail"))
        }
    }
}

private val HeaderPadding = 14.dp
private val HeaderGap = 8.dp
private val FooterHeight = 28.dp
private val FooterGap = 12.dp
private val ErrorBackground = SygixColors.Error.copy(alpha = .18f)
private val MessageTitle = TextStyles.HeroSource.copy(fontWeight = FontWeight.Bold)
private val MessageIcon = 22.dp
private val MessageIconGap = 10.dp
private val MessagePadding = 6.dp
