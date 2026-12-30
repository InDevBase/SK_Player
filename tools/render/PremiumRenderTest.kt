package com.skplayer.app.ui.b2

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/** Render actual composables with fixture inputs. This test neither grants ownership nor calls Play. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PremiumRenderTest {
    private fun render(name: String, id: String, light: Boolean, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            activity.setContent {
                B2Theme(light, id) {
                    Box(Modifier.fillMaxSize().background(LocalB2Colors.current.bg)) { content() }
                }
            }
            shadowOf(Looper.getMainLooper()).idleFor(250, TimeUnit.MILLISECONDS)
            val view = activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            val colors = mutableSetOf<Int>()
            for (x in 0 until image.width step 7) for (y in 0 until image.height step 7) {
                colors.add(image.getPixel(x, y))
            }
            assertTrue("Empty screenshot: $name", colors.size > 20)
            val file = File("build/qa-screens/$name.png")
            checkNotNull(file.parentFile).mkdirs()
            file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            image.recycle()
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun libraryAndSettingsScreens() {
        render("home-empty", "b2", false) { B2HomeContent(emptyList(), B2ViewMode.GRID, {}, {}) }
        render("folder-empty", "b2", false) {
            B2FolderContent(emptyList(), emptyMap(), emptyMap(), emptyMap(), true, 0L, "Name", { _, _ -> }, {}, {})
        }
        render("search-empty", "b2", false) {
            B2SearchContent("demo", emptyList(), emptyList(), emptyMap(), emptyMap(), emptyMap(), true, 0L, {}, { _, _ -> }, {})
        }
        render("playback", "b2", false) { B2PlaybackSettingsContent(true, false, false, {}, {}, {}) }
        render("library", "b2", false) { B2LibrarySettingsContent(null, {}, {}) }
        render("hidden", "b2", false) { B2HiddenFoldersContent(emptyList(), {}, {}) }
        render("about", "b2", false) { B2AboutContent {} }
        for (active in listOf(false, true)) {
            render("network-" + if (active) "premium" else "free", if (active) "gold" else "b2", false) {
                B2NetworkContent("", null, emptyList(), emptyList(), true, true, true, active, null, 0L,
                    {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
    }

    @Test fun premiumScreens() {
        for (active in listOf(false, true)) {
            val id = if (active) "signature" else "b2"
            render("settings-$id", id, false) {
                B2SettingsRootContent({}, active, b2Palette(id).name, false, true, false, false, 0, {})
            }
            render("premium-$id", id, false) { ProInfoSheet(active) {} }
        }
        for (id in listOf("b2", "signature", "amoled", "sapphire", "gold")) {
            render("appearance-$id", id, id == "b2") { B2AppearanceContent(id == "b2", id, {}, {}) }
        }
        render("player-customization", "b2", false) {
            B2PlayerCustomizationContent(
                customization = com.skplayer.app.ui.player4.PlayerCustomization.DEFAULT,
                onChange = {},
                onReset = {},
            )
        }
        // Render Appearance showing all three PlayerStyle previews (free default & premium preview/active)
        render("appearance-style-power-default", "b2", false) {
            B2AppearanceContent(
                light = false,
                paletteId = "b2",
                onThemeChange = {},
                onPaletteChange = {},
                premiumActive = false,
                playerStyleId = com.skplayer.app.ui.player4.PlayerStyle.POWER_PLAYER.id,
            )
        }
        render("appearance-style-modern-preview", "b2", false) {
            B2AppearanceContent(
                light = false,
                paletteId = "b2",
                onThemeChange = {},
                onPaletteChange = {},
                premiumActive = false,
                playerStyleId = com.skplayer.app.ui.player4.PlayerStyle.POWER_PLAYER.id,
                previewStyleId = com.skplayer.app.ui.player4.PlayerStyle.PREMIUM_MODERN.id,
            )
        }
        render("appearance-style-minimal-active", "gold", false) {
            B2AppearanceContent(
                light = false,
                paletteId = "gold",
                onThemeChange = {},
                onPaletteChange = {},
                premiumActive = true,
                playerStyleId = com.skplayer.app.ui.player4.PlayerStyle.CINEMATIC_MINIMAL.id,
            )
        }
    }
}
