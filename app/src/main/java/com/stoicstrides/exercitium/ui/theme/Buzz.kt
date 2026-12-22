package com.stoicstrides.exercitium.ui.theme

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition
import android.os.Vibrator
import android.os.VibratorManager
import com.stoicstrides.exercitium.data.settings.VibrationLevel
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Every vibration in the app, except the timer alerts (those belong to the notification, so they
 * work with the phone locked).
 *
 * Off, Light, Full or Heavy in Settings. The phone's own touch-vibration switch still wins. Light and
 * Full use the motor's own crisp "tick", "click" and "thud"; Heavy drives it harder and for longer.
 * Dark academia is slow and weighty; Candy pink answers with quick double pops.
 */
object Buzz {
    /**
     * One pulse. [gap] is the silence before it in ms, [ms] how long Heavy (or a phone without the finer
     * effects) holds it, [scale] its strength from 0 to 1.
     */
    class Pulse(val kind: Kind, val scale: Float, val ms: Int, val gap: Int = 0)
    enum class Kind { TICK, CLICK, THUD }

    /** A pulse at a moment in an animation, in seconds from its start. */
    class Hit(val at: Float, val ms: Int, val scale: Float = 1f)

    @Volatile var level: VibrationLevel = VibrationLevel.FULL
    @Volatile var candy: Boolean = false

