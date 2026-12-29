package com.stoicstrides.exercitium

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.scene.*
import com.stoicstrides.exercitium.ui.theme.Palettes
import kotlin.math.abs
import kotlin.math.sin

/** Draws one thing over and over, to find what an emulator can't draw. */
class Scenes : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val case = intent.getStringExtra("case") ?: "nothing"
        val c = Palettes.of(ThemeFamily.RIBBON, false)
        val satin = Satin(c)
        setContent {
            var t by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(Unit) { val s = withFrameNanos { it }; while (true) withFrameNanos { t = (it - s) / 1e9f } }
            Canvas(Modifier.fillMaxSize()) {
                drawRect(c.background)
                val wave = abs(sin(t * 1.3f))
                val s = 48.dp.toPx()
                val (kind, parts) = case.split(":").let { it[0] to (it.getOrNull(1)?.toInt() ?: 31) }
                bowParts = parts
                when (kind) {
                    "full" -> for (i in 0 until 12) bow(Offset(size.width * (0.2f + 0.3f * (i % 3)), 300f + 400f * (i / 3)), s, 1f, t + i, satin)
                    "tying" -> for (i in 0 until 12) bow(Offset(size.width * (0.2f + 0.3f * (i % 3)), 300f + 400f * (i / 3)), s, wave, t + i, satin)
                    "tiny" -> for (i in 0 until 60) bow(Offset(120f + 150f * (i % 6), 200f + 180f * (i / 6)), 9.dp.toPx() * (0.3f + 0.7f * wave), 1f, 0f, satin, tails = 0.55f)
                    "pop" -> scale(0.3f + 0.7f * wave) { for (i in 0 until 60) bow(Offset(120f + 150f * (i % 6), 200f + 180f * (i / 6)), 9.dp.toPx(), 1f, 0f, satin, tails = 0.55f) }
                    "big" -> bigBow((t / 2.6f) % 1f, satin, 1f)
                    "pearls" -> for (i in 0 until 40) pearl(Offset(100f + 150f * (i % 6), 200f + 180f * (i / 6) + wave * 60), (4 + i % 7).dp.toPx())
                    "arc" -> satinArc(center, 300f, 40f, wave, satin)
                    "arcgold" -> satinArc(center, 300f, 40f, wave, satin, Color(0xFFE3B25C))
                    "hang" -> hanging(center.x, 0f, 300f + 600f * wave, 36f, 30f, t, 1.1f, satin)
                }
            }
        }
    }
}
