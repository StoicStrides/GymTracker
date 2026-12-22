package com.stoicstrides.exercitium

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RuntimeShader
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import com.stoicstrides.exercitium.ui.fx.GlowFrame
import com.stoicstrides.exercitium.ui.fx.SHADER
import com.stoicstrides.exercitium.ui.fx.flareAt
import com.stoicstrides.exercitium.ui.fx.restAt
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The app goes without its edge light if the shader won't compile, so a mistake in it would never be
 * seen. This sees it. The test renderer ignores values passed to a shader, so they're written into it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class EdgeLightTest {
    private class Page(activity: Activity) : View(activity) {
        val paint = Paint()
        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(PAGE)
            canvas.drawPaint(paint)
        }
    }

    private fun drawn(f: GlowFrame, name: String): Bitmap {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val page = Page(activity)
        activity.setContentView(page)
        shadowOf(Looper.getMainLooper()).idle()
        val density = activity.resources.displayMetrics.density
        var source = SHADER.replace("uniform float2 size;", "const float2 size = float2(${page.width}.0, ${page.height}.0);")
        mapOf(
            "radius" to 36f * density, "time" to 3f, "thick" to f.thick * density, "front" to f.front,
            "power" to f.power, "head" to f.head, "burst" to f.burst, "flash" to f.flash,
        ).forEach { (k, v) -> source = source.replace("uniform float $k;", "const float $k = %.5f;".format(v)) }
        listOf("0.66, 0.55, 1.0", "1.0, 0.83, 0.41", "0.51, 0.43, 0.78", "0.79, 0.72, 1.0").forEachIndexed { i, c ->
            source = source.replace("uniform float4 c$i;", "const float4 c$i = float4($c, 1.0);")
        }
        assertTrue("every value is written in", "uniform" !in source)
        page.paint.shader = RuntimeShader(source)
        page.invalidate()
        shadowOf(Looper.getMainLooper()).idle()
        val b = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(PixelCopy.Request.Builder.ofWindow(page).setSourceRect(Rect(0, 0, b.width, b.height)).setDestinationBitmap(b).build(), { it.run() }) {}
        shadowOf(Looper.getMainLooper()).idle()
        System.getProperty("screens")?.let { dir -> File(dir).mkdirs(); File(dir, "light-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }

    private fun light(b: Bitmap, x: Int, y: Int) = b.getPixel(x, y).let { Color.red(it) + Color.green(it) + Color.blue(it) } - Color.red(PAGE) - Color.green(PAGE) - Color.blue(PAGE)

    @Test
    fun takesItsValuesOnThePhone() {
        val s = RuntimeShader(SHADER)
        s.setFloatUniform("size", 1080f, 2400f)
        listOf("radius", "time", "thick", "front", "power", "head", "burst", "flash").forEach { s.setFloatUniform(it, 1f) }
        (0..3).forEach { s.setFloatUniform("c$it", 0.6f, 0.5f, 1f, 1f) }
    }

    @Test
    fun restLightHugsTheEdgeAndDrains() {
        val full = drawn(restAt(90f, 90f), "rest-full")
        val half = drawn(restAt(30f, 90f), "rest-half")
        val w = full.width
        val h = full.height
        assertTrue("lit at the side", light(full, 3, h / 2) > 60)
        assertTrue("lit at the top to begin with", light(full, w / 2, 3) > 60)
        assertTrue("lit at the bottom all along", light(half, w / 2, h - 4) > 60)
        assertTrue("gone from the top later on", light(half, w / 2, 3) < 12)
        listOf(full, half).forEach { assertEquals("never over the middle of the page", 0, light(it, w / 2, h / 2)) }
    }

    @Test
    fun flareRisesFromTheBottomAndGoes() {
        val early = drawn(flareAt(0.2f), "flare-early")
        val late = drawn(flareAt(0.94f), "flare-late")
        assertTrue(light(early, early.width / 2, early.height - 10) > 200)
        assertTrue(light(early, early.width / 2, early.height / 3) < 12)
        assertTrue(light(late, late.width / 2, late.height - 10) < 40)
        drawn(GlowFrame(front = 1.06f, power = 1.1f, head = 0f, thick = 28f, flash = 0.2f), "best-landing")
        drawn(GlowFrame(front = 0.6f, power = 0.8f, head = 1f, thick = 22f), "finish-closing")
    }

    private companion object {
        val PAGE = 0xFF21170F.toInt()
    }
}
