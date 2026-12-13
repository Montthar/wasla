package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VoiceNotePayload(
  val base64: String,
  val durationMs: Long,
  val sizeBytes: Long,
)

data class VoiceRecordingState(
  val isRecording: Boolean = false,
  val elapsedMs: Long = 0L,
  val amplitudeLevel: Float = 0f,
)

data class VoicePlaybackState(
  val activeMessageId: String? = null,
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
)

class VoiceNoteManager(private val context: Context) {
  companion object {
    const val MAX_DURATION_MS = 90_000L
    const val MAX_VOICE_BYTES = 450_000L
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _recordingState = MutableStateFlow(VoiceRecordingState())
  val recordingState: StateFlow<VoiceRecordingState> = _recordingState.asStateFlow()

  private val _playbackState = MutableStateFlow(VoicePlaybackState())
  val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

  private var recorder: MediaRecorder? = null
  private var recordingFile: File? = null
  private var recordingStartMs: Long = 0L
  private var recordingTimerJob: Job? = null

  private var player: MediaPlayer? = null
  private var playbackFile: File? = null
  private var playbackProgressJob: Job? = null

  fun startRecording(onMaxDurationReached: (() -> Unit)? = null): Boolean {
    if (_recordingState.value.isRecording) return false
    stopPlayback()
    return try {
      val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
      val outFile = File(dir, "rec_${UUID.randomUUID()}.m4a")
      val rec =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          MediaRecorder(context)
        } else {
          @Suppress("DEPRECATION")
          MediaRecorder()
        }
      rec.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioEncodingBitRate(32_000)
        setAudioSamplingRate(16_000)
        setMaxDuration(MAX_DURATION_MS.toInt())
        setOutputFile(outFile.absolutePath)
        prepare()
        start()
      }
      recorder = rec
      recordingFile = outFile
      recordingStartMs = System.currentTimeMillis()
      _recordingState.value = VoiceRecordingState(isRecording = true, elapsedMs = 0L, amplitudeLevel = 0f)

      recordingTimerJob?.cancel()
      recordingTimerJob =
        scope.launch {
          while (_recordingState.value.isRecording) {
            val elapsed = System.currentTimeMillis() - recordingStartMs
            val amp =
              try {
                ((recorder?.maxAmplitude ?: 0) / 32767f).coerceIn(0f, 1f)
              } catch (_: Exception) {
                0f
              }
            _recordingState.value =
              VoiceRecordingState(isRecording = true, elapsedMs = elapsed, amplitudeLevel = amp)
            if (elapsed >= MAX_DURATION_MS) {
              onMaxDurationReached?.invoke()
              break
            }
            delay(100)
          }
        }
      true
    } catch (_: Exception) {
      cleanupRecorder(deleteFile = true)
      false
    }
  }

  suspend fun stopAndEncode(): VoiceNotePayload? {
    val elapsed = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(500L)
    val file = recordingFile
    recordingTimerJob?.cancel()
    recordingTimerJob = null
    _recordingState.value = VoiceRecordingState()

    try {
      recorder?.apply {
        stop()
        reset()
        release()
      }
    } catch (_: Exception) {
      cleanupRecorder(deleteFile = true)
      return null
    } finally {
      recorder = null
      recordingFile = null
    }

    if (file == null || !file.exists() || file.length() <= 0L) {
      file?.delete()
      return null
    }

    return withContext(Dispatchers.IO) {
      try {
        val bytes = file.readBytes()
        file.delete()
        if (bytes.isEmpty() || bytes.size > MAX_VOICE_BYTES) {
          null
        } else {
          VoiceNotePayload(
            base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
            durationMs = elapsed,
            sizeBytes = bytes.size.toLong(),
          )
        }
      } catch (_: Exception) {
        file.delete()
        null
      }
    }
  }

  fun cancelRecording() {
    cleanupRecorder(deleteFile = true)
  }

  private fun cleanupRecorder(deleteFile: Boolean) {
    recordingTimerJob?.cancel()
    recordingTimerJob = null
    try {
      recorder?.apply {
        try {
          stop()
        } catch (_: Exception) {}
        reset()
        release()
      }
    } catch (_: Exception) {}
    recorder = null
    if (deleteFile) {
      recordingFile?.delete()
    }
    recordingFile = null
    _recordingState.value = VoiceRecordingState()
  }

  fun togglePlayPause(messageId: String, base64: String, fallbackDurationMs: Long) {
    val current = _playbackState.value
    if (current.activeMessageId == messageId && player != null) {
      if (current.isPlaying) {
        try {
          player?.pause()
        } catch (_: Exception) {}
        playbackProgressJob?.cancel()
        _playbackState.value = current.copy(isPlaying = false)
      } else {
        try {
          player?.start()
          _playbackState.value = current.copy(isPlaying = true)
          startPlaybackTicker(messageId)
        } catch (_: Exception) {
          stopPlayback()
        }
      }
      return
    }

    stopPlayback()
    scope.launch {
      val audioFile =
        withContext(Dispatchers.IO) {
          try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null
            val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
            val temp = File(dir, "play_${messageId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.m4a")
            temp.writeBytes(bytes)
            temp
          } catch (_: Exception) {
            null
          }
        } ?: return@launch

      try {
        val mp = MediaPlayer()
        mp.setDataSource(audioFile.absolutePath)
        mp.prepare()
        val totalMs = mp.duration.toLong().takeIf { it > 0L } ?: fallbackDurationMs
        mp.setOnCompletionListener {
          playbackProgressJob?.cancel()
          _playbackState.value = VoicePlaybackState()
        }
        mp.start()
        player = mp
        playbackFile = audioFile
        _playbackState.value =
          VoicePlaybackState(
            activeMessageId = messageId,
            isPlaying = true,
            positionMs = 0L,
            durationMs = totalMs,
          )
        startPlaybackTicker(messageId)
      } catch (_: Exception) {
        audioFile.delete()
        stopPlayback()
      }
    }
  }

  private fun startPlaybackTicker(messageId: String) {
    playbackProgressJob?.cancel()
    playbackProgressJob =
      scope.launch {
        while (_playbackState.value.activeMessageId == messageId && _playbackState.value.isPlaying) {
          val pos =
            try {
              player?.currentPosition?.toLong() ?: 0L
            } catch (_: Exception) {
              0L
            }
          _playbackState.value = _playbackState.value.copy(positionMs = pos)
          delay(120)
        }
      }
  }

  fun stopPlayback() {
    playbackProgressJob?.cancel()
    playbackProgressJob = null
    try {
      player?.apply {
        if (isPlaying) stop()
        reset()
        release()
      }
    } catch (_: Exception) {}
    player = null
    playbackFile?.delete()
    playbackFile = null
    _playbackState.value = VoicePlaybackState()
  }

  fun release() {
    cleanupRecorder(deleteFile = true)
    stopPlayback()
    scope.cancel()
  }
}

fun formatDurationMs(ms: Long): String {
  val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
  val mins = totalSeconds / 60L
  val secs = totalSeconds % 60L
  return "%d:%02d".format(mins, secs)
}
