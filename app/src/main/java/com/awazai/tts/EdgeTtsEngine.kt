package com.awazai.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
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
    val engineUsed: String,
    val partsCount: Int = 1
)

class EdgeTtsEngine(private val context: Context) {

    companion object {
        private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val WIN_EPOCH = 11644473600L
        private const val MAX_CHUNK_CHARS = 580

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
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(65, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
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
        apiCreds: ApiCredentials = ApiCredentials(),
        colabUrl: String = "",
        outputDir: File,
        onProgress: (String) -> Unit = {}
    ): SynthesisResult = withContext(Dispatchers.IO) {
        val cleaned = sanitizeText(text)
        if (cleaned.isBlank()) {
            throw IllegalArgumentException("Kripya kuch text likhein.")
        }
        outputDir.mkdirs()

        val tempDir = File(context.cacheDir, "tts_chunks_${System.currentTimeMillis()}").apply { mkdirs() }
        val finalWav = File(outputDir, "awaz_${System.currentTimeMillis()}.wav")

        try {
            // Explicit API Modes
            when (engineMode) {
                TtsEngineMode.ELEVENLABS_API -> {
                    if (!apiCreds.hasElevenLabs) {
                        throw IllegalArgumentException("Menu -> Settings mein ElevenLabs API Key daalein.")
                    }
                    val (files, label) = synthesizeViaElevenLabs(cleaned, voice, apiCreds, tempDir, onProgress)
                    AudioStitcher.stitchAudioFiles(files, finalWav)
                    return@withContext SynthesisResult(finalWav, label, files.size)
                }

                TtsEngineMode.SARVAM_API -> {
                    if (!apiCreds.hasSarvam) {
                        throw IllegalArgumentException("Menu -> Settings mein Sarvam AI API Key daalein.")
                    }
                    val (files, label) = synthesizeViaSarvam(cleaned, language, voice, ratePercent, pitchHz, apiCreds, tempDir, onProgress)
                    AudioStitcher.stitchAudioFiles(files, finalWav)
                    return@withContext SynthesisResult(finalWav, label, files.size)
                }

                TtsEngineMode.FISH_AUDIO_API -> {
                    if (!apiCreds.hasFish) {
                        throw IllegalArgumentException("Menu -> Settings mein Fish Audio API Key daalein.")
                    }
                    val (files, label) = synthesizeViaFishAudio(cleaned, ratePercent, apiCreds, tempDir, onProgress)
                    AudioStitcher.stitchAudioFiles(files, finalWav)
                    return@withContext SynthesisResult(finalWav, label, files.size)
                }

                TtsEngineMode.OFFLINE_DEVICE -> {
                    val files = synthesizeUnlimitedAndroidTts(cleaned, language, voice, ratePercent, pitchHz, tempDir, onProgress)
                    AudioStitcher.stitchAudioFiles(files, finalWav, pauseMsBetweenChunks = 140)
                    return@withContext SynthesisResult(finalWav, "Offline Built-in Voice", files.size)
                }

                TtsEngineMode.AUTO_SMART, TtsEngineMode.ONLINE_ONLY -> {
                    // Proceed through intelligent waterfall below
                }
            }

            val errors = mutableListOf<String>()

            // PRIORITY 0 (Auto Smart): Use user's configured Human AI API keys first for realistic audio
            if (engineMode == TtsEngineMode.AUTO_SMART) {
                if (apiCreds.hasElevenLabs) {
                    try {
                        val (files, label) = synthesizeViaElevenLabs(cleaned, voice, apiCreds, tempDir, onProgress)
                        AudioStitcher.stitchAudioFiles(files, finalWav)
                        return@withContext SynthesisResult(finalWav, label, files.size)
                    } catch (e: Exception) {
                        errors.add("ElevenLabs: ${e.message}")
                    }
                }
                if (apiCreds.hasSarvam && isSarvamLanguage(language.code)) {
                    try {
                        val (files, label) = synthesizeViaSarvam(cleaned, language, voice, ratePercent, pitchHz, apiCreds, tempDir, onProgress)
                        AudioStitcher.stitchAudioFiles(files, finalWav)
                        return@withContext SynthesisResult(finalWav, label, files.size)
                    } catch (e: Exception) {
                        errors.add("SarvamAI: ${e.message}")
                    }
                }
                if (apiCreds.hasFish) {
                    try {
                        val (files, label) = synthesizeViaFishAudio(cleaned, ratePercent, apiCreds, tempDir, onProgress)
                        AudioStitcher.stitchAudioFiles(files, finalWav)
                        return@withContext SynthesisResult(finalWav, label, files.size)
                    } catch (e: Exception) {
                        errors.add("FishAudio: ${e.message}")
                    }
                }
            }

            // LAYER 1 (Free): Direct Microsoft Edge-TTS WebSocket (Each chunk saved & cleanly stitched!)
            try {
                if (!clockSynced) syncServerClock()
                val files = synthesizeViaEdgeWebSocket(cleaned, voice, ratePercent, pitchHz, tempDir, onProgress)
                AudioStitcher.stitchAudioFiles(files, finalWav)
                return@withContext SynthesisResult(finalWav, "Microsoft Neural HD", files.size)
            } catch (e: Exception) {
                errors.add("EdgeWS: ${e.message}")
            }

            // LAYER 2A (Free): User's Colab Server /tts endpoint
            if (colabUrl.trim().startsWith("http")) {
                try {
                    val files = synthesizeViaColabTts(colabUrl.trim().trimEnd('/'), cleaned, voice, ratePercent, pitchHz, tempDir, onProgress)
                    AudioStitcher.stitchAudioFiles(files, finalWav)
                    return@withContext SynthesisResult(finalWav, "Colab Neural HD", files.size)
                } catch (e: Exception) {
                    errors.add("ColabTTS: ${e.message}")
                }
            }

            // LAYER 2B (Free Realistic Open-Source): Kokoro-82M Neural Space (Hindi & English)
            if (language.code in listOf("hi", "en-in", "en-global")) {
                try {
                    val files = synthesizeViaKokoroSpace(cleaned, language, voice, ratePercent, apiCreds.hfToken, tempDir, onProgress)
                    AudioStitcher.stitchAudioFiles(files, finalWav)
                    return@withContext SynthesisResult(finalWav, "Kokoro-82M Realistic AI", files.size)
                } catch (e: Exception) {
                    errors.add("Kokoro: ${e.message}")
                }
            }

            // LAYER 2C (Free): Cloud Edge-TTS Mirror (with optional HF Token)
            try {
                val files = synthesizeViaCloudEdgeSpace(cleaned, voice, ratePercent, pitchHz, apiCreds.hfToken, tempDir, onProgress)
                AudioStitcher.stitchAudioFiles(files, finalWav)
                return@withContext SynthesisResult(finalWav, "Cloud Neural HD", files.size)
            } catch (e: Exception) {
                errors.add("CloudEdge: ${e.message}")
            }

            // LAYER 3 (Free Backup): UTF-8 Safe Google Online TTS + Full WAV Stitcher
            try {
                val files = synthesizeViaGoogleTtsChunks(cleaned, language, tempDir, onProgress)
                AudioStitcher.stitchAudioFiles(files, finalWav, pauseMsBetweenChunks = 150)
                return@withContext SynthesisResult(finalWav, "Online Backup Voice", files.size)
            } catch (e: Exception) {
                errors.add("OnlineBackup: ${e.message}")
            }

            // LAYER 4 (100% Offline): Unlimited Chunked Android Built-in Neural Engine
            if (engineMode == TtsEngineMode.AUTO_SMART) {
                try {
                    val files = synthesizeUnlimitedAndroidTts(cleaned, language, voice, ratePercent, pitchHz, tempDir, onProgress)
                    AudioStitcher.stitchAudioFiles(files, finalWav, pauseMsBetweenChunks = 140)
                    return@withContext SynthesisResult(finalWav, "Built-in Device Voice", files.size)
                } catch (e: Exception) {
                    errors.add("DeviceTTS: ${e.message}")
                }
            }

            throw IllegalStateException(
                "Audio generate nahi ho paya. Internet check karein ya Settings mein API Key / Offline Voice chunein. (${errors.firstOrNull().orEmpty()})"
            )
        } finally {
            try {
                tempDir.deleteRecursively()
            } catch (_: Exception) {
            }
        }
    }

    private fun isSarvamLanguage(code: String): Boolean {
        return code in listOf("hi", "bn", "en-in", "mr", "ta", "te", "gu")
    }

    // ==================== ELEVENLABS HUMAN AI ====================
    private fun synthesizeViaElevenLabs(
        text: String,
        voice: NeuralVoice,
        creds: ApiCredentials,
        tempDir: File,
        onProgress: (String) -> Unit
    ): Pair<List<File>, String> {
        val voiceId = creds.elevenLabsVoiceId.trim().ifBlank {
            if (voice.gender == VoiceGender.MALE) "pNInz6obpgDQGcFmaJgB" else "EXAVITQu4vr4xnSDxMaL"
        }
        val chunks = splitIntoChunks(text, 850)
        val outFiles = mutableListOf<File>()

        chunks.forEachIndexed { idx, chunk ->
            val partTag = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("ElevenLabs Human AI generate ho raha hai$partTag...")

            val payload = JSONObject().apply {
                put("text", chunk)
                put("model_id", "eleven_multilingual_v2")
                put(
                    "voice_settings",
                    JSONObject().apply {
                        put("stability", 0.48)
                        put("similarity_boost", 0.78)
                        put("style", 0.35)
                        put("use_speaker_boost", true)
                    }
                )
            }

            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
                .header("xi-api-key", creds.elevenLabsKey.trim())
                .header("Accept", "audio/mpeg")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string()?.take(180).orEmpty()
                    throw IllegalStateException("ElevenLabs HTTP ${resp.code}: $err")
                }
                val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty ElevenLabs audio")
                if (bytes.size < 400) throw IllegalStateException("Invalid ElevenLabs audio")
                val f = File(tempDir, "el_$idx.mp3")
                FileOutputStream(f).use { it.write(bytes) }
                outFiles.add(f)
            }
        }
        return outFiles to "ElevenLabs Human AI"
    }

    // ==================== SARVAM AI (INDIAN ACCENTS) ====================
    private fun synthesizeViaSarvam(
        text: String,
        language: LanguageOption,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        creds: ApiCredentials,
        tempDir: File,
        onProgress: (String) -> Unit
    ): Pair<List<File>, String> {
        val chunks = splitIntoChunks(text, 420)
        val outFiles = mutableListOf<File>()
        val pace = (1.0 + ratePercent / 100.0).coerceIn(0.5, 2.0)
        val pitch = (pitchHz / 25.0).coerceIn(-0.75, 0.75)

        val speakerV2 = if (voice.gender == VoiceGender.MALE) "abhilash" else "anushka"
        val speakerV1 = if (voice.gender == VoiceGender.MALE) "arvind" else "meera"

        chunks.forEachIndexed { idx, chunk ->
            val partTag = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("Sarvam AI Indian voice ban rahi hai$partTag...")

            var decodedBytes: ByteArray? = null
            var lastErr = ""

            for ((modelName, speaker) in listOf("bulbul:v2" to speakerV2, "bulbul:v1" to speakerV1)) {
                val payload = JSONObject().apply {
                    put("inputs", JSONArray().put(chunk))
                    put("target_language_code", language.sarvamCode)
                    put("speaker", speaker)
                    put("pitch", pitch)
                    put("pace", pace)
                    put("loudness", 1.2)
                    put("speech_sample_rate", 22050)
                    put("enable_preprocessing", true)
                    put("model", modelName)
                }

                val req = Request.Builder()
                    .url("https://api.sarvam.ai/text-to-speech")
                    .header("api-subscription-key", creds.sarvamApiKey.trim())
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val arr = JSONObject(bodyStr).optJSONArray("audios")
                        val b64 = arr?.optString(0, "").orEmpty()
                        if (b64.isNotBlank()) {
                            decodedBytes = Base64.decode(b64, Base64.DEFAULT)
                        }
                    } else {
                        lastErr = "HTTP ${resp.code}: ${bodyStr.take(160)}"
                    }
                }
                if (decodedBytes != null) break
            }

            val bytes = decodedBytes ?: throw IllegalStateException("Sarvam AI fail ($lastErr)")
            val f = File(tempDir, "sarvam_$idx.wav")
            FileOutputStream(f).use { it.write(bytes) }
            outFiles.add(f)
        }
        return outFiles to "Sarvam AI Indian"
    }

    // ==================== FISH AUDIO AI ====================
    private fun synthesizeViaFishAudio(
        text: String,
        ratePercent: Int,
        creds: ApiCredentials,
        tempDir: File,
        onProgress: (String) -> Unit
    ): Pair<List<File>, String> {
        val chunks = splitIntoChunks(text, 500)
        val outFiles = mutableListOf<File>()
        val speed = (1.0 + ratePercent / 100.0).coerceIn(0.5, 2.0)

        chunks.forEachIndexed { idx, chunk ->
            val partTag = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("Fish Audio AI generate ho raha hai$partTag...")

            val payload = JSONObject().apply {
                put("text", chunk)
                put("format", "mp3")
                put("normalize", true)
                put("prosody", JSONObject().apply {
                    put("speed", speed)
                    put("volume", 0)
                })
                if (creds.fishReferenceId.isNotBlank()) {
                    put("reference_id", creds.fishReferenceId.trim())
                }
            }

            val req = Request.Builder()
                .url("https://api.fish.audio/v1/tts")
                .header("Authorization", "Bearer ${creds.fishApiKey.trim()}")
                .header("model", "speech-1.6")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string()?.take(180).orEmpty()
                    throw IllegalStateException("Fish Audio HTTP ${resp.code}: $err")
                }
                val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty Fish Audio")
                if (bytes.size < 400) throw IllegalStateException("Invalid Fish Audio")
                val f = File(tempDir, "fish_$idx.mp3")
                FileOutputStream(f).use { it.write(bytes) }
                outFiles.add(f)
            }
        }
        return outFiles to "Fish Audio AI"
    }

    // ==================== FREE KOKORO-82M REALISTIC SPACE ====================
    private fun synthesizeViaKokoroSpace(
        text: String,
        language: LanguageOption,
        voice: NeuralVoice,
        ratePercent: Int,
        hfToken: String,
        tempDir: File,
        onProgress: (String) -> Unit
    ): List<File> {
        val baseSpace = "https://hexgrad-kokoro-tts.hf.space"
        val kokoroVoice = when {
            language.code == "hi" && voice.gender == VoiceGender.MALE -> "hm_omega"
            language.code == "hi" -> "hf_alpha"
            voice.gender == VoiceGender.MALE -> "am_michael"
            else -> "af_heart"
        }
        val speed = (1.0 + ratePercent / 100.0).coerceIn(0.6, 1.8)
        val chunks = splitIntoChunks(text, 350)
        val outFiles = mutableListOf<File>()

        chunks.forEachIndexed { idx, chunk ->
            val partTag = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("Kokoro-82M Realistic AI chal raha hai$partTag...")

            val payload = JSONObject().put(
                "data",
                JSONArray().apply {
                    put(chunk)
                    put(kokoroVoice)
                    put(speed)
                }
            )

            val endpoints = listOf(
                "$baseSpace/gradio_api/call/generate_first",
                "$baseSpace/gradio_api/call/generate",
                "$baseSpace/gradio_api/call/predict"
            )
            var eventUrl: String? = null
            for (ep in endpoints) {
                val reqBuilder = Request.Builder()
                    .url(ep)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                if (hfToken.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${hfToken.trim()}")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val eid = JSONObject(resp.body?.string().orEmpty()).optString("event_id", "")
                        if (eid.isNotBlank()) eventUrl = "$ep/$eid"
                    }
                }
                if (eventUrl != null) break
            }

            val sseUrl = eventUrl ?: throw IllegalStateException("Kokoro Space unavailable")
            val sseReqBuilder = Request.Builder().url(sseUrl).header("Accept", "text/event-stream")
            if (hfToken.isNotBlank()) sseReqBuilder.header("Authorization", "Bearer ${hfToken.trim()}")

            var resultArr: JSONArray? = null
            client.newCall(sseReqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Kokoro SSE ${resp.code}")
                val src = resp.body?.source() ?: throw IllegalStateException("Empty Kokoro stream")
                var ev = ""
                while (!src.exhausted()) {
                    val line = src.readUtf8Line() ?: break
                    if (line.startsWith("event:")) ev = line.removePrefix("event:").trim()
                    else if (line.startsWith("data:") && ev == "complete") {
                        resultArr = JSONArray(line.removePrefix("data:").trim())
                        break
                    } else if (line.startsWith("data:") && ev == "error") {
                        throw IllegalStateException("Kokoro GPU busy")
                    }
                }
            }

            val arr = resultArr ?: throw IllegalStateException("No Kokoro result")
            val audioObj = arr.optJSONObject(0) ?: throw IllegalStateException("No Kokoro audio")
            val direct = audioObj.optString("url", "")
            val path = audioObj.optString("path", "")
            val downloadCandidates = listOfNotNull(
                direct.takeIf { it.startsWith("http") },
                path.takeIf { it.isNotBlank() }?.let { "$baseSpace/gradio_api/file=$it" },
                path.takeIf { it.isNotBlank() }?.let { "$baseSpace/file=$it" }
            )
            var downloaded: ByteArray? = null
            for (u in downloadCandidates) {
                val dlReq = Request.Builder().url(u).get().apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
                }.build()
                client.newCall(dlReq).execute().use { r ->
                    if (r.isSuccessful) {
                        val b = r.body?.bytes()
                        if (b != null && b.size > 400) downloaded = b
                    }
                }
                if (downloaded != null) break
            }
            val bytes = downloaded ?: throw IllegalStateException("Kokoro download failed")
            val f = File(tempDir, "kokoro_$idx.wav")
            FileOutputStream(f).use { it.write(bytes) }
            outFiles.add(f)
        }
        return outFiles
    }

    // ==================== MICROSOFT EDGE-TTS WEBSOCKET ====================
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
        tempDir: File,
        onProgress: (String) -> Unit
    ): List<File> {
        val chunks = splitIntoChunks(text, MAX_CHUNK_CHARS)
        val outFiles = mutableListOf<File>()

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
                    delay(300L)
                }
            }

            if (chunkBytes == null || chunkBytes.isEmpty()) {
                throw lastErr ?: IllegalStateException("Edge-TTS failed")
            }
            val f = File(tempDir, "edge_$idx.mp3")
            FileOutputStream(f).use { it.write(chunkBytes) }
            outFiles.add(f)
        }
        return outFiles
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

    // ==================== COLAB /tts ENDPOINT ====================
    private fun synthesizeViaColabTts(
        baseUrl: String,
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        tempDir: File,
        onProgress: (String) -> Unit
    ): List<File> {
        val chunks = splitIntoChunks(text, 700)
        val outFiles = mutableListOf<File>()
        val rateStr = if (ratePercent >= 0) "+${ratePercent}%" else "${ratePercent}%"
        val pitchStr = if (pitchHz >= 0) "+${pitchHz}Hz" else "${pitchHz}Hz"

        chunks.forEachIndexed { idx, chunk ->
            val partTag = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("Colab Neural TTS ban raha hai$partTag...")
            val json = JSONObject().apply {
                put("text", chunk)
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
                val f = File(tempDir, "colab_$idx.mp3")
                FileOutputStream(f).use { it.write(bytes) }
                outFiles.add(f)
            }
        }
        return outFiles
    }

    // ==================== CLOUD EDGE-TTS MIRROR ====================
    private fun synthesizeViaCloudEdgeSpace(
        text: String,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        hfToken: String,
        tempDir: File,
        onProgress: (String) -> Unit
    ): List<File> {
        val chunks = splitIntoChunks(text, 650)
        val outFiles = mutableListOf<File>()
        val baseSpace = "https://innoai-edge-tts-text-to-speech.hf.space"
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
                val reqBuilder = Request.Builder()
                    .url(ep)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                if (hfToken.isNotBlank()) reqBuilder.header("Authorization", "Bearer ${hfToken.trim()}")
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val eid = JSONObject(resp.body?.string().orEmpty()).optString("event_id", "")
                        if (eid.isNotBlank()) eventUrl = "$ep/$eid"
                    }
                }
                if (eventUrl != null) break
            }
            val sseUrl = eventUrl ?: throw IllegalStateException("Cloud mirror unavailable")
            val sseReq = Request.Builder().url(sseUrl).header("Accept", "text/event-stream").apply {
                if (hfToken.isNotBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
            }.build()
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
                val dlReq = Request.Builder().url(u).get().apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
                }.build()
                client.newCall(dlReq).execute().use { r ->
                    if (r.isSuccessful) {
                        val b = r.body?.bytes()
                        if (b != null && b.size > 400) downloaded = b
                    }
                }
                if (downloaded != null) break
            }
            val bytes = downloaded ?: throw IllegalStateException("Mirror download failed")
            val f = File(tempDir, "cloud_$idx.mp3")
            FileOutputStream(f).use { it.write(bytes) }
            outFiles.add(f)
        }
        return outFiles
    }

    // ==================== UTF-8 SAFE GOOGLE ONLINE BACKUP ====================
    private fun synthesizeViaGoogleTtsChunks(
        text: String,
        language: LanguageOption,
        tempDir: File,
        onProgress: (String) -> Unit
    ): List<File> {
        // Non-Latin scripts (Hindi, Urdu, Bengali, Arabic) expand 9x when URL-encoded!
        // Split strictly by encoded URL length (<= 520 encoded bytes) so zero text is ever cut off.
        val chunks = splitIntoUrlSafeChunks(text, maxChars = 135, maxEncodedLen = 520)
        val outFiles = mutableListOf<File>()
        val tl = language.googleTtsCode

        chunks.forEachIndexed { idx, chunk ->
            val partTag = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("Online backup audio ban raha hai$partTag...")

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
                    throw IllegalStateException("Online Backup HTTP ${resp.code}")
                }
                val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty bytes")
                if (bytes.size < 250) throw IllegalStateException("Invalid audio chunk")
                val f = File(tempDir, "gtts_$idx.mp3")
                FileOutputStream(f).use { it.write(bytes) }
                outFiles.add(f)
            }
        }
        return outFiles
    }

    // ==================== UNLIMITED CHUNKED OFFLINE DEVICE TTS ====================
    private suspend fun synthesizeUnlimitedAndroidTts(
        text: String,
        language: LanguageOption,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        tempDir: File,
        onProgress: (String) -> Unit
    ): List<File> {
        val chunks = splitIntoChunks(text, 480)
        val outFiles = mutableListOf<File>()

        chunks.forEachIndexed { idx, chunk ->
            val partTag = if (chunks.size > 1) " (${idx + 1}/${chunks.size})" else ""
            onProgress("Offline voice part$partTag generate ho raha hai...")
            val chunkFile = File(tempDir, "local_$idx.wav")
            synthesizeSingleAndroidTtsChunk(chunk, language, voice, ratePercent, pitchHz, chunkFile)
            outFiles.add(chunkFile)
        }
        return outFiles
    }

    private suspend fun synthesizeSingleAndroidTtsChunk(
        text: String,
        language: LanguageOption,
        voice: NeuralVoice,
        ratePercent: Int,
        pitchHz: Int,
        outputFile: File
    ) = withTimeout(40_000L) {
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

                    try {
                        val voices = tts.voices.orEmpty()
                        val langPrefix = language.googleTtsCode.lowercase(Locale.US)
                        val matching = voices.filter { it.locale.language.equals(langPrefix, true) }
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
                    val code = tts.synthesizeToFile(text, params, outputFile, utteranceId)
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

    private fun splitIntoUrlSafeChunks(text: String, maxChars: Int, maxEncodedLen: Int): List<String> {
        val sentences = splitIntoChunks(text, maxChars)
        val result = mutableListOf<String>()
        for (part in sentences) {
            if (URLEncoder.encode(part, "UTF-8").length <= maxEncodedLen) {
                result.add(part)
            } else {
                val words = part.split(Regex("\\s+"))
                val buf = StringBuilder()
                for (w in words) {
                    val candidate = if (buf.isEmpty()) w else "${buf} $w"
                    if (candidate.length > maxChars || URLEncoder.encode(candidate, "UTF-8").length > maxEncodedLen) {
                        if (buf.isNotEmpty()) {
                            result.add(buf.toString().trim())
                            buf.clear()
                        }
                        buf.append(w)
                    } else {
                        if (buf.isNotEmpty()) buf.append(' ')
                        buf.append(w)
                    }
                }
                if (buf.isNotEmpty()) result.add(buf.toString().trim())
            }
        }
        return result.ifEmpty { listOf(text) }
    }
}
