package com.example.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class RecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L
)

class VoiceSampleRecorder(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var timerJob: Job? = null
    private var startedAtMs: Long = 0L

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    val samplesDir: File
        get() = File(appContext.filesDir, "voice_samples").apply {
            if (!exists()) mkdirs()
        }

    fun startRecording(onError: (String) -> Unit): Boolean {
        stopRecording()
        val outFile = File(samplesDir, "sample_${System.currentTimeMillis()}.m4a")
        return try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(24000)
                setAudioEncodingBitRate(96000)
                setAudioChannels(1)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            currentFile = outFile
            startedAtMs = System.currentTimeMillis()
            _state.value = RecordingState(isRecording = true, elapsedMs = 0L)
            timerJob = scope.launch {
                while (isActive && _state.value.isRecording) {
                    _state.value = _state.value.copy(
                        elapsedMs = System.currentTimeMillis() - startedAtMs
                    )
                    delay(150)
                }
            }
            true
        } catch (e: Exception) {
            outFile.delete()
            releaseRecorder()
            onError("Gagal mulai merekam: ${e.localizedMessage ?: "izin mikrofon dibutuhkan"}")
            false
        }
    }

    fun stopRecording(): File? {
        timerJob?.cancel()
        timerJob = null
        val file = currentFile
        currentFile = null
        val wasRecording = _state.value.isRecording
        _state.value = RecordingState()

        val activeRecorder = recorder
        recorder = null
        if (activeRecorder != null) {
            runCatching { activeRecorder.stop() }
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
        }

        return if (wasRecording && file != null && file.exists() && file.length() > 0L) {
            file
        } else {
            file?.delete()
            null
        }
    }

    private fun releaseRecorder() {
        timerJob?.cancel()
        timerJob = null
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        _state.value = RecordingState()
    }
}
