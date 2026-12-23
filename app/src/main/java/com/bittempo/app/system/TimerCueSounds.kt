package com.bittempo.app.system

import com.bittempo.app.domain.model.TimerCue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Original mono timer sounds. Repeated beats are quieter than phase changes. */
internal object TimerCueSounds {
    const val SAMPLE_RATE = 44_100

    private const val E4 = 329.63
    private const val G4 = 392.00
    private const val A4 = 440.00
    private const val C5 = 523.25
    private const val E5 = 659.25
    private const val G5 = 783.99

    private data class Note(val hz: Double, val startMs: Int, val durationMs: Int, val gain: Double = 1.0)

    fun render(cue: TimerCue): ShortArray = when (cue) {
        TimerCue.PREPARE_START -> tap(C5, 125, peak = 0.48)
        TimerCue.COUNTDOWN_TICK -> tap(G4, 135, peak = 0.46)
        TimerCue.WORK_START -> chime(
            0.64, Note(C5, 0, 175, 0.80), Note(G5, 105, 225),
        )
        TimerCue.REST_START -> chime(
            0.58, Note(E5, 0, 210, 0.88), Note(A4, 145, 235),
        )
        // A single soft interval, distinct from the two separate beats of a rest.
        TimerCue.COOLDOWN_START -> chime(
            0.52, Note(E4, 0, 420), Note(C5, 20, 375, 0.66),
        )
        TimerCue.FINISHED -> chime(
            0.68, Note(C5, 0, 410, 0.80), Note(E5, 85, 415, 0.88), Note(G5, 170, 405),
        )
        TimerCue.PAUSE_RESUME -> tap(E4, 70, peak = 0.30)
        TimerCue.TEMPO_REP_PREP -> tap(A4, 85, peak = 0.34)
        TimerCue.TEMPO_REP_ACTION -> tap(E5, 105, peak = 0.48)
        TimerCue.TEMPO_SEC_TICK -> tap(C5, 55, peak = 0.24)
    }

    private fun tap(hz: Double, durationMs: Int, peak: Double): ShortArray {
        val buffer = DoubleArray(samples(durationMs))
        for (i in buffer.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            // The pitch settles in the first few milliseconds, like a padded mallet.
            val phase = 2 * PI * hz * (t + 0.002 * (1 - exp(-110 * t)))
            val body = sin(phase) + 0.15 * sin(2 * phase)
            val knock = 0.30 * sin(2.68 * phase) * exp(-85 * t)
            buffer[i] = (body + knock) * exp(-3.2 * i / buffer.size) *
                fade(i, samples(3)) * fade(buffer.lastIndex - i, samples(20))
        }
        return toPcm(buffer, peak)
    }

    private fun chime(peak: Double, vararg notes: Note): ShortArray {
        val buffer = DoubleArray(samples(notes.maxOf { it.startMs + it.durationMs }))
        for (note in notes) {
            val start = samples(note.startMs)
            val length = samples(note.durationMs)
            for (i in 0 until length) {
                val t = i.toDouble() / SAMPLE_RATE
                val phase = 2 * PI * note.hz * t
                // Let the bright harmonics fade first, leaving a rounded tail.
                val overtones = 0.19 * sin(2 * phase) + 0.055 * sin(3 * phase)
                val tone = sin(phase) + overtones * exp(-22 * t)
                val envelope = fade(i, samples(7)) * fade(length - 1 - i, samples(65))
                buffer[start + i] += note.gain * tone * envelope * exp(-2.5 * i / length)
            }
        }
        return toPcm(buffer, peak)
    }

    private fun samples(ms: Int) = SAMPLE_RATE * ms / 1000

    private fun fade(distance: Int, length: Int): Double =
        if (distance >= length) 1.0 else 0.5 - 0.5 * cos(PI * distance / length)

    // Scale the whole mix once so the overlapping notes keep their dynamics.
    private fun toPcm(buffer: DoubleArray, peak: Double): ShortArray {
        val gain = peak * Short.MAX_VALUE / buffer.maxOf { abs(it) }
        return ShortArray(buffer.size) { (buffer[it] * gain).toInt().toShort() }
    }
}
