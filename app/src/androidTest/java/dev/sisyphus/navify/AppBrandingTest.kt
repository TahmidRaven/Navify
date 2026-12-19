package dev.sisyphus.navify

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AppBrandingTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun launcherAndThemedIconsResolveToNewAdaptiveResources() {
        assertEquals(R.mipmap.ic_launcher, context.applicationInfo.icon)
        val drawable = context.packageManager.getApplicationIcon(context.packageName)
        assertTrue(drawable is AdaptiveIconDrawable)
        val adaptive = drawable as AdaptiveIconDrawable
        assertNotNull(adaptive.foreground)
        if (android.os.Build.VERSION.SDK_INT >= 33) assertNotNull(adaptive.monochrome)
        if (InstrumentationRegistry.getArguments().getString("requireScreenshots") == "true") {
            val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            try {
                drawable.setBounds(0, 0, 512, 512)
                drawable.draw(Canvas(bitmap))
                File(context.getExternalFilesDir(null), "app-icon-native.png").outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { bitmap.recycle() }
        }
    }

    @Test fun notificationGlyphHasTransparentMarginsAndWhiteCore() {
        // Inspect the packaged alpha glyph without adding Canvas/density interpolation.
        val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.ic_stat_navify,
            BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 })!!
        try {
            var visible = 0
            var transparent = 0
            var whiteCore = 0
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                val color = bitmap.getPixel(x, y)
                if (Color.alpha(color) == 0) transparent++ else {
                    visible++
                    // Android density interpolation can round partially transparent edges.
                    assertEquals(Color.red(color), Color.green(color))
                    assertEquals(Color.red(color), Color.blue(color))
                    if (Color.alpha(color) == 255) {
                        assertEquals(255, Color.red(color))
                        whiteCore++
                    }
                }
            }
            assertTrue(visible > 100)
            assertTrue(whiteCore > 100)
            assertTrue(transparent > visible)
        } finally { bitmap.recycle() }
    }
}
