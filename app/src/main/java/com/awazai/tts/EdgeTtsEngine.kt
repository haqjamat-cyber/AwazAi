package com.awazai.tts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class EdgeTtsEngine {

    companion object {
        private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
        private const val CHROMIUM_MAJOR_VERSION = "143"
        private const val SEC_MS_GEC_VERSION = "1-$CHROMIUM_FULL_VERSION"
        private const val WIN_EPOCH = 11644473600L
        private const val MAX_CHUNK_CHARS = 650

        @Volatile
        private var clockSkewSeconds: Long = 0L
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun synthesizeUnlimited(
        text: String,
        voice: NeuralVoice,
        ratePercent: Int = 0,
        pitchHz: Int = 0,
        outputFile: File,
        onProgress: (String) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val cleaned = sanitizeText(text)
        if (cleaned.isBlank()) {
            throw IllegalArgumentException("Kripya kuch text likhein.")
        }

        val chunks = splitIntoChunks(cleaned, MAX_CHUNK_CHARS)
        val combinedAudio = ByteArrayOutputStream()

        chunks.forEachIndexed { index, chunk ->
            val chunkLabel = if (chunks.size > 1) " (${index + 1}/${chunks.size})" else ""
            onProgress("Neural voice generate ho rahi hai$chunkLabel...")
            val chunkBytes = synthesizeChunkWithRetry(
                text = chunk,
                voice = voice,
                ratePercent = ratePercent,
                pitchHz = pitchHz,
                maxRetries = 3,
                onRetry = { attempt ->
                    onProgress("Network retry $attempt/3$chunkLabel...")
                }
            )
            combinedAudio.write(chunkBytes)
        }

        val finalBytes = combinedAudio.toByteArray()
        if (finalBytes.isEmpty()) {
            throw IllegalStateException("Audio data khaali aaya. Kripya dobara try karein ya voice badlein.")
        }

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { it.write(finalBytes) }
        outputFile
    }

    private suspend fun synthesizeChunkWithRetry(
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        maxRetries: Int,
        onRetry: (Int) -> Unit
    ): ByteArray {
        var lastError: Throwable? = null
        for (attempt in 1..maxRetries) {
            try {
                return synthesizeSingleChunk(text, voice, ratePercent, pitchHz)
            } catch (e: Throwable) {
                lastError = e
                if (attempt < maxRetries) {
                    onRetry(attempt)
                    delay(700L * attempt)
                }
            }
        }
        throw IllegalStateException(
            lastError?.message ?: "Audio generate nahi ho paya. Internet check karke dobara try karein.",
            lastError
        )
    }

    private suspend fun synthesizeSingleChunk(
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int
    ): ByteArray = suspendCancellableCoroutine { cont ->
        val connectionId = UUID.randomUUID().toString().replace("-", "")
        val requestId = UUID.randomUUID().toString().replace("-", "")
        val secMsGec = generateSecMsGec()
        val muid = UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US)

        val wsUrl = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=$secMsGec" +
            "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION" +
            "&ConnectionId=$connectionId"

        val request = Request.Builder()
            .url(wsUrl)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/$CHROMIUM_MAJOR_VERSION.0.0.0 Safari/537.36 " +
                    "Edg/$CHROMIUM_MAJOR_VERSION.0.0.0"
            )
            .header("Accept-Encoding", "gzip, deflate, br")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "muid=$muid;")
            .build()

        val audioBuffer = ByteArrayOutputStream()
        val rateStr = if (ratePercent >= 0) "+${ratePercent}%" else "${ratePercent}%"
        val pitchStr = if (pitchHz >= 0) "+${pitchHz}Hz" else "${pitchHz}Hz"
        val escapedText = escapeXml(text)
        val timestamp = currentRfcTimestamp()

        val configMessage = "X-Timestamp:$timestamp\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}"""

        val ssmlMessage = "X-RequestId:$requestId\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:${timestamp}Z\r\n" +
            "Path:ssml\r\n\r\n" +
            "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='${voice.locale}'>" +
            "<voice name='${voice.shortName}'>" +
            "<prosody pitch='$pitchStr' rate='$rateStr' volume='+0%'>$escapedText</prosody>" +
            "</voice></speak>"

        var finished = false
        val ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(configMessage)
                webSocket.send(ssmlMessage)
            }

            override fun onMessage(webSocket: WebSocket, textMsg: String) {
                if (textMsg.contains("Path:turn.end")) {
                    if (!finished) {
                        finished = true
                        webSocket.close(1000, "Done")
                        val bytes = audioBuffer.toByteArray()
                        if (cont.isActive) {
                            if (bytes.isNotEmpty()) {
                                cont.resume(bytes)
                            } else {
                                cont.resumeWithException(
                                    IllegalStateException("Is text ke liye voice output khali aaya. Language ya voice check karein.")
                                )
                            }
                        }
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val raw = bytes.toByteArray()
                if (raw.size < 2) return
                val headerLen = ((raw[0].toInt() and 0xFF) shl 8) or (raw[1].toInt() and 0xFF)
                val audioOffset = 2 + headerLen
                if (audioOffset < raw.size) {
                    val headerText = String(raw, 2, headerLen, Charsets.UTF_8)
                    if (headerText.contains("Path:audio")) {
                        audioBuffer.write(raw, audioOffset, raw.size - audioOffset)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (response?.code == 403) {
                    adjustClockSkewFromHeader(response.header("Date"))
                }
                if (!finished) {
                    finished = true
                    if (cont.isActive) {
                        val codeInfo = response?.code?.let { " (HTTP $it)" } ?: ""
                        cont.resumeWithException(
                            IllegalStateException("TTS server connection fail$codeInfo: ${t.message ?: "Network error"}", t)
                        )
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (!finished) {
                    finished = true
                    val bytes = audioBuffer.toByteArray()
                    if (cont.isActive) {
                        if (bytes.isNotEmpty()) {
                            cont.resume(bytes)
                        } else {
                            cont.resumeWithException(
                                IllegalStateException("Connection beech mein band ho gaya ($code). Dobara try karein.")
                            )
                        }
                    }
                }
            }
        })

        cont.invokeOnCancellation {
            ws.cancel()
        }
    }

    private fun generateSecMsGec(): String {
        var ticks = (System.currentTimeMillis() / 1000L) + clockSkewSeconds + WIN_EPOCH
        ticks -= ticks % 300L
        ticks *= 10_000_000L
        val strToHash = "$ticks$TRUSTED_CLIENT_TOKEN"
        val digest = MessageDigest.getInstance("SHA-256").digest(strToHash.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun adjustClockSkewFromHeader(dateHeader: String?) {
        if (dateHeader.isNullOrBlank()) return
        try {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("GMT")
            val serverDate = fmt.parse(dateHeader) ?: return
            val serverSeconds = serverDate.time / 1000L
            val localSeconds = System.currentTimeMillis() / 1000L
            clockSkewSeconds = serverSeconds - localSeconds
        } catch (_: Exception) {
        }
    }

    private fun currentRfcTimestamp(): String {
        val fmt = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(java.util.Date())
    }

    private fun sanitizeText(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            if (code == 0x09 || code == 0x0A || code == 0x0D || code >= 0x20) {
                sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    fun splitIntoChunks(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        val paragraphs = text.split(Regex("\\n+"))
        val current = StringBuilder()

        for (para in paragraphs) {
            val trimmed = para.trim()
            if (trimmed.isEmpty()) continue
            val sentences = trimmed.split(Regex("(?<=[।.!?؟۔;])\\s+"))
            for (sentence in sentences) {
                if (sentence.length > maxChars) {
                    if (current.isNotEmpty()) {
                        result.add(current.toString().trim())
                        current.clear()
                    }
                    val words = sentence.split(Regex("\\s+"))
                    val wordBuf = StringBuilder()
                    for (word in words) {
                        if (wordBuf.length + word.length + 1 > maxChars && wordBuf.isNotEmpty()) {
                            result.add(wordBuf.toString().trim())
                            wordBuf.clear()
                        }
                        if (wordBuf.isNotEmpty()) wordBuf.append(' ')
                        wordBuf.append(word)
                    }
                    if (wordBuf.isNotEmpty()) {
                        result.add(wordBuf.toString().trim())
                    }
                } else {
                    if (current.length + sentence.length + 1 > maxChars && current.isNotEmpty()) {
                        result.add(current.toString().trim())
                        current.clear()
                    }
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(sentence)
                }
            }
        }
        if (current.isNotEmpty()) {
            result.add(current.toString().trim())
        }
        return result.ifEmpty { listOf(text) }
    }
}
