package com.awazai.tts

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AudioStitcher {

    private const val TARGET_SAMPLE_RATE = 24000
    private const val CHANNELS = 1
    private const val BITS_PER_SAMPLE = 16

    /**
     * Decodes a list of audio files (MP3, WAV, M4A, FLAC, etc.) into raw 16-bit mono PCM
     * resampled to 24000 Hz, inserts a natural pause between parts, and writes a single
     * clean standard WAV file with an accurate RIFF header so full long scripts play
     * completely without stopping early.
     */
    fun stitchAudioFiles(
        chunkFiles: List<File>,
        outputWavFile: File,
        pauseMsBetweenChunks: Int = 180
    ): File {
        val validFiles = chunkFiles.filter { it.exists() && it.length() > 64 }
        if (validFiles.isEmpty()) {
            throw IllegalStateException("Koi valid audio part generate nahi hua.")
        }

        outputWavFile.parentFile?.mkdirs()

        val silenceBytes = ByteArray((TARGET_SAMPLE_RATE * 2 * pauseMsBetweenChunks) / 1000)
        var totalPcmBytes = 0L

        FileOutputStream(outputWavFile).use { fos ->
            fos.write(ByteArray(44)) // Placeholder WAV header

            validFiles.forEachIndexed { index, file ->
                val pcm = decodeTo24kMonoPcm(file)
                if (pcm.isNotEmpty()) {
                    fos.write(pcm)
                    totalPcmBytes += pcm.size
                    if (index < validFiles.lastIndex && silenceBytes.isNotEmpty()) {
                        fos.write(silenceBytes)
                        totalPcmBytes += silenceBytes.size
                    }
                }
            }
        }

        if (totalPcmBytes < 200L) {
            // Fallback: if decoding failed on a single file, copy original directly
            if (validFiles.size == 1) {
                validFiles.first().copyTo(outputWavFile, overwrite = true)
                return outputWavFile
            }
            throw IllegalStateException("Audio decode aur merge nahi ho paya.")
        }

        writeWavHeader(outputWavFile, totalPcmBytes, TARGET_SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE)
        return outputWavFile
    }

    private fun decodeTo24kMonoPcm(file: File): ByteArray {
        // Fast path for standard 16-bit PCM WAV files
        try {
            val wavData = tryReadStandardWav(file)
            if (wavData != null) {
                return convertTo24kMono(wavData.pcm16, wavData.sampleRate, wavData.channels)
            }
        } catch (_: Exception) {
        }

        // General Android MediaExtractor + MediaCodec decoder (MP3, WAV, M4A, OGG, FLAC)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                return ByteArray(0)
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return ByteArray(0)
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                TARGET_SAMPLE_RATE
            }
            var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val decodedOut = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var emptyLoops = 0

            while (!sawOutputEos && emptyLoops < 80) {
                if (!sawInputEos) {
                    val inIndex = codec.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(
                                    inIndex, 0, sampleSize, extractor.sampleTime, 0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIndex >= 0 -> {
                        emptyLoops = 0
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.get(chunk)
                            decodedOut.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    else -> {
                        if (sawInputEos) emptyLoops++
                    }
                }
            }

            val rawBytes = decodedOut.toByteArray()
            if (rawBytes.size < 4) return ByteArray(0)
            val shorts = bytesToShortArray(rawBytes)
            return convertTo24kMono(shorts, sampleRate, channelCount)
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private data class ParsedWav(
        val pcm16: ShortArray,
        val sampleRate: Int,
        val channels: Int
    )

    private fun tryReadStandardWav(file: File): ParsedWav? {
        val bytes = file.readBytes()
        if (bytes.size < 44) return null
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) return null
        if (bytes[8] != 'W'.code.toByte() || bytes[9] != 'A'.code.toByte() ||
            bytes[10] != 'V'.code.toByte() || bytes[11] != 'E'.code.toByte()
        ) return null

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var audioFormat = 1
        var channels = 1
        var sampleRate = TARGET_SAMPLE_RATE
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4)
            val contentStart = pos + 8
            if (contentStart + chunkSize > bytes.size) {
                if (id == "data") {
                    dataOffset = contentStart
                    dataSize = bytes.size - contentStart
                }
                break
            }
            if (id == "fmt " && chunkSize >= 16) {
                audioFormat = bb.getShort(contentStart).toInt() and 0xFFFF
                channels = bb.getShort(contentStart + 2).toInt() and 0xFFFF
                sampleRate = bb.getInt(contentStart + 4)
                bitsPerSample = bb.getShort(contentStart + 14).toInt() and 0xFFFF
            } else if (id == "data") {
                dataOffset = contentStart
                dataSize = chunkSize
                break
            }
            pos = contentStart + chunkSize + (chunkSize and 1)
        }

        if (audioFormat != 1 || bitsPerSample != 16 || dataOffset < 0 || dataSize < 4) {
            return null
        }

        val sampleCount = dataSize / 2
        val shorts = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            val idx = dataOffset + i * 2
            shorts[i] = ((bytes[idx].toInt() and 0xFF) or (bytes[idx + 1].toInt() shl 8)).toShort()
        }
        return ParsedWav(shorts, sampleRate.coerceAtLeast(8000), channels.coerceIn(1, 2))
    }

    private fun bytesToShortArray(bytes: ByteArray): ShortArray {
        val count = bytes.size / 2
        val shorts = ShortArray(count)
        for (i in 0 until count) {
            val idx = i * 2
            shorts[i] = ((bytes[idx].toInt() and 0xFF) or (bytes[idx + 1].toInt() shl 8)).toShort()
        }
        return shorts
    }

    private fun convertTo24kMono(input: ShortArray, inRate: Int, inChannels: Int): ByteArray {
        if (input.isEmpty()) return ByteArray(0)
        val safeChannels = inChannels.coerceAtLeast(1)
        val mono: ShortArray = if (safeChannels == 1) {
            input
        } else {
            val frameCount = input.size / safeChannels
            ShortArray(frameCount) { f ->
                var sum = 0
                val base = f * safeChannels
                for (c in 0 until safeChannels) {
                    sum += input[base + c].toInt()
                }
                (sum / safeChannels).toShort()
            }
        }

        val resampled: ShortArray = if (inRate == TARGET_SAMPLE_RATE || inRate <= 0) {
            mono
        } else {
            val ratio = inRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
            val outLen = ((mono.size / ratio).toInt()).coerceAtLeast(1)
            ShortArray(outLen) { i ->
                val srcPos = i * ratio
                val idx0 = srcPos.toInt().coerceIn(0, mono.lastIndex)
                val idx1 = (idx0 + 1).coerceIn(0, mono.lastIndex)
                val frac = srcPos - idx0
                val sample = mono[idx0] * (1.0 - frac) + mono[idx1] * frac
                sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }

        val outBytes = ByteArray(resampled.size * 2)
        for (i in resampled.indices) {
            val v = resampled[i].toInt()
            outBytes[i * 2] = (v and 0xFF).toByte()
            outBytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return outBytes
    }

    private fun writeWavHeader(
        file: File,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val totalDataLen = totalAudioLen + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * bitsPerSample / 8).toByte(); header[33] = 0
        header[34] = bitsPerSample.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xff).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xff).toByte()

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }
}
