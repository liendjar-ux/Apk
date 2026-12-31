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
                if (!pendingFiles.containsKey(id)) {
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
                } else {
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
                    onUtteranceFinished(id, false)
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val id = utteranceId ?: return
                val file = pendingFiles.remove(id)
                if (file != null) {
                    file.delete()
                    onSynthesizeFinished(id, null, "Proses render dibatalkan.")
                } else {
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
                val langCode = locale.language.lowercase()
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
                    .thenByDescending { it.isOffline }
                    .thenByDescending { it.quality }
                    .thenBy { it.languageLabel }
                    .thenBy { it.displayName }
            )
        _availableVoices.value = mapped
    }

    fun speak(
        text: String,
        voiceOption: LocalVoiceOption?,
        speechRate: Float,
        pitch: Float
    ): Boolean {
        val engine = tts ?: return false
        if (_initState.value !is LocalTtsInitState.Ready) return false

        applyVoiceAndParams(engine, voiceOption, speechRate, pitch)
        val utteranceId = "speak_${UUID.randomUUID()}"
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        return result == TextToSpeech.SUCCESS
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
        runCatching { tts?.stop() }
        pendingFiles.clear()
    }

    fun retryInit() {
        shutdown()
        initializeEngine()
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        pendingFiles.clear()
    }
}
