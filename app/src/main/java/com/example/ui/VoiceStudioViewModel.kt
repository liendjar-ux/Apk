package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiExpressionPreset
import com.example.ai.GeminiTtsCatalog
import com.example.ai.GeminiTtsResult
import com.example.ai.GeminiTtsService
import com.example.ai.GeminiVoiceOption
import com.example.ai.SpeakerConfig
import com.example.audio.AudioPlayerManager
import com.example.audio.LocalTtsInitState
import com.example.audio.LocalTtsManager
import com.example.audio.LocalVoiceOption
import com.example.audio.PlaybackState
import com.example.audio.RecordingState
import com.example.audio.VoiceSampleRecorder
import com.example.data.ConnectionTestResult
import com.example.data.RemoteTtsResult
import com.example.data.ServerConfig
import com.example.data.ServerConfigStore
import com.example.data.ServerVoicesResult
import com.example.data.TtsClipEntity
import com.example.data.TtsRepository
import com.example.data.VoiceStudioDatabase
import com.example.firebase.CloudRepository
import com.example.firebase.ScriptPresetDoc
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface CloudPresetsUiState {
    data object Loading : CloudPresetsUiState
    data class Success(val presets: List<ScriptPresetDoc>) : CloudPresetsUiState
    data class Error(val message: String) : CloudPresetsUiState
}

enum class TtsEngineMode {
    AI,
    LOCAL,
    CLONE,
    SERVER
}

enum class StudioDestination {
    STUDIO,
    HISTORY,
    SERVER
}

enum class SynthesisPhase {
    IDLE,
    SPEAKING,
    SYNTHESIZING
}

enum class VoiceCharacterPreset(
    val label: String,
    val rate: Float,
    val pitch: Float
) {
    NORMAL("Normal", 1.00f, 1.00f),
    CERIA("Ceria", 1.12f, 1.18f),
    BERWIBAWA("Berwibawa", 0.90f, 0.78f),
    SANTAI("Santai", 0.88f, 0.94f),
    BERITA("Berita", 1.08f, 0.98f),
    TINGGI("Imut / Tinggi", 1.10f, 1.38f),
    DRAMATIS("Dramatis", 0.80f, 0.84f)
}

data class DeviceDiagnostics(
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val is32BitOnly: Boolean,
    val manufacturerModel: String,
    val androidVersion: String,
    val sdkInt: Int
)

data class StudioUiState(
    val currentDestination: StudioDestination = StudioDestination.STUDIO,
    val engineMode: TtsEngineMode = TtsEngineMode.AI,
    val scriptText: String = "",
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val selectedPreset: VoiceCharacterPreset = VoiceCharacterPreset.NORMAL,
    val dynamicIntonation: Boolean = true,
    val selectedVoice: LocalVoiceOption? = null,
    val geminiVoiceId: String = "Kore",
    val geminiLanguageCode: String = "id-ID",
    val selectedExpression: GeminiExpressionPreset = GeminiExpressionPreset.NATURAL,
    val styleInstruction: String = "",
    val isMultiSpeaker: Boolean = false,
    val speakers: List<SpeakerConfig> = defaultSpeakers(),
    val editingSpeakerId: String? = null,
    val showGeminiVoicePicker: Boolean = false,
    val showCloudPresetsSheet: Boolean = false,
    val showSavePresetDialog: Boolean = false,
    val synthesisPhase: SynthesisPhase = SynthesisPhase.IDLE,
    val serverConfig: ServerConfig = ServerConfig(),
    val isTestingConnection: Boolean = false,
    val connectionTestResult: ConnectionTestResult? = null,
    val isFetchingServerVoices: Boolean = false,
    val diskUsageBytes: Long = 0L,
    val showVoicePicker: Boolean = false,
    val showServerVoicePicker: Boolean = false
)

