package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlaybackState(
    val activeFilePath: String? = null,
    val activeTitle: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val error: String? = null
)

class AudioPlaybackManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlay(filePath: String, title: String) {
        val current = _state.value
        if (current.activeFilePath == filePath && mediaPlayer != null) {
            val player = mediaPlayer!!
            if (player.isPlaying) {
                player.pause()
                _state.value = current.copy(isPlaying = false)
            } else {
                player.start()
                _state.value = current.copy(isPlaying = true)
                startProgressUpdates()
            }
            return
        }

        stop()
        val file = File(filePath)
        if (!file.exists()) {
            _state.value = AudioPlaybackState(error = "Audio file not found on device.")
            return
        }

        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        positionMs = 0
                    )
                }
                start()
            }
            mediaPlayer = player
            _state.value = AudioPlaybackState(
                activeFilePath = filePath,
                activeTitle = title,
                isPlaying = true,
                positionMs = 0,
                durationMs = player.duration.coerceAtLeast(0)
            )
            startProgressUpdates()
        }.onFailure { err ->
            _state.value = AudioPlaybackState(
                error = "Unable to play audio: ${err.message ?: "Playback error"}"
            )
        }
    }

    fun seekTo(positionMs: Int) {
        runCatching {
            mediaPlayer?.seekTo(positionMs)
            _state.value = _state.value.copy(positionMs = positionMs)
        }
    }

    fun stop() {
        progressJob?.cancel()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _state.value = AudioPlaybackState()
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (mediaPlayer?.isPlaying == true) {
                val player = mediaPlayer ?: break
                _state.value = _state.value.copy(
                    positionMs = runCatching { player.currentPosition }.getOrDefault(0),
                    durationMs = runCatching { player.duration.coerceAtLeast(0) }.getOrDefault(0)
                )
                delay(400L)
            }
        }
    }
}
