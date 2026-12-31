package com.example.ui

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlayerManager
import com.example.audio.LocalTtsInitState
import com.example.audio.LocalTtsManager
import com.example.audio.LocalVoiceOption
import com.example.audio.PlaybackState
import com.example.data.ConnectionTestResult
import com.example.data.RemoteTtsResult
import com.example.data.ServerConfig
import com.example.data.ServerConfigStore
import com.example.data.ServerVoicesResult
import com.example.data.TtsClipEntity
import com.example.data.TtsRepository
import com.example.data.VoiceStudioDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class TtsEngineMode {
    LOCAL,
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
    val engineMode: TtsEngineMode = TtsEngineMode.LOCAL,
    val scriptText: String = "",
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val selectedVoice: LocalVoiceOption? = null,
    val synthesisPhase: SynthesisPhase = SynthesisPhase.IDLE,
    val serverConfig: ServerConfig = ServerConfig(),
    val isTestingConnection: Boolean = false,
    val connectionTestResult: ConnectionTestResult? = null,
    val isFetchingServerVoices: Boolean = false,
    val diskUsageBytes: Long = 0L,
    val showVoicePicker: Boolean = false,
    val showServerVoicePicker: Boolean = false
)

class VoiceStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val database = VoiceStudioDatabase.getInstance(application)
    private val repository = TtsRepository(application, database.ttsClipDao())
    private val serverConfigStore = ServerConfigStore(application)
    private val audioPlayer = AudioPlayerManager(viewModelScope)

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
            scriptText = "Halo! Ini adalah uji suara Bahasa Indonesia di VoiceStudio Lite untuk perangkat ARMv7.",
            serverConfig = serverConfigStore.load()
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val ttsInitState: StateFlow<LocalTtsInitState> = localTts.initState
    val availableVoices: StateFlow<List<LocalVoiceOption>> = localTts.availableVoices
    val playbackState: StateFlow<PlaybackState> = audioPlayer.playbackState

    val clips: StateFlow<List<TtsClipEntity>> = repository.allClips
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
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

    fun resetAudioParameters() {
        _uiState.update { it.copy(speechRate = 1.0f, pitch = 1.0f) }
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
            TtsEngineMode.LOCAL -> speakLocally(text, state)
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
            TtsEngineMode.LOCAL -> saveLocalWav(text, state)
            TtsEngineMode.SERVER -> synthesizeViaServer(text, state, autoPlay = false)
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
            pitch = state.pitch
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
            repository.insertClip(
                TtsClipEntity(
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
            )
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

    private fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
        localTts.shutdown()
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024f * 1024f))
                bytes >= 1024 -> String.format("%.1f KB", bytes / 1024f)
                else -> "$bytes B"
            }
        }
    }
}
