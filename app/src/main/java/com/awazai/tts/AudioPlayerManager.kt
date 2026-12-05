package com.awazai.tts

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PlaybackState(
    val currentFile: File? = null,
    val title: String = "",
    val subtitle: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

class AudioPlayerManager(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state

    fun playFile(file: File, title: String, subtitle: String) {
        stop()
        if (!file.exists()) return
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    _state.value = _state.value.copy(isPlaying = false, positionMs = duration)
                }
                start()
            }
            mediaPlayer = mp
            _state.value = PlaybackState(
                currentFile = file,
                title = title,
                subtitle = subtitle,
                isPlaying = true,
                positionMs = 0,
                durationMs = mp.duration.coerceAtLeast(1)
            )
        } catch (_: Exception) {
            _state.value = _state.value.copy(isPlaying = false)
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
                _state.value = _state.value.copy(isPlaying = false)
            } else {
                if (mp.currentPosition >= mp.duration - 100) {
                    mp.seekTo(0)
                }
                mp.start()
                _state.value = _state.value.copy(isPlaying = true)
            }
        } catch (_: Exception) {
        }
    }

    fun seekTo(ms: Int) {
        try {
            mediaPlayer?.seekTo(ms)
            _state.value = _state.value.copy(positionMs = ms)
        } catch (_: Exception) {
        }
    }

    fun refreshProgress() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                _state.value = _state.value.copy(
                    positionMs = mp.currentPosition,
                    durationMs = mp.duration.coerceAtLeast(1)
                )
            }
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _state.value = _state.value.copy(isPlaying = false, positionMs = 0)
    }

    fun saveToDeviceMusic(sourceFile: File, displayName: String): String {
        val ext = sourceFile.extension.ifBlank { "mp3" }
        val mime = if (ext.equals("wav", true)) "audio/wav" else "audio/mpeg"
        val cleanName = displayName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(36)
        val fileName = "AwazAI_${cleanName}_${System.currentTimeMillis() % 10000}.$ext"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AwazAI")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Storage mein save nahi ho paya.")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { it.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Music/AwazAI/$fileName"
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "AwazAI"
            ).apply { mkdirs() }
            val dest = File(dir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            dest.absolutePath
        }
    }

    fun shareAudio(sourceFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            sourceFile
        )
        val mime = if (sourceFile.extension.equals("wav", true)) "audio/wav" else "audio/mpeg"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "AwazAI Audio Share Karein").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
