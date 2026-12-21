package com.bittempo.app.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.TempoCueMode
import com.bittempo.app.domain.model.TimerCue
import com.bittempo.app.domain.model.TimerRunSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class SoundAndVibrationEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val sampleRate = 44100

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(audioAttributes)
        .build()

    private val cueSoundIds = ConcurrentHashMap<TimerCue, Int>()
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()
    private val cueDurationMs = ConcurrentHashMap<TimerCue, Long>()
    private var focusReleaseJob: Job? = null
    private var activeFocusRequest: AudioFocusRequest? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady: Boolean = false

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds.add(sampleId)
            } else {
                Log.w(TAG, "SoundPool load failed for id=$sampleId status=$status")
            }
        }
        scope.launch { preloadAllCues() }
        initTtsSafely()
    }

    private fun initTtsSafely() {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val zhCn = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
                    if (zhCn == TextToSpeech.LANG_MISSING_DATA || zhCn == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.CHINESE)
                    }
                    engine.setSpeechRate(1.12f)
                    engine.setAudioAttributes(audioAttributes)
                    ttsReady = true
                } else {
                    Log.w(TAG, "TTS init failed with status=$status")
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "TTS unavailable on this device", err)
        }
    }

    private fun preloadAllCues() {
        File(context.cacheDir, "cues_v2").deleteRecursively()
        File(context.cacheDir, "cues_v3").deleteRecursively()
        File(context.cacheDir, "cues_v4_gym").deleteRecursively()
        File(context.cacheDir, "cues_v5_classic").deleteRecursively()
        File(context.cacheDir, "cues_v6_tempo").deleteRecursively()
        val dir = File(context.cacheDir, "cues_v7_phase").apply { mkdirs() }

        val pcmMap: Map<TimerCue, ShortArray> = mapOf(
            // Soft clean classic ready pip (C5)
            TimerCue.PREPARE_START to buildClassicBeep(freqHz = 523.25, durationMs = 115, targetPeak = 0.72f),
            // Classic clean sports countdown "Di... Di... Di..." (E5)
            TimerCue.COUNTDOWN_TICK to buildClassicBeep(freqHz = 659.25, durationMs = 125, targetPeak = 0.80f),
            // Crisp sports coach pea-whistle "PRRRT!" -> GO!
            TimerCue.WORK_START to buildSportsWhistle(),
            // Authentic brass boxing ring bell "DING!!" -> Rest!
            TimerCue.REST_START to buildSingleBoxingBell(),
            // Calm soothing two-note descending chime -> Cooldown!
            TimerCue.COOLDOWN_START to buildCooldownChime(),
            // Classic end-of-match triple boxing bell "DING-DING-DING!!"
            TimerCue.FINISHED to buildTripleBoxingBell(),
            // Subtle clean UI tap for pause / resume
            TimerCue.PAUSE_RESUME to buildClassicBeep(freqHz = 523.25, durationMs = 55, targetPeak = 0.42f),
            // Tempo rep cues: soft prep pip (A4), bright action start (A5), crisp second tick (E5)
            TimerCue.TEMPO_REP_PREP to buildClassicBeep(freqHz = 440.0, durationMs = 75, targetPeak = 0.62f),
            TimerCue.TEMPO_REP_ACTION to buildClassicBeep(freqHz = 880.0, durationMs = 90, targetPeak = 0.80f),
            TimerCue.TEMPO_SEC_TICK to buildClassicBeep(freqHz = 660.0, durationMs = 45, targetPeak = 0.48f),
        )

        pcmMap.forEach { (cue, pcm) ->
            val padded = pcm + ShortArray((sampleRate * 50) / 1000)
            val file = File(dir, "${cue.name.lowercase()}.wav")
            runCatching {
                writeWavFile(file, padded, sampleRate)
                val soundId = soundPool.load(file.absolutePath, 1)
                cueSoundIds[cue] = soundId
                cueDurationMs[cue] = (padded.size * 1000L) / sampleRate
            }.onFailure { err ->
                Log.e(TAG, "Failed to prepare cue $cue", err)
            }
        }
    }

    fun playTempoOrTimerCue(
        cue: TimerCue,
        speechText: String?,
        snapshot: TimerRunSnapshot,
        focusMode: AudioFocusMode,
        suppressBecauseAlarmRinging: Boolean,
    ) {
        if (suppressBecauseAlarmRinging) return
        if (focusMode == AudioFocusMode.SILENT) return

        val isTempoCue = cue == TimerCue.TEMPO_REP_PREP ||
            cue == TimerCue.TEMPO_REP_ACTION ||
            cue == TimerCue.TEMPO_SEC_TICK

        val shouldSound = snapshot.soundEnabled && focusMode != AudioFocusMode.VIBRATE_ONLY
        val shouldVibrate = snapshot.vibrationEnabled && cue != TimerCue.PAUSE_RESUME && cue != TimerCue.TEMPO_SEC_TICK

        if (isTempoCue) {
            if (snapshot.tempoCueMode == TempoCueMode.SILENT) return
            if (shouldVibrate) {
                vibrateForCue(cue)
            }
            if (shouldSound) {
                if (snapshot.tempoCueMode == TempoCueMode.VOICE && ttsReady && !speechText.isNullOrBlank()) {
                    speakTempo(speechText, requestDuckFocus = (focusMode == AudioFocusMode.DUCK))
                } else {
                    scope.launch {
                        playSoundPoolCue(cue, requestDuckFocus = (focusMode == AudioFocusMode.DUCK))
                    }
                }
            }
            return
        }

        playTimerCue(
            cue = cue,
            soundEnabled = snapshot.soundEnabled,
            vibrationEnabled = snapshot.vibrationEnabled,
            focusMode = focusMode,
            suppressBecauseAlarmRinging = false,
        )
        val shouldAnnouncePhase = snapshot.voiceAnnounceEnabled ||
            (cue == TimerCue.WORK_START && snapshot.isTempoRepsMode && snapshot.tempoCueMode == TempoCueMode.VOICE)
        if (shouldAnnouncePhase &&
            shouldSound &&
            ttsReady &&
            !speechText.isNullOrBlank()
        ) {
            val announceDelayMs = when (cue) {
                TimerCue.PREPARE_START -> 160L
                TimerCue.WORK_START -> 360L
                TimerCue.REST_START -> 420L
                TimerCue.COOLDOWN_START -> 460L
                TimerCue.FINISHED -> 620L
                else -> 0L
            }
            val holdMs = if (snapshot.voiceAnnounceEnabled) 2400L else 900L
            if (announceDelayMs > 0L) {
                scope.launch {
                    delay(announceDelayMs)
                    speakTempo(speechText, requestDuckFocus = (focusMode == AudioFocusMode.DUCK), duckHoldMs = holdMs)
                }
            }
        }
    }

    private fun speakTempo(text: String, requestDuckFocus: Boolean, duckHoldMs: Long = 900L) {
        val engine = tts ?: return
        if (!ttsReady) return
        if (requestDuckFocus) {
            requestTransientDuckFocus(duckHoldMs)
        }
        runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tempo_${System.nanoTime()}")
        }.onFailure { err ->
            Log.w(TAG, "TTS speak failed for text=$text", err)
        }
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
            scope.launch {
                playSoundPoolCue(cue, requestDuckFocus = (focusMode == AudioFocusMode.DUCK))
            }
        }
    }

    private suspend fun playSoundPoolCue(cue: TimerCue, requestDuckFocus: Boolean) {
        var retries = 0
        while (retries < 15) {
            val id = cueSoundIds[cue]
            if (id != null && loadedIds.contains(id)) break
            delay(20L)
            retries++
        }

        val soundId = cueSoundIds[cue] ?: return
        val durationMs = cueDurationMs[cue] ?: 400L

        if (requestDuckFocus) {
            requestTransientDuckFocus(durationMs + 280L)
        }

        val streamId = soundPool.play(soundId, 1.0f, 1.0f, 1, 0, 1.0f)
        if (streamId == 0) {
            Log.w(TAG, "SoundPool.play returned 0 for cue=$cue soundId=$soundId")
        }
    }

    @Synchronized
    private fun requestTransientDuckFocus(holdMs: Long) {
        focusReleaseJob?.cancel()
        if (activeFocusRequest == null) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .build()
            activeFocusRequest = req
            runCatching { audioManager.requestAudioFocus(req) }
        }
        focusReleaseJob = scope.launch {
            delay(holdMs)
            abandonFocusNow()
        }
    }

    @Synchronized
    private fun abandonFocusNow() {
        activeFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        activeFocusRequest = null
    }

    private fun vibrateForCue(cue: TimerCue) {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val effect = when (cue) {
            TimerCue.PREPARE_START -> VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE)
            TimerCue.COUNTDOWN_TICK -> VibrationEffect.createOneShot(45, 160)
            TimerCue.WORK_START -> VibrationEffect.createOneShot(340, VibrationEffect.DEFAULT_AMPLITUDE)
            TimerCue.REST_START -> VibrationEffect.createWaveform(longArrayOf(0, 110, 80, 110), -1)
            TimerCue.COOLDOWN_START -> VibrationEffect.createOneShot(140, 150)
            TimerCue.FINISHED -> VibrationEffect.createWaveform(longArrayOf(0, 130, 75, 130, 75, 250), -1)
            TimerCue.TEMPO_REP_PREP -> VibrationEffect.createOneShot(30, 110)
            TimerCue.TEMPO_REP_ACTION -> VibrationEffect.createOneShot(55, 190)
            TimerCue.TEMPO_SEC_TICK, TimerCue.PAUSE_RESUME -> return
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

    // ---- Classic Countdown Tone, Sports Whistle & Brass Boxing Bell ----

    /**
     * Studio-clean classic fitness/race countdown tone: smooth cosine attack/release,
     * warm fundamental with subtle 2nd harmonic, zero clicks or harshness.
     */
    private fun buildClassicBeep(
        freqHz: Double,
        durationMs: Int,
        targetPeak: Float,
    ): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val buf = FloatArray(count)
        val attackSamples = (sampleRate * 8) / 1000
        val releaseSamples = (sampleRate * 28) / 1000

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val attack = if (i < attackSamples) {
                0.5 * (1.0 - cos(PI * i / attackSamples))
            } else {
                1.0
            }
            val release = if (i > count - releaseSamples) {
                0.5 * (1.0 - cos(PI * (count - i) / releaseSamples))
            } else {
                1.0
            }
            val gentleDecay = exp(-1.8 * t)
            val tone = sin(2.0 * PI * freqHz * t) * 0.94 + sin(2.0 * PI * (freqHz * 2.0) * t) * 0.06
            buf[i] = (tone * attack * release * gentleDecay).toFloat()
        }
        return finalizeBuffer(buf, targetPeak = targetPeak)
    }

    /**
     * Crisp sports coach pea-whistle ("PRRRT!") for WORK start.
     */
    private fun buildSportsWhistle(): ShortArray {
        val durationMs = 360
        val buf = FloatArray((sampleRate * durationMs) / 1000)
        val attackSamples = (sampleRate * 16) / 1000
        val releaseSamples = (sampleRate * 28) / 1000
        val rng = Random(303)

        var carrierPhase = 0.0
        var trillPhase = 0.0
        var lpNoise = 0.0
        var prevLp = 0.0

        for (i in buf.indices) {
            val t = i.toDouble() / sampleRate
            val attack = if (i < attackSamples) {
                0.5 * (1.0 - cos(PI * i / attackSamples))
            } else {
                1.0
            }
            val release = if (i > buf.size - releaseSamples) {
                0.5 * (1.0 - cos(PI * (buf.size - i) / releaseSamples))
            } else {
                1.0
            }

            val baseFreq = 2360.0 - 410.0 * exp(-95.0 * t)
            val trillFreq = 35.0 + 3.0 * sin(2.0 * PI * 4.5 * t)
            trillPhase += 2.0 * PI * trillFreq / sampleRate
            val peaWave = sin(trillPhase)

            val instFreq = baseFreq + 95.0 * peaWave
            carrierPhase += 2.0 * PI * instFreq / sampleRate

            val peaAm = 0.72 + 0.28 * sin(trillPhase + 0.6)
            val whistleCore = (sin(carrierPhase) * 0.86 + sin(carrierPhase * 2.0) * 0.14) * peaAm

            val white = rng.nextDouble(-1.0, 1.0)
            lpNoise = lpNoise + 0.35 * (white - lpNoise)
            val breath = (lpNoise - prevLp) * 0.14
            prevLp = lpNoise

            buf[i] = ((whistleCore + breath) * attack * release).toFloat()
        }
        return finalizeBuffer(buf, targetPeak = 0.64f)
    }

    /**
     * Calm two-note descending chime (E5 -> C5) for COOLDOWN start.
     */
    private fun buildCooldownChime(): ShortArray {
        val totalMs = 520
        val buf = FloatArray((sampleRate * totalMs) / 1000)
        val notes = listOf(Triple(659.25, 0, 260), Triple(523.25, 180, 340))
        val attackSamples = (sampleRate * 10) / 1000
        val releaseSamples = (sampleRate * 60) / 1000

        for ((freq, startMs, durMs) in notes) {
            val startIdx = (sampleRate * startMs) / 1000
            val length = (sampleRate * durMs) / 1000
            for (i in 0 until length) {
                val outIdx = startIdx + i
                if (outIdx >= buf.size) break
                val t = i.toDouble() / sampleRate
                val attack = if (i < attackSamples) 0.5 * (1.0 - cos(PI * i / attackSamples)) else 1.0
                val release = if (i > length - releaseSamples) {
                    0.5 * (1.0 - cos(PI * (length - i) / releaseSamples))
                } else {
                    1.0
                }
                val tone = sin(2.0 * PI * freq * t) * 0.88 + sin(2.0 * PI * (freq * 2.0) * t) * 0.12
                buf[outIdx] += (tone * attack * release * exp(-3.0 * t)).toFloat()
            }
        }
        return finalizeBuffer(buf, targetPeak = 0.72f)
    }

    /**
     * Authentic brass boxing ring bell "DING!!" for REST start.
     */
    private fun buildSingleBoxingBell(): ShortArray {
        val buf = FloatArray((sampleRate * 920) / 1000)
        addBoxingBellStrike(buf, startMs = 0, durationMs = 900, gain = 1.0f, rng = Random(101))
        return finalizeBuffer(buf, targetPeak = 0.90f)
    }

    /**
     * Classic end-of-match triple boxing bell "DING-DING-DING!!" for FINISHED.
     */
    private fun buildTripleBoxingBell(): ShortArray {
        val buf = FloatArray((sampleRate * 1450) / 1000)
        val rng = Random(202)
        addBoxingBellStrike(buf, startMs = 0, durationMs = 700, gain = 0.88f, rng = rng)
        addBoxingBellStrike(buf, startMs = 195, durationMs = 700, gain = 0.92f, rng = rng)
        addBoxingBellStrike(buf, startMs = 390, durationMs = 1040, gain = 1.0f, rng = rng)
        return finalizeBuffer(buf, targetPeak = 0.92f)
    }

    private fun addBoxingBellStrike(
        buffer: FloatArray,
        startMs: Int,
        durationMs: Int,
        gain: Float,
        rng: Random,
    ) {
        val startIdx = (sampleRate * startMs) / 1000
        val length = (sampleRate * durationMs) / 1000
        val f0 = 760.0

        val modes = arrayOf(
            Triple(1.000, 0.42, 3.2),
            Triple(1.004, 0.24, 3.5),
            Triple(1.505, 0.30, 4.4),
            Triple(2.385, 0.26, 6.2),
            Triple(2.393, 0.14, 6.6),
            Triple(3.140, 0.18, 9.5),
            Triple(4.420, 0.12, 16.0),
            Triple(5.850, 0.08, 28.0),
        )

        val attackSamples = (sampleRate * 2) / 1000
        val releaseSamples = (sampleRate * 40) / 1000
        var prevNoise = 0.0

        for (i in 0 until length) {
            val outIdx = startIdx + i
            if (outIdx >= buffer.size) break
            val t = i.toDouble() / sampleRate
            val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
            val release = if (i > length - releaseSamples) {
                0.5 * (1.0 - cos(PI * (length - i) / releaseSamples))
            } else {
                1.0
            }

            var sum = 0.0
            for ((ratio, amp, decay) in modes) {
                sum += sin(2.0 * PI * f0 * ratio * t) * amp * exp(-decay * t)
            }

            if (t < 0.015) {
                val white = rng.nextDouble(-1.0, 1.0)
                val hp = white - 0.65 * prevNoise
                prevNoise = white
                sum += hp * 0.28 * exp(-260.0 * t)
            }

            buffer[outIdx] += (sum * attack * release * gain).toFloat()
        }
    }

    private fun finalizeBuffer(buffer: FloatArray, targetPeak: Float): ShortArray {
        var peak = 0.0001f
        for (v in buffer) {
            val a = abs(v)
            if (a > peak) peak = a
        }
        val scale = targetPeak / max(peak, targetPeak)
        return ShortArray(buffer.size) { i ->
            val shaped = tanh((buffer[i] * scale * 1.15).toDouble()) / tanh(1.15)
            (shaped * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) pcmBytes.putShort(s)

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmBytes.array())
        }
    }

    companion object {
        private const val TAG = "BitTempoAudio"
    }
}
