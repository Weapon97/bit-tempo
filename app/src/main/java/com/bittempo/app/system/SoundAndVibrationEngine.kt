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

class SoundAndVibrationEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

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
        File(context.cacheDir, "cues_v7_phase").deleteRecursively()
        val dir = File(context.cacheDir, "cues_v8_soft").apply { mkdirs() }
        val sampleRate = TimerCueSounds.SAMPLE_RATE
        val tail = ShortArray(sampleRate * 50 / 1000)
        TimerCue.entries.forEach { cue ->
            runCatching {
                val padded = TimerCueSounds.render(cue) + tail
                val file = File(dir, "${cue.name.lowercase()}.wav")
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
