package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID

data class LocalVoiceOption(
    val id: String,
    val displayName: String,
    val localeTag: String,
    val languageLabel: String,
    val isOffline: Boolean,
    val quality: Int,
    internal val rawVoice: Voice
)

sealed class LocalTtsInitState {
    data object Initializing : LocalTtsInitState()
    data class Ready(val enginePackage: String) : LocalTtsInitState()
    data class Error(val reason: String) : LocalTtsInitState()
}

class LocalTtsManager(
    context: Context,
    private val onUtteranceStarted: (String) -> Unit = {},
    private val onUtteranceFinished: (String, Boolean) -> Unit = { _, _ -> },
    private val onSynthesizeFinished: (utteranceId: String, file: File?, error: String?) -> Unit = { _, _, _ -> }
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private val pendingFiles = mutableMapOf<String, File>()
    private var activeFinalUtteranceId: String? = null

    private data class SpeechSegment(
        val text: String,
        val pitchMultiplier: Float,
        val rateMultiplier: Float,
        val pauseAfterMs: Long
    )

    private val _initState = MutableStateFlow<LocalTtsInitState>(LocalTtsInitState.Initializing)
    val initState: StateFlow<LocalTtsInitState> = _initState.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<LocalVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<LocalVoiceOption>> = _availableVoices.asStateFlow()

    init {
        initializeEngine()
    }

    private fun initializeEngine() {
        _initState.value = LocalTtsInitState.Initializing
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        configureDefaults(engine)
                        refreshVoices(engine)
                        val pkg = engine.defaultEngine ?: "system.tts"
                        _initState.value = LocalTtsInitState.Ready(pkg)
                    } else {
                        _initState.value = LocalTtsInitState.Error("Gagal memuat instance TTS.")
                    }
                } else {
                    _initState.value = LocalTtsInitState.Error(
                        "Mesin TTS sistem belum aktif. Pastikan Google Speech Services atau eSpeak terpasang."
                    )
                }
            }
        } catch (e: Exception) {
            _initState.value = LocalTtsInitState.Error(
                "Error inisialisasi TTS: ${e.localizedMessage ?: "tidak diketahui"}"
            )
        }
    }

    private fun configureDefaults(engine: TextToSpeech) {
        val indonesian = Locale.forLanguageTag("id-ID")
        val idResult = engine.isLanguageAvailable(indonesian)
        if (idResult >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = indonesian
        } else {
            val sysResult = engine.isLanguageAvailable(Locale.getDefault())
            if (sysResult >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = Locale.getDefault()
            } else {
                engine.language = Locale.US
            }
        }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val id = utteranceId ?: return
                if (!pendingFiles.containsKey(id) && !id.startsWith("pause_")) {
                    onUtteranceStarted(id)
                }
            }

            override fun onDone(utteranceId: String?) {
                val id = utteranceId ?: return
                val file = pendingFiles.remove(id)
                if (file != null) {
                    if (file.exists() && file.length() > 0L) {
                        onSynthesizeFinished(id, file, null)
                    } else {
                        onSynthesizeFinished(id, null, "File WAV kosong atau gagal ditulis.")
                    }
                } else if (id == activeFinalUtteranceId) {
                    activeFinalUtteranceId = null
                    onUtteranceFinished(id, true)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val id = utteranceId ?: return
                val file = pendingFiles.remove(id)
                if (file != null) {
                    file.delete()
                    onSynthesizeFinished(id, null, "Gagal merender audio WAV di perangkat.")
                } else {
                    activeFinalUtteranceId = null
                    onUtteranceFinished(id, false)
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val id = utteranceId ?: return
                val file = pendingFiles.remove(id)
                if (file != null) {
                    file.delete()
                    onSynthesizeFinished(id, null, "Gagal merender WAV (kode $errorCode).")
                } else {
                    activeFinalUtteranceId = null
                    onUtteranceFinished(id, false)
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val id = utteranceId ?: return
                val file = pendingFiles.remove(id)
                if (file != null) {
                    file.delete()
                    onSynthesizeFinished(id, null, "Proses render dibatalkan.")
                } else if (id == activeFinalUtteranceId || activeFinalUtteranceId == null) {
                    activeFinalUtteranceId = null
                    onUtteranceFinished(id, false)
                }
            }
        })
    }

    private fun refreshVoices(engine: TextToSpeech) {
        val rawVoices = runCatching { engine.voices }.getOrNull().orEmpty()
        val mapped = rawVoices
            .filter { it.locale != null }
            .map { voice ->
                val locale = voice.locale
                val shortName = voice.name
                    .substringAfterLast("#")
                    .replace("-", " ")
                    .replace("_", " ")
                    .replaceFirstChar { it.uppercase() }
                val langDisplay = locale.getDisplayLanguage(Locale.forLanguageTag("id-ID"))
                    .replaceFirstChar { it.uppercase() }
                val countryDisplay = locale.country.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                LocalVoiceOption(
                    id = voice.name,
                    displayName = if (shortName.length > 26) shortName.take(26) else shortName,
                    localeTag = locale.toLanguageTag(),
                    languageLabel = "$langDisplay$countryDisplay",
                    isOffline = !voice.isNetworkConnectionRequired,
                    quality = voice.quality,
                    rawVoice = voice
                )
            }
            .sortedWith(
                compareByDescending<LocalVoiceOption> { it.localeTag.startsWith("id", ignoreCase = true) }
                    .thenByDescending { it.localeTag.startsWith("en-US", ignoreCase = true) }
                    .thenByDescending { it.quality }
                    .thenByDescending { it.isOffline }
                    .thenBy { it.languageLabel }
                    .thenBy { it.displayName }
            )
        _availableVoices.value = mapped
    }

    fun speak(
        text: String,
        voiceOption: LocalVoiceOption?,
        speechRate: Float,
        pitch: Float,
        dynamicIntonation: Boolean = true
    ): Boolean {
        val engine = tts ?: return false
        if (_initState.value !is LocalTtsInitState.Ready) return false

        val segments = if (dynamicIntonation) {
            buildExpressiveSegments(text)
        } else {
            listOf(SpeechSegment(text = text, pitchMultiplier = 1f, rateMultiplier = 1f, pauseAfterMs = 0L))
        }

        if (segments.isEmpty()) return false

        var queuedAny = false
        val lastIndex = segments.lastIndex
        val finalId = "speak_final_${UUID.randomUUID()}"
        activeFinalUtteranceId = finalId

        segments.forEachIndexed { index, seg ->
            val segPitch = (pitch * seg.pitchMultiplier).coerceIn(0.5f, 2.0f)
            val segRate = (speechRate * seg.rateMultiplier).coerceIn(0.4f, 2.5f)
            applyVoiceAndParams(engine, voiceOption, segRate, segPitch)

            val utteranceId = if (index == lastIndex) finalId else "speak_${index}_${UUID.randomUUID()}"
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            }
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = engine.speak(seg.text, queueMode, params, utteranceId)
            if (result == TextToSpeech.SUCCESS) {
                queuedAny = true
            }
            if (index < lastIndex && seg.pauseAfterMs > 0L) {
                val pauseId = "pause_${index}_${UUID.randomUUID()}"
                engine.playSilentUtterance(seg.pauseAfterMs, TextToSpeech.QUEUE_ADD, pauseId)
            }
        }

        if (!queuedAny) {
            activeFinalUtteranceId = null
        }
        return queuedAny
    }

    private fun buildExpressiveSegments(rawText: String): List<SpeechSegment> {
        val normalized = rawText.replace(Regex("[ \t]+"), " ").trim()
        if (normalized.isEmpty()) return emptyList()

        // Split cleanly at sentence boundaries or newlines while keeping trailing punctuation
        val rawParts = normalized
            .split(Regex("(?<=[.!?;\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val segments = mutableListOf<SpeechSegment>()
        rawParts.forEachIndexed { idx, part ->
            val trimmed = part.trim()
            val lastChar = trimmed.lastOrNull()
            val (pitchMult, rateMult, pauseMs) = when (lastChar) {
                '?' -> Triple(1.07f, 0.96f, 360L)
                '!' -> Triple(1.06f, 1.05f, 340L)
                ';' -> Triple(0.98f, 0.97f, 260L)
                '.' -> {
                    // Subtle pitch variation across sequential sentences to break monotony
                    val altPitch = if (idx % 2 == 0) 1.00f else 0.96f
                    Triple(altPitch, 1.00f, 360L)
                }
                else -> Triple(1.00f, 1.00f, 220L)
            }
            segments.add(
                SpeechSegment(
                    text = trimmed,
                    pitchMultiplier = pitchMult,
                    rateMultiplier = rateMult,
                    pauseAfterMs = pauseMs
                )
            )
        }
        return segments
    }

    fun synthesizeToWav(
        text: String,
        outputFile: File,
        voiceOption: LocalVoiceOption?,
        speechRate: Float,
        pitch: Float
    ): Boolean {
        val engine = tts ?: return false
        if (_initState.value !is LocalTtsInitState.Ready) return false

        applyVoiceAndParams(engine, voiceOption, speechRate, pitch)
        val utteranceId = "wav_${UUID.randomUUID()}"
        pendingFiles[utteranceId] = outputFile
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val result = engine.synthesizeToFile(text, params, outputFile, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            pendingFiles.remove(utteranceId)
            return false
        }
        return true
    }

    private fun applyVoiceAndParams(
        engine: TextToSpeech,
        voiceOption: LocalVoiceOption?,
        speechRate: Float,
        pitch: Float
    ) {
        if (voiceOption != null) {
            runCatching { engine.voice = voiceOption.rawVoice }
        }
        engine.setSpeechRate(speechRate.coerceIn(0.4f, 2.5f))
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
    }

    fun stop() {
        activeFinalUtteranceId = null
        runCatching { tts?.stop() }
        pendingFiles.clear()
    }

    fun retryInit() {
        shutdown()
        initializeEngine()
    }

    fun shutdown() {
        activeFinalUtteranceId = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        pendingFiles.clear()
    }
}
