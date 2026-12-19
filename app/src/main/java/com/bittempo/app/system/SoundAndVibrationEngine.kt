package com.bittempo.app.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.TimerCue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

class SoundAndVibrationEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val sampleRate = 44100

    private val toneBuffers: Map<TimerCue, ShortArray> by lazy {
        mapOf(
            TimerCue.PREPARE_START to buildTone(freqHz = 660.0, durationMs = 120, gain = 0.65),
            TimerCue.COUNTDOWN_TICK to buildTone(freqHz = 880.0, durationMs = 85, gain = 0.70),
            TimerCue.WORK_START to buildHarmonicTone(freqHz = 1175.0, durationMs = 380, gain = 0.85),
            TimerCue.REST_START to concatSilence(
                buildTone(freqHz = 587.0, durationMs = 130, gain = 0.75),
                gapMs = 75,
                buildTone(freqHz = 440.0, durationMs = 160, gain = 0.75),
            ),
            TimerCue.FINISHED to concatThree(
                buildTone(freqHz = 523.25, durationMs = 110, gain = 0.75),
                buildTone(freqHz = 659.25, durationMs = 110, gain = 0.78),
                buildTone(freqHz = 783.99, durationMs = 260, gain = 0.85),
                gapMs = 55,
            ),
            TimerCue.PAUSE_RESUME to buildTone(freqHz = 520.0, durationMs = 55, gain = 0.45),
        )
    }

    fun playTimerCue(
        cue: TimerCue,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        focusMode: AudioFocusMode,
        suppressBecauseAlarmRinging: Boolean,
    ) {
        if (suppressBecauseAlarmRinging) return
        if (focusMode == AudioFocusMode.SILENT) return

        val shouldSound = soundEnabled && focusMode != AudioFocusMode.VIBRATE_ONLY
        val shouldVibrate = vibrationEnabled && cue != TimerCue.PAUSE_RESUME

        if (shouldVibrate) {
            vibrateForCue(cue)
        }
        if (shouldSound) {
            val pcm = toneBuffers[cue] ?: return
            scope.launch {
                playPcmWithFocus(pcm, requestDuckFocus = (focusMode == AudioFocusMode.DUCK))
            }
        }
    }

    private suspend fun playPcmWithFocus(pcm: ShortArray, requestDuckFocus: Boolean) {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        var focusRequest: AudioFocusRequest? = null
        if (requestDuckFocus) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .build()
            runCatching { audioManager.requestAudioFocus(focusRequest) }
        }

        val byteSize = pcm.size * 2
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull()

        try {
            if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = (pcm.size * 1000L) / sampleRate + 60L
                delay(durationMs)
                runCatching { track.stop() }
            }
        } finally {
            runCatching { track?.release() }
            if (focusRequest != null) {
                runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
            }
        }
    }

    private fun vibrateForCue(cue: TimerCue) {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val effect = when (cue) {
            TimerCue.PREPARE_START -> VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE)
            TimerCue.COUNTDOWN_TICK -> VibrationEffect.createOneShot(45, 140)
            TimerCue.WORK_START -> VibrationEffect.createOneShot(360, VibrationEffect.DEFAULT_AMPLITUDE)
            TimerCue.REST_START -> VibrationEffect.createWaveform(longArrayOf(0, 120, 90, 120), -1)
            TimerCue.FINISHED -> VibrationEffect.createWaveform(longArrayOf(0, 140, 80, 140, 80, 260), -1)
            TimerCue.PAUSE_RESUME -> return
        }
        runCatching { vibrator.vibrate(effect) }
    }

    fun getVibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private fun buildTone(freqHz: Double, durationMs: Int, gain: Double): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val fadeSamples = min(count / 4, (sampleRate * 8) / 1000)
        return ShortArray(count) { i ->
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val sample = sin(2.0 * PI * freqHz * i / sampleRate) * gain * env
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun buildHarmonicTone(freqHz: Double, durationMs: Int, gain: Double): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val fadeSamples = min(count / 4, (sampleRate * 8) / 1000)
        return ShortArray(count) { i ->
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val base = sin(2.0 * PI * freqHz * i / sampleRate) * 0.72
            val sub = sin(2.0 * PI * (freqHz * 0.5) * i / sampleRate) * 0.28
            val sample = (base + sub) * gain * env
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun concatSilence(first: ShortArray, gapMs: Int, second: ShortArray): ShortArray {
        val gap = ShortArray((sampleRate * gapMs) / 1000)
        return first + gap + second
    }

    private fun concatThree(a: ShortArray, b: ShortArray, c: ShortArray, gapMs: Int): ShortArray {
        val gap = ShortArray((sampleRate * gapMs) / 1000)
        return a + gap + b + gap + c
    }
}
