package com.awazai.tts

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

class WavAudioRecorder(private val tempDir: File) {

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
    }

    private val isRecording = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private var rawPcmFile: File? = null

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (isRecording.get()) return

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuf, 4096)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("Microphone initialize nahi ho paya.")
        }

        val pcmFile = File(tempDir, "rec_${System.currentTimeMillis()}.pcm")
        rawPcmFile = pcmFile
        audioRecord = recorder
        isRecording.set(true)
        recorder.startRecording()

        recordThread = Thread {
            val buffer = ByteArray(bufferSize)
            FileOutputStream(pcmFile).use { fos ->
                while (isRecording.get()) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        fos.write(buffer, 0, read)
                    }
                }
            }
        }.apply { start() }
    }

    fun stopAndSaveWav(outputFile: File): File {
        isRecording.set(false)
        try {
            recordThread?.join(1500)
        } catch (_: InterruptedException) {
        }

        audioRecord?.let {
            try {
                if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    it.stop()
                }
            } catch (_: Exception) {
            }
            it.release()
        }
        audioRecord = null
        recordThread = null

        val pcm = rawPcmFile ?: throw IllegalStateException("Recording data nahi mila.")
        rawPcmFile = null

        if (!pcm.exists() || pcm.length() < 3200) {
            pcm.delete()
            throw IllegalStateException("Recording bahut chhoti hai — kam se kam 5 second bolo.")
        }

        writeWavFile(pcm, outputFile)
        pcm.delete()
        return outputFile
    }

    fun cancel() {
        isRecording.set(false)
        audioRecord?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        audioRecord = null
        rawPcmFile?.delete()
        rawPcmFile = null
    }

    private fun writeWavFile(pcmFile: File, wavFile: File) {
        val pcmLen = pcmFile.length().toInt()
        val byteRate = SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8)
        val blockAlign = (CHANNELS * (BITS_PER_SAMPLE / 8)).toShort()

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcmLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(CHANNELS.toShort())
            putInt(SAMPLE_RATE)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(BITS_PER_SAMPLE.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmLen)
        }

        FileOutputStream(wavFile).use { fos ->
            fos.write(header.array())
            FileInputStream(pcmFile).use { fis ->
                fis.copyTo(fos)
            }
        }
    }
}
