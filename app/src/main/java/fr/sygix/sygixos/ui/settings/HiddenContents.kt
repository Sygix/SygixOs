/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.Dimens
import fr.sygix.sygixos.core.designsystem.FocusTargets
import fr.sygix.sygixos.core.designsystem.FocusText
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.core.designsystem.TextStyles
import fr.sygix.sygixos.core.designsystem.focusPill
import fr.sygix.sygixos.core.designsystem.rememberPillPaint
import fr.sygix.sygixos.core.designsystem.tvClickable
import fr.sygix.sygixos.core.designsystem.tvFocusable
import fr.sygix.sygixos.data.ArtworkEvent
import fr.sygix.sygixos.data.ArtworkFailure
import fr.sygix.sygixos.domain.UpNextArtworkQuality
import fr.sygix.sygixos.model.ProgramArtwork
import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.ui.home.UpNextGlyph
import fr.sygix.sygixos.ui.home.artworkEvent

internal fun LazyListScope.hiddenContents(state: HiddenContentsState, actions: HiddenContentsActions, focusEnabled: Boolean, focus: FocusTargets) {
    if (state.rows.isEmpty()) return
    item(key = HiddenContentsState.TITLE) { SettingsGroupTitle(stringResource(R.string.hidden_group_upnext), "hidden-group-upnext") }
    itemsIndexed(state.shown, key = { _, row -> row.line }) { index, row ->
        if (index > 0) Spacer(Modifier.height(RowSpacing))
        HiddenContentLine(
            row = row,
            focusEnabled = focusEnabled,
            focusRequester = focus.bind(row.line),
            onFocused = { actions.onFocused(row.line) },
            onRestore = { actions.onRestore(row.key) },
            modifier = Modifier.lineOf(focus, row.line),
        )
    }
    if (state.more > 0) item(key = HiddenContentsState.MORE) {
        Spacer(Modifier.height(RowSpacing))
        ShowMoreRow(
            count = state.more,
            tag = "hidden-show-more-upnext",
            focusEnabled = focusEnabled,
            focusRequester = focus.bind(HiddenContentsState.MORE),
            onFocused = { actions.onFocused(HiddenContentsState.MORE) },
            onClick = actions.onExpand,
            modifier = Modifier.lineOf(focus, HiddenContentsState.MORE),
        )
    }
}

@Composable
internal fun HiddenContentLine(
    row: HiddenContentRow,
    focusEnabled: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = rememberPillPaint(focused)
    val key = row.key.serialized
    val type = stringResource(
        if (row.key.type == UpNextContentType.EPISODE) R.string.hidden_content_series else R.string.hidden_content_movie,
    )
    val detail = if (row.apps.isEmpty()) {
        type
    } else {
        type + stringResource(R.string.hero_details_separator) + row.apps.joinToString(stringResource(R.string.hidden_content_apps_separator))
    }
    Row(
        modifier
            .testTag("hidden-content-row-$key")
            .fillMaxWidth()
            .tvFocusable(
                focusRequester = focusRequester,
                enabled = focusEnabled,
                onFocused = {
                    focused = it
                    if (it) onFocused()
                },
            )
            .tvClickable(onClick = onRestore)
            .focusPill(colors, RowShape)
            .heightIn(min = RowHeight)
            .padding(horizontal = RowPadding, vertical = RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContentThumbnail(row.imageUrl, "hidden-content-thumbnail-$key", row.sourcePackage)
        Spacer(Modifier.width(RowGap))
        Column(Modifier.weight(1f)) {
            FocusText(row.title, style = if (colors.emphasized) TextStyles.RowFocused else TextStyles.Row, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            FocusText(detail, style = TextStyles.RowSecondary, color = colors.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (focused) {
            Spacer(Modifier.width(RowGap))
            FocusText(
                stringResource(R.string.hidden_content_restore),
                style = TextStyles.RowState,
                color = colors.tertiary,
                modifier = Modifier.testTag("hidden-content-action-$key"),
            )
        }
    }
}

@Composable
private fun ContentThumbnail(imageUrl: String?, tag: String, sourcePackage: String?) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val source = sourcePackage?.let { ProgramArtwork(it, listOfNotNull(imageUrl), "removed:$imageUrl") }
    val event = artworkEvent(source)
    val request = remember(context, density, imageUrl, sourcePackage, event) { with(density) {
        ImageRequest.Builder(context).data(source ?: imageUrl)
            .size(Dimens.SettingsThumbWidth.roundToPx(), Dimens.SettingsThumbHeight.roundToPx()).build()
    } }
    var previous by remember(imageUrl, sourcePackage) { mutableStateOf<AsyncImagePainter.State.Success?>(null) }
    val painter = key(source?.identity, (event as? ArtworkEvent.ImageReady)?.version) {
        rememberAsyncImagePainter(request, contentScale = ContentScale.Crop, onState = { if (it is AsyncImagePainter.State.Success) previous = it })
    }
    LaunchedEffect(event) {
        if (event is ArtworkEvent.ImageExpired ||
            event is ArtworkEvent.ImageFailed && event.cause == ArtworkFailure.QUALITY) previous = null
    }
    val displayed = painter.state as? AsyncImagePainter.State.Success ?: previous
    Box(
        Modifier
            .testTag(tag)
            .size(Dimens.SettingsThumbWidth, Dimens.SettingsThumbHeight)
            .clip(RoundedCornerShape(Dimens.SettingsThumbCorner))
            .background(SygixColors.TileBackground),
    ) {
        if (displayed != null) {
            Image(displayed.painter, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val icon = UpNextArtworkQuality.placeholderIcon(Dimens.UpNextPlaceholderIcon.value, Dimens.SettingsThumbHeight.value).dp
            Box(Modifier.fillMaxWidth().fillMaxHeight(PlaceholderArea).align(Alignment.TopCenter).testTag("$tag-placeholder"), contentAlignment = Alignment.Center) {
                UpNextGlyph(false, SygixColors.PlaceholderGlyph, Modifier.size(icon))
            }
        }
    }
}

private const val PlaceholderArea = 0.5f
