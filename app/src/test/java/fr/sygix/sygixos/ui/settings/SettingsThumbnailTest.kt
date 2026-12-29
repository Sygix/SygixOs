/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.Coil
import coil.ImageLoader
import fr.sygix.sygixos.core.designsystem.SygixColors
import fr.sygix.sygixos.data.AppArtworkSource
import fr.sygix.sygixos.data.AppIconCache
import fr.sygix.sygixos.domain.UpNextContentKey
import fr.sygix.sygixos.model.UpNextContentType
import fr.sygix.sygixos.model.TvApp
import fr.sygix.sygixos.ui.LocalBackgroundDispatcher
import fr.sygix.sygixos.ui.home.LocalAppArtwork
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class SettingsThumbnailTest {

    @get:Rule
    val compose = createComposeRule()

    private val pm: PackageManager = ApplicationProvider.getApplicationContext<Context>().packageManager
    private val bannerId = 0x7f0a0001
    private val icons = AppIconCache { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }

    @After
    fun resetImageLoader() = Coil.reset()

    private fun install(packageName: String, banner: Boolean) {
        shadowOf(pm).installPackage(
            PackageInfo().apply {
                this.packageName = packageName
                applicationInfo = ApplicationInfo().apply {
                    this.packageName = packageName
                    if (banner) this.banner = bannerId
                }
            },
        )
        if (banner) {
            shadowOf(pm).addDrawableResolution(
                packageName,
                bannerId,
                ShapeDrawable(RectShape()).apply {
                    intrinsicWidth = 32
                    intrinsicHeight = 18
                },
            )
        }
    }

    private fun show(app: TvApp) = show { AppThumbnail(app) }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalAppArtwork provides AppArtworkSource(pm, Dispatchers.Unconfined),
                LocalBackgroundDispatcher provides Dispatchers.Unconfined,
                LocalAppIcons provides icons,
            ) {
                content()
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `row thumbnail shows the tv banner of the app`() {
        install("com.banner", banner = true)
        show(TvApp("com.banner", "Banner"))
        compose.onNodeWithTag("app-banner-com.banner", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("app-icon-com.banner", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `row thumbnail falls back to the centred icon without a banner`() {
        install("com.plain", banner = false)
        show(TvApp("com.plain", "Plain"))
        compose.onNodeWithTag("app-icon-com.plain", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("app-banner-com.plain", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the icon of a row keeps the background of the tiles, focused or not`() {
        install("com.plain", banner = false)
        val app = TvApp("com.plain", "Plain")
        val row = FocusRequester()
        show {
            PreferenceRow("Plain", enabled = true, onClick = {}, focusRequester = row, leading = { AppThumbnail(app) }) {}
        }
        fun background(): Int {
            val icon = compose.onNodeWithTag("app-thumbnail-com.plain", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            return compose.onRoot().captureToImage().asAndroidBitmap().getPixel(icon.left.toInt() + 8, icon.center.y.toInt())
        }
        assertEquals(SygixColors.TileBackground.toArgb(), background())
        compose.runOnIdle { row.requestFocus() }
        compose.waitForIdle()
        assertEquals(SygixColors.TileBackground.toArgb(), background())
    }

    @Test
    fun `removed content thumbnail replaces its placeholder once the image is loaded`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Coil.setImageLoader(ImageLoader.Builder(context).interceptorDispatcher(Dispatchers.Main.immediate).dispatcher(Dispatchers.Main.immediate).allowHardware(false).build())
        val file = File.createTempFile("thumb", ".png", context.cacheDir)
        file.outputStream().use { Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val row = HiddenContentRow(UpNextContentKey(UpNextContentType.MOVIE, "Film"), "Film", emptyList(), file.toURI().toString())
        val placeholder = "hidden-content-thumbnail-${row.key.serialized}-placeholder"
        compose.setContent { HiddenContentLine(row, focusEnabled = true, focusRequester = remember { FocusRequester() }, onFocused = {}, onRestore = {}) }
        compose.onNodeWithTag(placeholder, useUnmergedTree = true).assertDoesNotExist()
        file.delete()
    }
}
