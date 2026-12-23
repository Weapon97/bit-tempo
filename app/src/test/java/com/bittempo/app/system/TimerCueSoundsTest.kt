package com.bittempo.app.system

import com.bittempo.app.domain.model.TimerCue
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerCueSoundsTest {
    @Test
    fun allCuesFadeToSilenceAndLeaveHeadroom() {
        for (cue in TimerCue.entries) {
            val pcm = TimerCueSounds.render(cue)
            assertEquals(cue.name, 0, pcm.first().toInt())
            assertEquals(cue.name, 0, pcm.last().toInt())
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue(cue.name, peak in 1..(Short.MAX_VALUE * 3 / 4))
        }
    }

    @Test
    fun phaseSoundsEndBeforeTheirVoiceAnnouncements() {
        // SoundAndVibrationEngine starts speech on these deadlines, measured from the cue.
        val deadlinesMs = mapOf(
            TimerCue.PREPARE_START to 160,
            TimerCue.WORK_START to 360,
            TimerCue.REST_START to 420,
            TimerCue.COOLDOWN_START to 460,
            TimerCue.FINISHED to 620,
        )
        for ((cue, deadline) in deadlinesMs) {
            assertTrue(cue.name, TimerCueSounds.render(cue).size < samples(deadline))
        }
    }

    @Test
    fun workRisesAndRestFalls() {
        // Count cycles in equal windows where only the first or last note is sounding.
        fun cycles(pcm: ShortArray, startMs: Int) =
            (samples(startMs) until samples(startMs + 60)).count { pcm[it] <= 0 && pcm[it + 1] > 0 }

        val work = TimerCueSounds.render(TimerCue.WORK_START)
        val rest = TimerCueSounds.render(TimerCue.REST_START)
        assertTrue(cycles(work, 20) < cycles(work, 220))
        assertTrue(cycles(rest, 20) > cycles(rest, 220))
    }

    @Test
    fun repeatedBeatsAreSubtlerThanTheirAccents() {
        fun energy(cue: TimerCue) = TimerCueSounds.render(cue).sumOf { it.toDouble() * it }

        assertTrue(energy(TimerCue.COUNTDOWN_TICK) < energy(TimerCue.WORK_START))
        assertTrue(energy(TimerCue.TEMPO_SEC_TICK) < energy(TimerCue.TEMPO_REP_PREP))
        assertTrue(energy(TimerCue.TEMPO_REP_PREP) < energy(TimerCue.TEMPO_REP_ACTION))
    }

    private fun samples(ms: Int) = TimerCueSounds.SAMPLE_RATE * ms / 1000
}
