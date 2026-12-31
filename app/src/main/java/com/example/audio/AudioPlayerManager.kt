package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val activeFilePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

class AudioPlayerManager(private val scope: CoroutineScope) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    fun togglePlay(file: File, onError: (String) -> Unit = {}) {
        val path = file.absolutePath
        val current = _playbackState.value

        if (current.activeFilePath == path && current.isPlaying) {
            pause()
            return
        }

        if (current.activeFilePath == path && mediaPlayer != null) {
            runCatching {
                mediaPlayer?.start()
                _playbackState.value = current.copy(isPlaying = true)
                startProgressLoop()
            }.onFailure {
                onError("Gagal melanjutkan pemutaran.")
            }
            return
        }

        playFile(file, onError)
    }

    fun playFile(file: File, onError: (String) -> Unit = {}) {
        if (!file.exists() || file.length() == 0L) {
            onError("File audio tidak ditemukan.")
            return
        }
        stop()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    onError("Format audio tidak dapat diputar.")
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playbackState.value = PlaybackState(
                activeFilePath = file.absolutePath,
                isPlaying = true,
                positionMs = 0,
                durationMs = player.duration.coerceAtLeast(0)
            )
            startProgressLoop()
        } catch (e: Exception) {
            onError("Gagal memutar audio: ${e.localizedMessage ?: "error"}")
            stop()
        }
    }

    fun pause() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
        progressJob?.cancel()
        _playbackState.value = _playbackState.value.copy(isPlaying = false)
    }

    fun seekTo(fraction: Float) {
        val player = mediaPlayer ?: return
        val duration = player.duration
        if (duration > 0) {
            val target = (fraction.coerceIn(0f, 1f) * duration).toInt()
            runCatching { player.seekTo(target) }
            _playbackState.value = _playbackState.value.copy(positionMs = target)
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val isPlaying = runCatching { player.isPlaying }.getOrDefault(false)
                if (!isPlaying) break
                val pos = runCatching { player.currentPosition }.getOrDefault(0)
                val dur = runCatching { player.duration }.getOrDefault(0)
                _playbackState.value = _playbackState.value.copy(
                    isPlaying = true,
                    positionMs = pos,
                    durationMs = dur.coerceAtLeast(0)
                )
                delay(120)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _playbackState.value = PlaybackState()
    }
}