    private var vibrator: Vibrator? = null
    private var crisp = false
    private var thuds = false
    private var amplitude = false
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "buzz").apply { isDaemon = true } } }
    @Volatile private var lastTick = 0L

    fun attach(context: Context) {
        val v = runCatching { context.getSystemService(VibratorManager::class.java)?.defaultVibrator }.getOrNull()?.takeIf { it.hasVibrator() } ?: return
        vibrator = v
        crisp = runCatching { v.areAllPrimitivesSupported(Composition.PRIMITIVE_TICK, Composition.PRIMITIVE_CLICK) }.getOrDefault(false)
        thuds = runCatching { v.areAllPrimitivesSupported(Composition.PRIMITIVE_THUD) }.getOrDefault(false)
        amplitude = runCatching { v.hasAmplitudeControl() }.getOrDefault(false)
    }

    // ---- Everyday touches

    /** Something moved by one: a plate, a rep, a day. Skipped when they'd run together. */
    fun tick(strength: Float = 1f) {
        val now = SystemClock.uptimeMillis()
        if (now - lastTick < 24) return
        lastTick = now
        play(if (candy) listOf(Pulse(Kind.TICK, 0.55f * strength, 6)) else listOf(Pulse(Kind.TICK, 0.75f * strength, 10)))
    }

    /** A stop that matters: last time's weight, your best, far enough to let go. */
    fun firm() = play(if (candy) listOf(Pulse(Kind.CLICK, 0.7f, 12), Pulse(Kind.CLICK, 0.7f, 12, 34)) else listOf(Pulse(Kind.CLICK, 1f, 26)))

    fun press() = play(if (candy) listOf(Pulse(Kind.CLICK, 0.45f, 9), Pulse(Kind.TICK, 0.5f, 8, 32)) else listOf(Pulse(Kind.CLICK, 0.6f, 16)))

    /** "3, 2, 1": each one stronger. */
    fun count(left: Int) {
        val s = when (left) { 1 -> 0.9f; 2 -> 0.65f; else -> 0.45f }
        val ms = when (left) { 1 -> 36; 2 -> 25; else -> 16 }
        play(if (candy) listOf(Pulse(Kind.CLICK, s, ms / 2), Pulse(Kind.CLICK, s, ms / 2, 40)) else listOf(Pulse(Kind.CLICK, s, ms)))
    }

    fun go() = play(if (candy) listOf(Pulse(Kind.CLICK, 0.9f, 20), Pulse(Kind.THUD, 0.9f, 40, 40)) else listOf(Pulse(Kind.THUD, 1f, 80)))
    fun stop() = play(if (candy) listOf(Pulse(Kind.CLICK, 0.8f, 14), Pulse(Kind.CLICK, 0.9f, 22, 36)) else listOf(Pulse(Kind.THUD, 0.85f, 48)))

    /** A set lands, like a plate going down. */
    fun save() = play(
        if (candy) listOf(Pulse(Kind.CLICK, 0.6f, 11), Pulse(Kind.CLICK, 0.7f, 11, 45), Pulse(Kind.THUD, 0.9f, 38, 45))
        else listOf(Pulse(Kind.CLICK, 0.6f, 16), Pulse(Kind.THUD, 1f, 80, 75)),
    )

    /** One of the last three seconds of rest. */
    fun rest() = play(if (candy) listOf(Pulse(Kind.TICK, 0.6f, 7), Pulse(Kind.TICK, 0.6f, 7, 35)) else listOf(Pulse(Kind.CLICK, 0.45f, 14)))
    fun delete() = play(if (candy) listOf(Pulse(Kind.CLICK, 0.5f, 9), Pulse(Kind.CLICK, 0.8f, 16, 32)) else listOf(Pulse(Kind.CLICK, 0.7f, 20), Pulse(Kind.THUD, 0.7f, 44, 60)))
    fun land() = play(if (candy) listOf(Pulse(Kind.CLICK, 0.8f, 18), Pulse(Kind.CLICK, 0.8f, 18, 36), Pulse(Kind.THUD, 1f, 50, 36)) else listOf(Pulse(Kind.THUD, 1f, 100)))

    fun stopAll() {
        val v = vibrator ?: return
        worker.execute { runCatching { v.cancel() } }
    }

    /** A whole animation's vibration in one go, so it stays in step with the picture. */
    fun sequence(hits: List<Hit>) {
        val (timings, amps) = waveform(hits, level) ?: return
        send { if (amplitude) VibrationEffect.createWaveform(timings, amps, -1) else VibrationEffect.createWaveform(timings, -1) }
    }

    /** Alternating silence and vibration in ms, with strengths. Null when vibration is off. */
    internal fun waveform(hits: List<Hit>, level: VibrationLevel): Pair<LongArray, IntArray>? {
        val k = longer(level)
        if (k == 0f || hits.isEmpty()) return null
        val timings = mutableListOf<Long>()
        val amps = mutableListOf<Int>()
        var at = 0L
        hits.sortedBy { it.at }.forEach { h ->
            val start = maxOf((h.at * 1000).toLong(), at + if (at > 0) 12 else 0)
            timings += start - at
            amps += 0
            val ms = (h.ms * k).roundToInt().coerceAtLeast(4).toLong()
            timings += ms
            amps += (255 * h.scale * strength(level)).roundToInt().coerceIn(1, 255)
            at = start + ms
        }
        return timings.toLongArray() to amps.toIntArray()
    }

    private fun longer(level: VibrationLevel) = when (level) {
        VibrationLevel.OFF -> 0f
        VibrationLevel.LIGHT -> 0.55f
        VibrationLevel.FULL -> 1f
        VibrationLevel.HEAVY -> 1.5f
    }

    private fun strength(level: VibrationLevel) = when (level) {
        VibrationLevel.OFF -> 0f
        VibrationLevel.LIGHT -> 0.45f
        VibrationLevel.FULL -> 0.8f
        VibrationLevel.HEAVY -> 1f
    }

    private fun play(pulses: List<Pulse>) {
        val lv = level
        if (lv == VibrationLevel.OFF) return
        // Heavy keeps the crisp click for light touches and holds the motor on for anything bigger.
        val held = !crisp || (lv == VibrationLevel.HEAVY && pulses.any { it.kind == Kind.THUD })
        send {
            if (held) {
                var t = 0f
                val hits = pulses.map { p ->
                    t += p.gap / 1000f
                    Hit(t, p.ms, p.scale).also { t += p.ms * longer(lv) / 1000f }
                }
                val (timings, amps) = waveform(hits, lv)!!
                if (amplitude) VibrationEffect.createWaveform(timings, amps, -1) else VibrationEffect.createWaveform(timings, -1)
            } else {
                val k = when (lv) { VibrationLevel.LIGHT -> 0.5f; VibrationLevel.FULL -> 0.85f; else -> 1.3f }
                VibrationEffect.startComposition().apply {
                    pulses.forEach { p ->
                        val kind = when {
                            p.kind == Kind.THUD -> if (thuds) Composition.PRIMITIVE_THUD else Composition.PRIMITIVE_CLICK
                            // Heavy turns ticks into full clicks.
                            p.kind == Kind.CLICK || lv == VibrationLevel.HEAVY -> Composition.PRIMITIVE_CLICK
                            else -> Composition.PRIMITIVE_TICK
                        }
                        addPrimitive(kind, (p.scale * k).coerceIn(0.05f, 1f), p.gap)
                    }
                }.compose()
            }
        }
    }

    private fun send(effect: () -> VibrationEffect) {
        val v = vibrator ?: return
        // Never on the drawing thread.
        worker.execute {
            runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    v.vibrate(effect(), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(effect(), android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                }
            }
        }
    }
}