class VoiceStudioViewModel(
    application: Application,
    private val cloudRepository: CloudRepository?,
    private val initialDisplayName: String
) : AndroidViewModel(application) {
    private val database = VoiceStudioDatabase.getInstance(application)
    private val repository = TtsRepository(application, database.ttsClipDao())
    private val serverConfigStore = ServerConfigStore(application)
    private val audioPlayer = AudioPlayerManager(viewModelScope)
    private val sampleRecorder = VoiceSampleRecorder(application, viewModelScope)
    private val geminiTtsService = GeminiTtsService()
    private var activeGeminiJob: Job? = null

    private var pendingWavMeta: PendingWavMeta? = null

    private data class PendingWavMeta(
        val text: String,
        val voiceLabel: String,
        val speechRate: Float,
        val pitch: Float
    )

    private val localTts = LocalTtsManager(
        context = application,
        onUtteranceStarted = {
            _uiState.update { it.copy(synthesisPhase = SynthesisPhase.SPEAKING) }
        },
        onUtteranceFinished = { _, success ->
            _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
            if (!success) {
                emitMessage("Pemutaran suara dihentikan atau gagal.")
            }
        },
        onSynthesizeFinished = { _, file, error ->
            handleLocalWavFinished(file, error)
        }
    )

    private val _uiState = MutableStateFlow(
        StudioUiState(
            engineMode = if (cloudRepository != null) TtsEngineMode.AI else TtsEngineMode.LOCAL,
            scriptText = "Halo! Ini adalah uji suara Bahasa Indonesia di VoiceStudio Lite untuk perangkat ARMv7.",
            serverConfig = serverConfigStore.load()
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val ttsInitState: StateFlow<LocalTtsInitState> = localTts.initState
    val availableVoices: StateFlow<List<LocalVoiceOption>> = localTts.availableVoices
    val playbackState: StateFlow<PlaybackState> = audioPlayer.playbackState
    val recordingState: StateFlow<RecordingState> = sampleRecorder.state

    val clips: StateFlow<List<TtsClipEntity>> = repository.allClips
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val cloudPresetsState: StateFlow<CloudPresetsUiState> = (
        cloudRepository?.observePresets()
            ?.map<List<ScriptPresetDoc>, CloudPresetsUiState> { CloudPresetsUiState.Success(it) }
            ?.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudPresetsUiState.Error(rootError.message ?: "Gagal memuat preset cloud."))
            }
            ?: flowOf(CloudPresetsUiState.Success(emptyList()))
        )
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = if (cloudRepository != null) CloudPresetsUiState.Loading else CloudPresetsUiState.Success(emptyList())
        )

    val cloudClipCount: StateFlow<Int> = (
        cloudRepository?.observeCloudClips()
            ?.map { it.size }
            ?.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(0)
            }
            ?: flowOf(0)
        )
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0
        )

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val deviceDiagnostics: DeviceDiagnostics = run {
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val primary = abis.firstOrNull() ?: "unknown"
        val has64 = abis.any { it.contains("64") }
        DeviceDiagnostics(
            primaryAbi = primary,
            supportedAbis = abis,
            is32BitOnly = !has64,
            manufacturerModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    init {
        refreshDiskUsage()
        if (cloudRepository != null) {
            viewModelScope.launch {
                cloudRepository.ensureUserProfile(displayName = initialDisplayName)
            }
        }
    }

    fun navigateTo(destination: StudioDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
        if (destination == StudioDestination.SERVER) {
            refreshDiskUsage()
        }
    }

    fun setEngineMode(mode: TtsEngineMode) {
        stopAllAudio()
        _uiState.update { it.copy(engineMode = mode) }
    }

    fun updateScriptText(value: String) {
        _uiState.update { it.copy(scriptText = value) }
    }

    fun updateSpeechRate(value: Float) {
        _uiState.update { it.copy(speechRate = value.coerceIn(0.5f, 2.0f)) }
    }

    fun updatePitch(value: Float) {
        _uiState.update { it.copy(pitch = value.coerceIn(0.5f, 1.8f)) }
    }

    fun applyVoicePreset(preset: VoiceCharacterPreset) {
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                speechRate = preset.rate,
                pitch = preset.pitch
            )
        }
    }

    fun setDynamicIntonation(enabled: Boolean) {
        _uiState.update { it.copy(dynamicIntonation = enabled) }
    }

    fun resetAudioParameters() {
        _uiState.update {
            it.copy(
                selectedPreset = VoiceCharacterPreset.NORMAL,
                speechRate = 1.0f,
                pitch = 1.0f,
                dynamicIntonation = true,
                selectedExpression = GeminiExpressionPreset.NATURAL,
                styleInstruction = ""
            )
        }
    }

    fun setGeminiVoicePickerVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showGeminiVoicePicker = visible,
                editingSpeakerId = if (!visible) null else it.editingSpeakerId
            )
        }
    }

    fun openSpeakerVoicePicker(speakerId: String) {
        _uiState.update {
            it.copy(
                editingSpeakerId = speakerId,
                showGeminiVoicePicker = true
            )
        }
    }

    fun selectGeminiVoice(voice: GeminiVoiceOption) {
        val editingId = _uiState.value.editingSpeakerId
        if (editingId != null) {
            var updatedSpeakerName = "Speaker"
            _uiState.update { state ->
                val updatedList = state.speakers.map { speaker ->
                    if (speaker.id == editingId) {
                        updatedSpeakerName = speaker.name.ifBlank { "Speaker" }
                        speaker.copy(voiceId = voice.id)
                    } else {
                        speaker
                    }
                }
                state.copy(
                    speakers = updatedList,
                    editingSpeakerId = null,
                    showGeminiVoicePicker = false
                )
            }
            emitMessage("Suara $updatedSpeakerName diubah ke ${voice.label}.")
        } else {
            _uiState.update {
                it.copy(
                    geminiVoiceId = voice.id,
                    editingSpeakerId = null,
                    showGeminiVoicePicker = false
                )
            }
            emitMessage("Karakter AI dipilih: ${voice.label} (${voice.characterDesc}).")
        }
    }

    fun setMultiSpeakerMode(enabled: Boolean) {
        _uiState.update { state ->
            val ensuredSpeakers = if (enabled && state.speakers.size < 2) {
                defaultSpeakers(firstVoiceId = state.geminiVoiceId)
            } else {
                state.speakers
            }
            state.copy(
                isMultiSpeaker = enabled,
                speakers = ensuredSpeakers
            )
        }
    }

    fun addSpeaker() {
        var addedMessage: String? = null
        _uiState.update { state ->
            if (!state.isMultiSpeaker) {
                val baseSpeakers = if (state.speakers.size >= 2) {
                    state.speakers
                } else {
                    defaultSpeakers(firstVoiceId = state.geminiVoiceId)
                }
                addedMessage = "Mode Multi-Speaker aktif (${baseSpeakers.size} pembicara)."
                state.copy(
                    isMultiSpeaker = true,
                    speakers = baseSpeakers
                )
            } else if (state.speakers.size < MAX_SPEAKERS) {
                val usedVoices = state.speakers.map { it.voiceId.lowercase() }.toSet()
                val nextVoice = GeminiTtsCatalog.voices
                    .firstOrNull { it.id.lowercase() !in usedVoices }
                    ?.id ?: GeminiTtsCatalog.voices[state.speakers.size % GeminiTtsCatalog.voices.size].id
                val nextIndex = state.speakers.size + 1
                val newSpeaker = SpeakerConfig(
                    id = "spk_${System.currentTimeMillis()}_$nextIndex",
                    name = "Speaker $nextIndex",
                    voiceId = nextVoice
                )
                addedMessage = "${newSpeaker.name} ditambahkan (${GeminiTtsCatalog.findVoice(nextVoice).label})."
                state.copy(speakers = state.speakers + newSpeaker)
            } else {
                addedMessage = "Maksimal $MAX_SPEAKERS pembicara dalam satu dialog."
                state
            }
        }
        addedMessage?.let(::emitMessage)
    }

    fun removeSpeaker(speakerId: String) {
        _uiState.update { state ->
            val remaining = state.speakers.filterNot { it.id == speakerId }
            if (remaining.size <= 1) {
                val fallbackVoice = remaining.firstOrNull()?.voiceId ?: state.geminiVoiceId
                state.copy(
                    isMultiSpeaker = false,
                    geminiVoiceId = fallbackVoice,
                    speakers = defaultSpeakers(firstVoiceId = fallbackVoice),
                    editingSpeakerId = if (state.editingSpeakerId == speakerId) null else state.editingSpeakerId
                )
            } else {
                state.copy(
                    speakers = remaining,
                    editingSpeakerId = if (state.editingSpeakerId == speakerId) null else state.editingSpeakerId
                )
            }
        }
    }

    fun updateSpeakerName(speakerId: String, rawName: String) {
        val sanitized = rawName
            .replace("\n", "")
            .replace("\r", "")
            .replace(":", "")
            .take(32)
        _uiState.update { state ->
            state.copy(
                speakers = state.speakers.map { speaker ->
                    if (speaker.id == speakerId) speaker.copy(name = sanitized) else speaker
                }
            )
        }
    }

    fun insertSpeakerCue(speakerName: String) {
        val cleanName = speakerName.trim().ifBlank { "Speaker" }
        _uiState.update { state ->
            val current = state.scriptText
            val updated = when {
                current.isBlank() -> "$cleanName: "
                current.endsWith("\n") -> "$current$cleanName: "
                else -> "$current\n$cleanName: "
            }
            state.copy(scriptText = updated)
        }
    }

    fun loadSampleDialogue() {
        _uiState.update { state ->
            val activeSpeakers = if (state.speakers.size >= 2) {
                state.speakers
            } else {
                defaultSpeakers(firstVoiceId = state.geminiVoiceId)
            }
            val lines = listOf(
                "[excited] Halo semuanya! Selamat datang di obrolan santai hari ini.",
                "[laughs] Wah, seru banget akhirnya kita bisa ngumpul bareng di sini!",
                "[smiling] Benar banget! [short pause] Topik kita kali ini pasti bikin penasaran.",
                "Kalau gitu, langsung aja kita mulai dari cerita pertama!",
                "[whispers] Jangan bilang siapa-siapa, tapi bagian akhirnya paling mengejutkan.",
                "[excited] Siap! Yuk kita dengerin bareng-bareng!"
            )
            val script = if (activeSpeakers.size == 2) {
                val s1 = activeSpeakers[0].name.trim().ifBlank { "Speaker 1" }
                val s2 = activeSpeakers[1].name.trim().ifBlank { "Speaker 2" }
                "$s1: ${lines[0]}\n$s2: ${lines[1]}\n$s1: ${lines[2]}\n$s2: ${lines[3]}"
            } else {
                activeSpeakers.mapIndexed { idx, speaker ->
                    val name = speaker.name.trim().ifBlank { "Speaker ${idx + 1}" }
                    "$name: ${lines[idx % lines.size]}"
                }.joinToString("\n")
            }
            state.copy(
                isMultiSpeaker = true,
                speakers = activeSpeakers,
                scriptText = script
            )
        }
        emitMessage("Contoh dialog dimuat. Tekan Putar untuk mencoba!")
    }

    fun setGeminiLanguageCode(languageCode: String) {
        _uiState.update { it.copy(geminiLanguageCode = languageCode) }
    }

    fun applyExpressionPreset(preset: GeminiExpressionPreset) {
        _uiState.update {
            it.copy(
                selectedExpression = preset,
                styleInstruction = preset.stylePrompt
            )
        }
    }

    fun updateStyleInstruction(value: String) {
        _uiState.update { it.copy(styleInstruction = value) }
    }

    fun appendExpressionTag(cue: String) {
        _uiState.update { state ->
            val current = state.scriptText
            val updated = when {
                current.isBlank() -> "$cue "
                current.endsWith(" ") || current.endsWith("\n") -> "$current$cue "
                else -> "$current $cue "
            }
            state.copy(scriptText = updated)
        }
    }

    fun setCloudPresetsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showCloudPresetsSheet = visible) }
    }

    fun setSavePresetDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showSavePresetDialog = visible) }
    }

    fun saveCurrentAsCloudPreset(title: String) {
        val state = _uiState.value
        val script = state.scriptText.trim()
        if (script.isEmpty()) {
            emitMessage("Isi naskah terlebih dahulu sebelum menyimpan ke Cloud.")
            return
        }
        val activeVoice = when (state.engineMode) {
            TtsEngineMode.AI -> state.geminiVoiceId
            TtsEngineMode.LOCAL -> state.selectedVoice?.id ?: "default"
            TtsEngineMode.CLONE -> state.serverConfig.refSampleName.ifBlank { "clone" }
            TtsEngineMode.SERVER -> state.serverConfig.voiceName.ifBlank { "default" }
        }
        val cloud = cloudRepository
        if (cloud == null) {
            _uiState.update { it.copy(showSavePresetDialog = false) }
            emitMessage("Cloud sync tidak aktif di build APK ini (google-services.json tidak ada).")
            return
        }
        _uiState.update { it.copy(showSavePresetDialog = false) }
        viewModelScope.launch {
            val result = cloud.savePreset(
                title = title,
                scriptText = script,
                engineMode = state.engineMode.name,
                voiceId = activeVoice,
                languageCode = state.geminiLanguageCode,
                expressionPreset = state.selectedExpression.name,
                styleInstruction = state.styleInstruction,
                speechRate = state.speechRate,
                pitch = state.pitch
            )
            result.onSuccess {
                emitMessage("Preset \"$title\" tersimpan ke Cloud.")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Gagal menyimpan preset ke Cloud.")
            }
        }
    }

    fun loadCloudPreset(preset: ScriptPresetDoc) {
        val mode = TtsEngineMode.entries.firstOrNull { it.name == preset.engineMode } ?: TtsEngineMode.AI
        val expression = GeminiExpressionPreset.entries.firstOrNull { it.name == preset.expressionPreset }
            ?: GeminiExpressionPreset.NATURAL
        _uiState.update {
            it.copy(
                engineMode = mode,
                scriptText = preset.scriptText,
                geminiVoiceId = if (mode == TtsEngineMode.AI) preset.voiceId.ifBlank { "Kore" } else it.geminiVoiceId,
                geminiLanguageCode = preset.languageCode.ifBlank { "id-ID" },
                selectedExpression = expression,
                styleInstruction = preset.styleInstruction,
                speechRate = preset.speechRate.toFloat().coerceIn(0.5f, 2.0f),
                pitch = preset.pitch.toFloat().coerceIn(0.5f, 1.8f),
                showCloudPresetsSheet = false
            )
        }
        emitMessage("Preset \"${preset.title}\" dimuat ke Studio.")
    }

    fun deleteCloudPreset(preset: ScriptPresetDoc) {
        val cloud = cloudRepository ?: return
        viewModelScope.launch {
            cloud.deletePreset(preset.id)
                .onSuccess { emitMessage("Preset \"${preset.title}\" dihapus dari Cloud.") }
                .onFailure { err -> emitMessage(err.localizedMessage ?: "Gagal menghapus preset cloud.") }
        }
    }

    fun setVoicePickerVisible(visible: Boolean) {
        _uiState.update { it.copy(showVoicePicker = visible) }
    }

    fun setServerVoicePickerVisible(visible: Boolean) {
        _uiState.update { it.copy(showServerVoicePicker = visible) }
    }

    fun selectVoice(voice: LocalVoiceOption?) {
        _uiState.update { it.copy(selectedVoice = voice, showVoicePicker = false) }
    }

    fun selectServerVoice(voiceName: String, closeSheet: Boolean = true) {
        val clean = voiceName.trim()
        if (clean.isEmpty()) return
        val updated = _uiState.value.serverConfig.copy(voiceName = clean)
        serverConfigStore.save(updated)
        _uiState.update {
            it.copy(
                serverConfig = updated,
                showServerVoicePicker = if (closeSheet) false else it.showServerVoicePicker
            )
        }
        emitMessage("Karakter suara server diubah ke \"$clean\".")
    }

    fun fetchServerVoices(configOverride: ServerConfig? = null) {
        if (_uiState.value.isFetchingServerVoices) return
        val targetConfig = configOverride ?: _uiState.value.serverConfig
        _uiState.update { it.copy(isFetchingServerVoices = true) }
        viewModelScope.launch {
            when (val result = repository.fetchServerVoices(targetConfig)) {
                is ServerVoicesResult.Success -> {
                    val merged = targetConfig.copy(cachedServerVoices = result.voices)
                    serverConfigStore.save(merged)
                    _uiState.update {
                        it.copy(
                            isFetchingServerVoices = false,
                            serverConfig = merged
                        )
                    }
                    emitMessage("Berhasil memuat ${result.voices.size} suara dari ${result.endpoint}.")
                }
                is ServerVoicesResult.Error -> {
                    _uiState.update { it.copy(isFetchingServerVoices = false) }
                    emitMessage(result.message)
                }
            }
        }
    }

    fun retryLocalTts() {
        localTts.retryInit()
    }

    fun speakOrStop() {
        val state = _uiState.value
        if (state.synthesisPhase != SynthesisPhase.IDLE || playbackState.value.isPlaying) {
            stopAllAudio()
            return
        }

        val text = state.scriptText.trim()
        if (text.isEmpty()) {
            emitMessage("Masukkan teks terlebih dahulu.")
            return
        }

        when (state.engineMode) {
            TtsEngineMode.AI -> synthesizeViaGemini(text, state, autoPlay = true)
            TtsEngineMode.LOCAL -> speakLocally(text, state)
            TtsEngineMode.CLONE -> synthesizeVoiceClone(text, state, autoPlay = true)
            TtsEngineMode.SERVER -> synthesizeViaServer(text, state, autoPlay = true)
        }
    }

    fun saveAudioFile() {
        val state = _uiState.value
        if (state.synthesisPhase == SynthesisPhase.SYNTHESIZING) return

        val text = state.scriptText.trim()
        if (text.isEmpty()) {
            emitMessage("Masukkan teks sebelum menyimpan audio.")
            return
        }

        stopAllAudio()

        when (state.engineMode) {
            TtsEngineMode.AI -> synthesizeViaGemini(text, state, autoPlay = false)
            TtsEngineMode.LOCAL -> saveLocalWav(text, state)
            TtsEngineMode.CLONE -> synthesizeVoiceClone(text, state, autoPlay = false)
            TtsEngineMode.SERVER -> synthesizeViaServer(text, state, autoPlay = false)
        }
    }

    private fun synthesizeViaGemini(text: String, state: StudioUiState, autoPlay: Boolean) {
        activeGeminiJob?.cancel()
        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.SYNTHESIZING) }

        val useMultiSpeaker = state.isMultiSpeaker && state.speakers.size >= 2
        if (useMultiSpeaker) {
            val validNames = state.speakers.map { it.name.trim() }.filter { it.isNotEmpty() }
            if (validNames.size < 2) {
                _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
                emitMessage("Isi nama minimal 2 pembicara terlebih dahulu.")
                return
            }
            val distinctLower = validNames.map { it.lowercase() }.toSet()
            if (distinctLower.size < validNames.size) {
                _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
                emitMessage("Nama setiap pembicara harus berbeda.")
                return
            }
        }

        activeGeminiJob = viewModelScope.launch {
            val result = if (useMultiSpeaker) {
                geminiTtsService.synthesizeMultiSpeaker(
                    scriptText = text,
                    speakers = state.speakers,
                    languageCode = state.geminiLanguageCode,
                    styleInstruction = state.styleInstruction,
                    createOutputFile = repository::createOutputFile
                )
            } else {
                geminiTtsService.synthesize(
                    scriptText = text,
                    voiceName = state.geminiVoiceId,
                    languageCode = state.geminiLanguageCode,
                    styleInstruction = state.styleInstruction,
                    createOutputFile = repository::createOutputFile
                )
            }
            when (result) {
                is GeminiTtsResult.Success -> {
                    val exprSuffix = if (state.selectedExpression != GeminiExpressionPreset.NATURAL) {
                        " • ${state.selectedExpression.label}"
                    } else if (state.styleInstruction.isNotBlank()) {
                        " • Kustom"
                    } else {
                        ""
                    }
                    val baseVoiceLabel = if (useMultiSpeaker) {
                        val names = state.speakers.joinToString("/") { it.name.trim().ifBlank { "S" } }
                        "Multi ($names)".take(140)
                    } else {
                        state.geminiVoiceId
                    }
                    val clip = TtsClipEntity(
                        text = text,
                        filePath = result.file.absolutePath,
                        fileName = result.file.name,
                        engineType = "GEMINI_AI",
                        voiceLabel = "$baseVoiceLabel$exprSuffix (${state.geminiLanguageCode})",
                        speechRate = 1.0f,
                        pitch = 1.0f,
                        mimeType = result.mimeType,
                        fileSizeBytes = result.sizeBytes
                    )
                    repository.insertClip(clip)
                    mirrorClipToCloud(clip)
                    refreshDiskUsage()
                    _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }

                    if (autoPlay) {
                        audioPlayer.playFile(result.file) { err -> emitMessage(err) }
                    } else {
                        emitMessage("Audio AI tersimpan di Riwayat (${formatBytes(result.sizeBytes)}).")
                    }
                }
                is GeminiTtsResult.Error -> {
                    _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
                    emitMessage(result.message)
                }
            }
        }
    }

    fun toggleSampleRecording() {
        if (sampleRecorder.state.value.isRecording) {
            val file = sampleRecorder.stopRecording()
            if (file != null) {
                replaceSavedSample(file, "Rekaman ${file.nameWithoutExtension.takeLast(6)}.m4a")
                emitMessage("Sampel suara tersimpan (${formatBytes(file.length())}).")
            } else {
                emitMessage("Rekaman terlalu pendek atau gagal disimpan.")
            }
        } else {
            stopAllAudio()
            sampleRecorder.startRecording { err -> emitMessage(err) }
        }
    }

    fun importVoiceSample(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.getOrNull().orEmpty().ifBlank { "sample_audio.wav" }

            val ext = displayName.substringAfterLast('.', "wav").lowercase()
                .takeIf { it in listOf("wav", "mp3", "m4a", "ogg", "flac") } ?: "wav"

            val dest = File(sampleRecorder.samplesDir, "import_${System.currentTimeMillis()}.$ext")
            val ok = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Tidak bisa membaca file.")
            }.isSuccess

            if (ok && dest.exists() && dest.length() > 0L) {
                replaceSavedSample(dest, displayName)
                emitMessage("Sampel \"$displayName\" siap dipakai (${formatBytes(dest.length())}).")
            } else {
                dest.delete()
                emitMessage("Gagal mengimpor file audio.")
            }
        }
    }

    private fun replaceSavedSample(newFile: File, displayName: String) {
        val oldPath = _uiState.value.serverConfig.refSamplePath
        if (oldPath.isNotBlank() && oldPath != newFile.absolutePath) {
            runCatching { File(oldPath).delete() }
        }
        val updated = _uiState.value.serverConfig.copy(
            refSamplePath = newFile.absolutePath,
            refSampleName = displayName
        )
        serverConfigStore.save(updated)
        _uiState.update { it.copy(serverConfig = updated) }
    }

    fun updateSampleTranscript(transcript: String) {
        val updated = _uiState.value.serverConfig.copy(refSampleText = transcript)
        serverConfigStore.save(updated)
        _uiState.update { it.copy(serverConfig = updated) }
    }

    fun previewSavedSample() {
        val path = _uiState.value.serverConfig.refSamplePath
        if (path.isBlank()) {
            emitMessage("Belum ada sampel suara.")
            return
        }
        val file = File(path)
        if (!file.exists()) {
            emitMessage("File sampel tidak ditemukan.")
            return
        }
        localTts.stop()
        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
        audioPlayer.togglePlay(file) { err -> emitMessage(err) }
    }

    fun clearSavedSample() {
        val oldPath = _uiState.value.serverConfig.refSamplePath
        if (oldPath.isNotBlank()) {
            if (playbackState.value.activeFilePath == oldPath) {
                audioPlayer.stop()
            }
            runCatching { File(oldPath).delete() }
        }
        val updated = _uiState.value.serverConfig.copy(
            refSamplePath = "",
            refSampleName = ""
        )
        serverConfigStore.save(updated)
        _uiState.update { it.copy(serverConfig = updated) }
        emitMessage("Sampel suara dihapus.")
    }

    private fun synthesizeVoiceClone(text: String, state: StudioUiState, autoPlay: Boolean) {
        if (!state.serverConfig.isConfigured) {
            emitMessage("Atur Base URL server Voice Cloning di tab Server dulu.")
            _uiState.update { it.copy(currentDestination = StudioDestination.SERVER) }
            return
        }
        val sampleFile = File(state.serverConfig.refSamplePath)
        if (state.serverConfig.refSamplePath.isBlank() || !sampleFile.exists()) {
            emitMessage("Rekam atau pilih file sampel suara terlebih dahulu.")
            return
        }

        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.SYNTHESIZING) }
        viewModelScope.launch {
            when (val result = repository.synthesizeVoiceClone(
                config = state.serverConfig,
                text = text,
                sampleFile = sampleFile,
                sampleTranscript = state.serverConfig.refSampleText,
                speed = state.speechRate,
                pitch = state.pitch
            )) {
                is RemoteTtsResult.Success -> {
                    val clip = TtsClipEntity(
                        text = text,
                        filePath = result.file.absolutePath,
                        fileName = result.file.name,
                        engineType = "CLONE",
                        voiceLabel = "Clone • ${state.serverConfig.refSampleName.ifBlank { "sampel" }}",
                        speechRate = state.speechRate,
                        pitch = state.pitch,
                        mimeType = result.mimeType,
                        fileSizeBytes = result.sizeBytes
                    )
                    repository.insertClip(clip)
                    mirrorClipToCloud(clip)
                    refreshDiskUsage()
                    _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }

                    if (autoPlay) {
                        audioPlayer.playFile(result.file) { err -> emitMessage(err) }
                    } else {
                        emitMessage("Audio clone tersimpan (${formatBytes(result.sizeBytes)}).")
                    }
                }
                is RemoteTtsResult.Error -> {
                    _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
                    emitMessage(result.message)
                }
            }
        }
    }

    private fun speakLocally(text: String, state: StudioUiState) {
        if (ttsInitState.value !is LocalTtsInitState.Ready) {
            emitMessage("Mesin TTS lokal belum siap. Coba tekan Muat Ulang.")
            return
        }
        val started = localTts.speak(
            text = text,
            voiceOption = state.selectedVoice,
            speechRate = state.speechRate,
            pitch = state.pitch,
            dynamicIntonation = state.dynamicIntonation
        )
        if (started) {
            _uiState.update { it.copy(synthesisPhase = SynthesisPhase.SPEAKING) }
        } else {
            emitMessage("Gagal memulai pembacaan TTS.")
        }
    }

    private fun saveLocalWav(text: String, state: StudioUiState) {
        if (ttsInitState.value !is LocalTtsInitState.Ready) {
            emitMessage("Mesin TTS lokal belum siap.")
            return
        }
        val outFile = repository.createOutputFile("wav")
        val voiceLabel = state.selectedVoice?.let { "${it.displayName} (${it.localeTag})" }
            ?: "Suara Sistem"
        pendingWavMeta = PendingWavMeta(
            text = text,
            voiceLabel = voiceLabel,
            speechRate = state.speechRate,
            pitch = state.pitch
        )
        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.SYNTHESIZING) }
        val ok = localTts.synthesizeToWav(
            text = text,
            outputFile = outFile,
            voiceOption = state.selectedVoice,
            speechRate = state.speechRate,
            pitch = state.pitch
        )
        if (!ok) {
            pendingWavMeta = null
            outFile.delete()
            _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
            emitMessage("Mesin TTS tidak mendukung ekspor WAV di perangkat ini.")
        }
    }

    private fun handleLocalWavFinished(file: File?, error: String?) {
        val meta = pendingWavMeta
        pendingWavMeta = null
        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }

        if (error != null || file == null || meta == null) {
            emitMessage(error ?: "Gagal menyimpan file WAV.")
            return
        }

        viewModelScope.launch {
            val localClip = TtsClipEntity(
                text = meta.text,
                filePath = file.absolutePath,
                fileName = file.name,
                engineType = "LOCAL",
                voiceLabel = meta.voiceLabel,
                speechRate = meta.speechRate,
                pitch = meta.pitch,
                mimeType = "audio/wav",
                fileSizeBytes = file.length()
            )
            repository.insertClip(localClip)
            mirrorClipToCloud(localClip)
            refreshDiskUsage()
            emitMessage("WAV tersimpan di Riwayat (${formatBytes(file.length())}).")
        }
    }

    private fun synthesizeViaServer(text: String, state: StudioUiState, autoPlay: Boolean) {
        if (!state.serverConfig.isConfigured) {
            emitMessage("Isi URL server di tab Server untuk memakai mode Server API.")
            _uiState.update { it.copy(currentDestination = StudioDestination.SERVER) }
            return
        }

        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.SYNTHESIZING) }
        viewModelScope.launch {
            when (val result = repository.synthesizeViaServer(
                config = state.serverConfig,
                text = text,
                speed = state.speechRate,
                pitch = state.pitch
            )) {
                is RemoteTtsResult.Success -> {
                    val clip = TtsClipEntity(
                        text = text,
                        filePath = result.file.absolutePath,
                        fileName = result.file.name,
                        engineType = "SERVER",
                        voiceLabel = "${state.serverConfig.voiceName.ifBlank { "default" }} • ${state.serverConfig.modelName.ifBlank { "api" }}",
                        speechRate = state.speechRate,
                        pitch = state.pitch,
                        mimeType = result.mimeType,
                        fileSizeBytes = result.sizeBytes
                    )
                    repository.insertClip(clip)
                    mirrorClipToCloud(clip)
                    refreshDiskUsage()
                    _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }

                    if (autoPlay) {
                        audioPlayer.playFile(result.file) { err -> emitMessage(err) }
                    } else {
                        emitMessage("Audio server tersimpan (${formatBytes(result.sizeBytes)}).")
                    }
                }
                is RemoteTtsResult.Error -> {
                    _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
                    emitMessage(result.message)
                }
            }
        }
    }

    fun toggleClipPlayback(clip: TtsClipEntity) {
        localTts.stop()
        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
        audioPlayer.togglePlay(File(clip.filePath)) { err ->
            emitMessage(err)
        }
    }

    fun seekPlayback(fraction: Float) {
        audioPlayer.seekTo(fraction)
    }

    fun loadClipIntoEditor(clip: TtsClipEntity) {
        _uiState.update {
            it.copy(
                scriptText = clip.text,
                speechRate = clip.speechRate.coerceIn(0.5f, 2.0f),
                pitch = clip.pitch.coerceIn(0.5f, 1.8f),
                currentDestination = StudioDestination.STUDIO
            )
        }
        emitMessage("Naskah dimuat ke Studio.")
    }

    fun deleteClip(clip: TtsClipEntity) {
        if (playbackState.value.activeFilePath == clip.filePath) {
            audioPlayer.stop()
        }
        viewModelScope.launch {
            repository.deleteClip(clip)
            refreshDiskUsage()
            emitMessage("Rekaman dihapus.")
        }
    }

    fun saveServerConfig(config: ServerConfig) {
        serverConfigStore.save(config)
        _uiState.update { it.copy(serverConfig = config, connectionTestResult = null) }
        emitMessage("Pengaturan server disimpan.")
    }

    fun testConnection(config: ServerConfig) {
        if (_uiState.value.isTestingConnection) return
        _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
        viewModelScope.launch {
            val result = repository.testServerConnection(config)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestResult = result
                )
            }
        }
    }

    fun stopAllAudio() {
        activeGeminiJob?.cancel()
        activeGeminiJob = null
        localTts.stop()
        audioPlayer.stop()
        pendingWavMeta = null
        _uiState.update { it.copy(synthesisPhase = SynthesisPhase.IDLE) }
    }

    private fun refreshDiskUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            val total = repository.getTotalDiskUsageBytes()
            _uiState.update { it.copy(diskUsageBytes = total) }
        }
    }

    private fun mirrorClipToCloud(clip: TtsClipEntity) {
        val cloud = cloudRepository ?: return
        viewModelScope.launch {
            cloud.saveClipMetadata(
                text = clip.text,
                engineType = clip.engineType,
                voiceLabel = clip.voiceLabel,
                fileName = clip.fileName,
                mimeType = clip.mimeType,
                fileSizeBytes = clip.fileSizeBytes,
                speechRate = clip.speechRate,
                pitch = clip.pitch
            )
        }
    }

    private fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
        localTts.shutdown()
    }

    companion object {
        const val MAX_SPEAKERS = 6

        fun defaultSpeakers(firstVoiceId: String = "Kore"): List<SpeakerConfig> {
            val secondVoiceId = if (firstVoiceId.equals("Puck", ignoreCase = true)) "Kore" else "Puck"
            return listOf(
                SpeakerConfig(id = "spk_1", name = "Speaker 1", voiceId = firstVoiceId.ifBlank { "Kore" }),
                SpeakerConfig(id = "spk_2", name = "Speaker 2", voiceId = secondVoiceId)
            )
        }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024f * 1024f))
                bytes >= 1024 -> String.format("%.1f KB", bytes / 1024f)
                else -> "$bytes B"
            }
        }

        fun factory(
            application: Application,
            cloudRepository: CloudRepository?,
            displayName: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return VoiceStudioViewModel(application, cloudRepository, displayName) as T
            }
        }
    }
}

private fun defaultSpeakers(firstVoiceId: String = "Kore"): List<SpeakerConfig> =
    VoiceStudioViewModel.defaultSpeakers(firstVoiceId)
