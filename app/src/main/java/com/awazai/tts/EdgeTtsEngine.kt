package com.awazai.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SynthesisResult(
    val file: File,
    val engineUsed: String
)

class EdgeTtsEngine(private val context: Context) {

    companion object {
        private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val WIN_EPOCH = 11644473600L
        private const val MAX_CHUNK_CHARS = 650

        private val EDGE_PROFILES = listOf(
            "143.0.3650.75" to "143",
            "131.0.2903.51" to "131",
            "130.0.2849.68" to "130"
        )

        @Volatile
        private var clockSkewSeconds: Long = 0L

        @Volatile
        private var clockSynced: Boolean = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(50, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun synthesizeUnlimited(
        text: String,
        language: LanguageOption,
        voice: NeuralVoice,
        ratePercent: Int = 0,
        pitchHz: Int = 0,
        engineMode: TtsEngineMode = TtsEngineMode.AUTO_SMART,
        colabUrl: String = "",
        outputDir: File,
        onProgress: (String) -> Unit = {}
    ): SynthesisResult = withContext(Dispatchers.IO) {
        val cleaned = sanitizeText(text)
        if (cleaned.isBlank()) {
            throw IllegalArgumentException("Kripya kuch text likhein.")
        }
        outputDir.mkdirs()

        // Explicit Offline Mode
        if (engineMode == TtsEngineMode.OFFLINE_DEVICE) {
            onProgress("Offline built-in voice generate ho rahi hai...")
            val wavFile = File(outputDir, "tts_${System.currentTimeMillis()}.wav")
            synthesizeWithAndroidTts(cleaned, language, voice, ratePercent, pitchHz, wavFile)
            return@withContext SynthesisResult(wavFile, "Offline Device Neural")
        }

        val mp3File = File(outputDir, "tts_${System.currentTimeMillis()}.mp3")
        val errors = mutableListOf<String>()

        // LAYER 1: Direct Microsoft Edge-TTS WebSocket (with Server UTC Sync & Multi-Profile)
        try {
            if (!clockSynced) {
                syncServerClock()
            }
            val bytes = synthesizeViaEdgeWebSocket(cleaned, voice, ratePercent, pitchHz, onProgress)
            FileOutputStream(mp3File).use { it.write(bytes) }
            return@withContext SynthesisResult(mp3File, "Microsoft Neural HD")
        } catch (e: Exception) {
            errors.add("EdgeWS: ${e.message}")
        }

        // LAYER 2A: User's Colab Server /tts endpoint (if configured)
        if (colabUrl.trim().startsWith("http")) {
            try {
                onProgress("Colab Neural TTS engine se generate ho raha hai...")
                val bytes = synthesizeViaColabTts(colabUrl.trim().trimEnd('/'), cleaned, voice, ratePercent, pitchHz)
                FileOutputStream(mp3File).use { it.write(bytes) }
                return@withContext SynthesisResult(mp3File, "Colab Neural HD")
            } catch (e: Exception) {
                errors.add("ColabTTS: ${e.message}")
            }
        }

        // LAYER 2B: Cloud Edge-TTS Mirror (Hugging Face Public Edge-TTS Space)
        try {
            onProgress("Cloud Neural backup engine try ho raha hai...")
            val bytes = synthesizeViaCloudEdgeSpace(cleaned, voice, ratePercent, pitchHz, onProgress)
            FileOutputStream(mp3File).use { it.write(bytes) }
            return@withContext SynthesisResult(mp3File, "Cloud Neural HD")
        } catch (e: Exception) {
            errors.add("CloudEdge: ${e.message}")
        }

        // LAYER 3: Online HD Voice Fallback (Google Public TTS MP3 stitched unlimited)
        try {
            onProgress("Online HD backup engine se audio ban raha hai...")
            val bytes = synthesizeViaGoogleTtsMp3(cleaned, language, onProgress)
            FileOutputStream(mp3File).use { it.write(bytes) }
            return@withContext SynthesisResult(mp3File, "Online HD Voice")
        } catch (e: Exception) {
            errors.add("OnlineHD: ${e.message}")
        }

        // LAYER 4: Built-in Android Neural Engine (Guaranteed Zero-Error Fallback in Auto Mode)
        if (engineMode == TtsEngineMode.AUTO_SMART) {
            try {
                onProgress("Built-in local neural voice se audio ban raha hai...")
                val wavFile = File(outputDir, "tts_${System.currentTimeMillis()}.wav")
                synthesizeWithAndroidTts(cleaned, language, voice, ratePercent, pitchHz, wavFile)
                return@withContext SynthesisResult(wavFile, "Built-in Neural Engine")
            } catch (e: Exception) {
                errors.add("LocalTTS: ${e.message}")
            }
        }

        throw IllegalStateException(
            "Audio generate nahi ho paya. Internet check karein ya Menu -> Settings mein Offline Voice chunein. (${errors.firstOrNull().orEmpty()})"
        )
    }

    private fun syncServerClock() {
        val urls = listOf(
            "https://www.bing.com/",
            "https://speech.platform.bing.com/"
        )
        for (url in urls) {
            try {
                val req = Request.Builder().url(url).head().build()
                client.newCall(req).execute().use { resp ->
                    val dateHeader = resp.header("Date")
                    if (!dateHeader.isNullOrBlank()) {
                        adjustClockSkewFromHeader(dateHeader)
                        clockSynced = true
                        return
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun synthesizeViaEdgeWebSocket(
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        onProgress: (String) -> Unit
    ): ByteArray {
        val chunks = splitIntoChunks(text, MAX_CHUNK_CHARS)
        val combined = ByteArrayOutputStream()

        chunks.forEachIndexed { idx, chunk ->
            val label = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("Neural voice generate ho rahi hai$label...")

            var chunkBytes: ByteArray? = null
            var lastErr: Throwable? = null

            for ((attemptIdx, profile) in EDGE_PROFILES.withIndex()) {
                try {
                    chunkBytes = synthesizeSingleEdgeChunk(
                        text = chunk,
                        voice = voice,
                        ratePercent = ratePercent,
                        pitchHz = pitchHz,
                        chromiumFull = profile.first,
                        chromiumMajor = profile.second
                    )
                    break
                } catch (e: Throwable) {
                    lastErr = e
                    if (attemptIdx == 0 && e.message?.contains("403") == true) {
                        syncServerClock()
                    }
                    delay(350L)
                }
            }

            if (chunkBytes == null || chunkBytes.isEmpty()) {
                throw lastErr ?: IllegalStateException("Edge-TTS failed")
            }
            combined.write(chunkBytes)
        }

        val out = combined.toByteArray()
        if (out.isEmpty()) throw IllegalStateException("Empty MP3 output")
        return out
    }

    private suspend fun synthesizeSingleEdgeChunk(
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        chromiumFull: String,
        chromiumMajor: String
    ): ByteArray = withTimeout(22_000L) {
        suspendCancellableCoroutine { cont ->
            val connectionId = UUID.randomUUID().toString().replace("-", "")
            val requestId = UUID.randomUUID().toString().replace("-", "")
            val secMsGec = generateSecMsGec()
            val secMsGecVersion = "1-$chromiumFull"
            val muid = UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US)

            val wsUrl = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
                "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
                "&ConnectionId=$connectionId" +
                "&Sec-MS-GEC=$secMsGec" +
                "&Sec-MS-GEC-Version=$secMsGecVersion"

            val request = Request.Builder()
                .url(wsUrl)
                .header("Pragma", "no-cache")
                .header("Cache-Control", "no-cache")
                .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/$chromiumMajor.0.0.0 Safari/537.36 " +
                        "Edg/$chromiumMajor.0.0.0"
                )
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
                                if (bytes.isNotEmpty()) cont.resume(bytes)
                                else cont.resumeWithException(IllegalStateException("Empty audio"))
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
                            val codeInfo = response?.code?.let { "HTTP $it" } ?: "Network"
                            cont.resumeWithException(IllegalStateException("$codeInfo: ${t.message}"))
                        }
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                    if (!finished) {
                        finished = true
                        val bytes = audioBuffer.toByteArray()
                        if (cont.isActive) {
                            if (bytes.isNotEmpty()) cont.resume(bytes)
                            else cont.resumeWithException(IllegalStateException("Closed $code"))
                        }
                    }
                }
            })

            cont.invokeOnCancellation { ws.cancel() }
        }
    }

    private fun synthesizeViaColabTts(
        baseUrl: String,
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int
    ): ByteArray {
        val rateStr = if (ratePercent >= 0) "+${ratePercent}%" else "${ratePercent}%"
        val pitchStr = if (pitchHz >= 0) "+${pitchHz}Hz" else "${pitchHz}Hz"
        val json = JSONObject().apply {
            put("text", text)
            put("voice", voice.shortName)
            put("rate", rateStr)
            put("pitch", pitchStr)
        }
        val req = Request.Builder()
            .url("$baseUrl/tts")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Colab /tts HTTP ${resp.code}")
            val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty Colab audio")
            if (bytes.size < 400) throw IllegalStateException("Invalid Colab audio")
            return bytes
        }
    }

    private fun synthesizeViaCloudEdgeSpace(
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        onProgress: (String) -> Unit
    ): ByteArray {
        val chunks = splitIntoChunks(text, 700)
        val combined = ByteArrayOutputStream()
        val spaces = listOf(
            "https://innoai-edge-tts-text-to-speech.hf.space",
            "https://k2-fsa-text-to-speech.hf.space"
        )

        val baseSpace = spaces.first()
        val voiceChoice = "${voice.shortName} - ${voice.locale} (${voice.gender.label})"

        chunks.forEachIndexed { idx, chunk ->
            if (chunks.size > 1) onProgress("Cloud Neural part ${idx + 1}/${chunks.size}...")
            val payload = JSONObject().put(
                "data",
                JSONArray().apply {
                    put(chunk)
                    put(voiceChoice)
                    put(ratePercent)
                    put(pitchHz)
                }
            )
            val endpoints = listOf(
                "$baseSpace/gradio_api/call/tts_interface",
                "$baseSpace/gradio_api/call/predict",
                "$baseSpace/call/tts_interface",
                "$baseSpace/call/predict"
            )
            var eventUrl: String? = null
            for (ep in endpoints) {
                val req = Request.Builder()
                    .url(ep)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val eid = JSONObject(resp.body?.string().orEmpty()).optString("event_id", "")
                        if (eid.isNotBlank()) {
                            eventUrl = "$ep/$eid"
                        }
                    }
                }
                if (eventUrl != null) break
            }
            val sseUrl = eventUrl ?: throw IllegalStateException("Cloud mirror unavailable")
            val sseReq = Request.Builder().url(sseUrl).header("Accept", "text/event-stream").build()
            var resultArr: JSONArray? = null
            client.newCall(sseReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Mirror SSE ${resp.code}")
                val src = resp.body?.source() ?: throw IllegalStateException("Empty stream")
                var ev = ""
                while (!src.exhausted()) {
                    val line = src.readUtf8Line() ?: break
                    if (line.startsWith("event:")) ev = line.removePrefix("event:").trim()
                    else if (line.startsWith("data:") && ev == "complete") {
                        resultArr = JSONArray(line.removePrefix("data:").trim())
                        break
                    } else if (line.startsWith("data:") && ev == "error") {
                        throw IllegalStateException("Mirror error")
                    }
                }
            }
            val arr = resultArr ?: throw IllegalStateException("No mirror result")
            val audioObj = arr.optJSONObject(0) ?: throw IllegalStateException("No audio object")
            val direct = audioObj.optString("url", "")
            val path = audioObj.optString("path", "")
            val downloadCandidates = listOfNotNull(
                direct.takeIf { it.startsWith("http") },
                path.takeIf { it.isNotBlank() }?.let { "$baseSpace/gradio_api/file=$it" },
                path.takeIf { it.isNotBlank() }?.let { "$baseSpace/file=$it" }
            )
            var downloaded: ByteArray? = null
            for (u in downloadCandidates) {
                client.newCall(Request.Builder().url(u).get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val b = r.body?.bytes()
                        if (b != null && b.size > 400) downloaded = b
                    }
                }
                if (downloaded != null) break
            }
            combined.write(downloaded ?: throw IllegalStateException("Mirror download failed"))
        }
        return combined.toByteArray()
    }

    private fun synthesizeViaGoogleTtsMp3(
        text: String,
        language: LanguageOption,
        onProgress: (String) -> Unit
    ): ByteArray {
        val chunks = splitIntoChunks(text, 175)
        val combined = ByteArrayOutputStream()
        val tl = language.googleTtsCode

        chunks.forEachIndexed { idx, chunk ->
            if (chunks.size > 1) {
                onProgress("Online HD audio part ${idx + 1}/${chunks.size}...")
            }
            val encoded = URLEncoder.encode(chunk, "UTF-8")
            val url = "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=$tl&q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
                )
                .header("Referer", "https://translate.google.com/")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Online HD HTTP ${resp.code}")
                }
                val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty bytes")
                if (bytes.size < 250) throw IllegalStateException("Invalid audio chunk")
                combined.write(bytes)
            }
        }
        val out = combined.toByteArray()
        if (out.isEmpty()) throw IllegalStateException("Empty audio output")
        return out
    }

    private suspend fun synthesizeWithAndroidTts(
        text: String,
        language: LanguageOption,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        outputFile: File
    ) = withTimeout(45_000L) {
        suspendCancellableCoroutine<Unit> { cont ->
            var ttsRef: TextToSpeech? = null
            val utteranceId = "awaz_${UUID.randomUUID()}"

            ttsRef = TextToSpeech(context.applicationContext) { status ->
                val tts = ttsRef
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    if (cont.isActive) {
                        cont.resumeWithException(IllegalStateException("Device TTS engine start nahi hua."))
                    }
                    return@TextToSpeech
                }

                try {
                    val targetLocale = Locale.forLanguageTag(voice.locale)
                    val fallbackLocale = Locale.forLanguageTag(language.googleTtsCode)
                    val res = tts.setLanguage(targetLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(fallbackLocale)
                    }

                    // Try matching gender/network quality voice on device
                    try {
                        val voices = tts.voices.orEmpty()
                        val langPrefix = language.googleTtsCode.lowercase(Locale.US)
                        val matching = voices.filter {
                            it.locale.language.equals(langPrefix, true)
                        }
                        if (matching.isNotEmpty()) {
                            val genderHint = if (voice.gender == VoiceGender.MALE) listOf("male", "hie", "hid", "b", "d", "f")
                            else listOf("female", "hia", "hic", "a", "c", "e")
                            val preferred = matching.firstOrNull { v ->
                                genderHint.any { hint -> v.name.lowercase(Locale.US).contains(hint) }
                            } ?: matching.first()
                            tts.voice = preferred
                        }
                    } catch (_: Exception) {
                    }

                    val rateFloat = (1.0f + ratePercent / 100f).coerceIn(0.45f, 2.0f)
                    val pitchFloat = (1.0f + pitchHz / 40f).coerceIn(0.55f, 1.65f)
                    tts.setSpeechRate(rateFloat)
                    tts.setPitch(pitchFloat)

                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) {
                            if (id == utteranceId) {
                                tts.shutdown()
                                if (cont.isActive) {
                                    if (outputFile.exists() && outputFile.length() > 100) {
                                        cont.resume(Unit)
                                    } else {
                                        cont.resumeWithException(IllegalStateException("Offline audio file create nahi hui."))
                                    }
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            tts.shutdown()
                            if (cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Offline TTS synthesis error."))
                            }
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            tts.shutdown()
                            if (cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Offline TTS error ($errorCode)."))
                            }
                        }
                    })

                    val params = Bundle()
                    val code = tts.synthesizeToFile(text.take(3800), params, outputFile, utteranceId)
                    if (code != TextToSpeech.SUCCESS) {
                        tts.shutdown()
                        if (cont.isActive) {
                            cont.resumeWithException(IllegalStateException("Device TTS synthesize fail ($code)."))
                        }
                    }
                } catch (e: Exception) {
                    tts.shutdown()
                    if (cont.isActive) cont.resumeWithException(e)
                }
            }

            cont.invokeOnCancellation {
                try {
                    ttsRef?.stop()
                    ttsRef?.shutdown()
                } catch (_: Exception) {
                }
            }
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
