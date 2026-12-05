package com.awazai.tts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class VoiceCloneEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(40, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun testColabServer(serverUrl: String): String = withContext(Dispatchers.IO) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (!cleanUrl.startsWith("http")) {
            throw IllegalArgumentException("Valid URL daalein (https://...)")
        }
        val req = Request.Builder().url("$cleanUrl/health").get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Server response HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            try {
                val json = JSONObject(body)
                val model = json.optString("model", "Chatterbox Ultra-HD")
                val device = json.optString("device", "GPU")
                "Connected: $model ($device)"
            } catch (_: Exception) {
                "Connected to Colab Server!"
            }
        }
    }

    suspend fun cloneVoice(
        backend: CloneBackend,
        customUrl: String,
        referenceAudio: File,
        text: String,
        languageCode: String,
        sampleTranscript: String,
        expressiveness: Float,
        voiceSimilarity: Float,
        outputFile: File,
        onProgress: (String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        if (!referenceAudio.exists() || referenceAudio.length() < 1000L) {
            throw IllegalArgumentException("Pehle 6–15 second ki saaf awaaz record ya select karein.")
        }
        val cleanedText = text.trim()
        if (cleanedText.isBlank()) {
            throw IllegalArgumentException("Cloned awaaz mein kya bulwana hai, wo text likhein.")
        }

        val activeUrl = (if (customUrl.isNotBlank()) customUrl else backend.defaultSpaceUrl)
            .trim()
            .trimEnd('/')

        if (activeUrl.isBlank()) {
            throw IllegalArgumentException(
                "Colab Server URL khaali hai! Colab notebook chalakar URL paste karein, ya Free HF Model chunein."
            )
        }

        if (backend == CloneBackend.COLAB_ULTRA) {
            cloneViaColabFastApi(
                baseUrl = activeUrl,
                referenceAudio = referenceAudio,
                text = cleanedText,
                languageCode = languageCode,
                expressiveness = expressiveness,
                voiceSimilarity = voiceSimilarity,
                outputFile = outputFile,
                onProgress = onProgress
            )
        } else {
            cloneViaGradioSpace(
                backend = backend,
                baseUrl = activeUrl,
                referenceAudio = referenceAudio,
                text = cleanedText,
                languageCode = languageCode,
                sampleTranscript = sampleTranscript,
                expressiveness = expressiveness,
                voiceSimilarity = voiceSimilarity,
                outputFile = outputFile,
                onProgress = onProgress
            )
        }
    }

    private fun cloneViaColabFastApi(
        baseUrl: String,
        referenceAudio: File,
        text: String,
        languageCode: String,
        expressiveness: Float,
        voiceSimilarity: Float,
        outputFile: File,
        onProgress: (String) -> Unit
    ): File {
        onProgress("Colab Ultra-HD server par reference voice bhej rahe hain...")
        val mimeType = detectAudioMime(referenceAudio.name)

        val cfgWeight = (0.35f + voiceSimilarity.coerceIn(0f, 1f) * 0.50f)
        val exaggeration = (0.20f + expressiveness.coerceIn(0f, 1f) * 0.85f)

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "audio",
                referenceAudio.name,
                referenceAudio.asRequestBody(mimeType.toMediaType())
            )
            .addFormDataPart("text", text)
            .addFormDataPart("language", languageCode)
            .addFormDataPart("exaggeration", String.format(Locale.US, "%.2f", exaggeration))
            .addFormDataPart("cfg_weight", String.format(Locale.US, "%.2f", cfgWeight))
            .build()

        val req = Request.Builder()
            .url("$baseUrl/clone")
            .post(multipart)
            .build()

        onProgress("Aapki exact awaaz clone ho rahi hai...")
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string()?.take(220).orEmpty()
                throw IllegalStateException("Colab Server error (HTTP ${resp.code}): $errBody")
            }
            val bytes = resp.body?.bytes()
                ?: throw IllegalStateException("Server se audio data nahi mila.")
            if (bytes.size < 500) {
                throw IllegalStateException("Invalid audio response mila. Colab logs check karein.")
            }
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { it.write(bytes) }
            return outputFile
        }
    }

    private fun cloneViaGradioSpace(
        backend: CloneBackend,
        baseUrl: String,
        referenceAudio: File,
        text: String,
        languageCode: String,
        sampleTranscript: String,
        expressiveness: Float,
        voiceSimilarity: Float,
        outputFile: File,
        onProgress: (String) -> Unit
    ): File {
        onProgress("Step 1/3: Reference voice upload ho rahi hai...")
        val uploadedPath = uploadToGradio(baseUrl, referenceAudio)

        val fileDataObj = JSONObject().apply {
            put("path", uploadedPath)
            put("orig_name", referenceAudio.name)
            put("mime_type", detectAudioMime(referenceAudio.name))
            put("meta", JSONObject().put("_type", "gradio.FileData"))
        }

        val discovered = discoverGradioEndpoints(baseUrl)

        val (candidateEndpoints, payloadData) = when (backend) {
            CloneBackend.HF_CHATTERBOX -> {
                val cfgWeight = (0.35f + voiceSimilarity.coerceIn(0f, 1f) * 0.50f).toDouble()
                val exag = (0.20f + expressiveness.coerceIn(0f, 1f) * 0.85f).toDouble()
                val data = JSONArray().apply {
                    put(text)
                    put(languageCode)
                    put(fileDataObj)
                    put(exag)
                    put(0.8)
                    put(0)
                    put(cfgWeight)
                }
                (listOf("generate_tts_audio", "generate", "predict") + discovered).distinct() to data
            }

            CloneBackend.HF_INDICF5 -> {
                val refText = sampleTranscript.ifBlank {
                    "नमस्ते, यह मेरी आवाज़ का सैंपल है।"
                }
                val data = JSONArray().apply {
                    put(text)
                    put(fileDataObj)
                    put(refText)
                }
                (listOf("synthesize_speech", "generate", "predict") + discovered).distinct() to data
            }

            CloneBackend.HF_XTTS -> {
                val data = JSONArray().apply {
                    put(text)
                    put(languageCode)
                    put(fileDataObj)
                    put(fileDataObj)
                    put(false)
                    put(false)
                    put(false)
                    put(true)
                }
                (listOf("predict", "generate") + discovered).distinct() to data
            }

            CloneBackend.COLAB_ULTRA -> error("Handled separately")
        }

        onProgress("Step 2/3: AI model aapki awaaz clone kar raha hai...")
        val (workingPrefix, workingEndpoint, eventId) = startGradioCall(
            baseUrl = baseUrl,
            endpoints = candidateEndpoints,
            payloadData = payloadData
        )

        val sseUrl = "$baseUrl$workingPrefix/$workingEndpoint/$eventId"
        val resultJson = readGradioSseResult(sseUrl, onProgress)

        onProgress("Step 3/3: Cloned audio download ho raha hai...")
        val audioBytes = downloadGradioAudioWithFallback(baseUrl, resultJson)

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { it.write(audioBytes) }
        return outputFile
    }

    private fun discoverGradioEndpoints(baseUrl: String): List<String> {
        val out = mutableListOf<String>()
        for (infoUrl in listOf("$baseUrl/gradio_api/info", "$baseUrl/info")) {
            try {
                client.newCall(Request.Builder().url(infoUrl).get().build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val named = json.optJSONObject("named_endpoints")
                        if (named != null) {
                            val keys = named.keys()
                            while (keys.hasNext()) {
                                val k = keys.next().removePrefix("/")
                                if (k.isNotBlank()) out.add(k)
                            }
                        }
                        if (out.isNotEmpty()) return out
                    }
                }
            } catch (_: Exception) {
            }
        }
        return out
    }

    private fun uploadToGradio(baseUrl: String, file: File): String {
        val mime = detectAudioMime(file.name)
        val uploadEndpoints = listOf(
            "$baseUrl/gradio_api/upload",
            "$baseUrl/upload"
        )
        var lastErr = ""
        for (url in uploadEndpoints) {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("files", file.name, file.asRequestBody(mime.toMediaType()))
                .build()
            val req = Request.Builder().url(url).post(body).build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val str = resp.body?.string().orEmpty().trim()
                    val arr = JSONArray(str)
                    if (arr.length() > 0) return arr.getString(0)
                } else {
                    lastErr = "HTTP ${resp.code}"
                }
            }
        }
        throw IllegalStateException("Audio upload fail ($lastErr). Free HF Space abhi busy/sleep par hai — Colab Ultra-HD Server chunein.")
    }

    private fun startGradioCall(
        baseUrl: String,
        endpoints: List<String>,
        payloadData: JSONArray
    ): Triple<String, String, String> {
        val prefixes = listOf("/gradio_api/call", "/call")
        val jsonBody = JSONObject().put("data", payloadData).toString()
        var lastError = ""

        for (prefix in prefixes) {
            for (ep in endpoints) {
                val url = "$baseUrl$prefix/$ep"
                val req = Request.Builder()
                    .url(url)
                    .post(jsonBody.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val eventId = JSONObject(body).optString("event_id", "")
                        if (eventId.isNotBlank()) {
                            return Triple(prefix, ep, eventId)
                        }
                    } else {
                        lastError = "HTTP ${resp.code} at $prefix/$ep"
                    }
                }
            }
        }
        throw IllegalStateException(
            "Free HF Space busy ya API change ho gaya ($lastError). Best result ke liye Colab Ultra-HD Server chunein."
        )
    }

    private fun readGradioSseResult(sseUrl: String, onProgress: (String) -> Unit): JSONArray {
        val req = Request.Builder()
            .url(sseUrl)
            .header("Accept", "text/event-stream")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Cloning stream fail (HTTP ${resp.code}).")
            }
            val source = resp.body?.source()
                ?: throw IllegalStateException("Empty stream from server.")

            var currentEvent = ""
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                when {
                    line.startsWith("event:") -> {
                        currentEvent = line.removePrefix("event:").trim()
                        if (currentEvent == "heartbeat") {
                            onProgress("GPU queue mein process ho raha hai...")
                        }
                    }
                    line.startsWith("data:") -> {
                        val payload = line.removePrefix("data:").trim()
                        if (currentEvent == "error") {
                            throw IllegalStateException(
                                "HF Space busy (GPU quota): ${payload.take(160)}. Unlimited cloning ke liye Colab Ultra-HD use karein."
                            )
                        }
                        if (currentEvent == "complete") {
                            return JSONArray(payload)
                        }
                    }
                }
            }
        }
        throw IllegalStateException("Server ne cloning complete nahi kiya. Dobara try karein ya Colab Server use karein.")
    }

    private fun downloadGradioAudioWithFallback(baseUrl: String, dataArray: JSONArray): ByteArray {
        val candidateUrls = LinkedHashSet<String>()

        fun extractFromAny(item: Any?) {
            when (item) {
                is JSONObject -> {
                    val directUrl = item.optString("url", "")
                    val path = item.optString("path", "")
                    if (directUrl.startsWith("http://") || directUrl.startsWith("https://")) {
                        candidateUrls.add(directUrl)
                    } else if (directUrl.startsWith("/")) {
                        candidateUrls.add("$baseUrl$directUrl")
                    }
                    if (path.isNotBlank()) {
                        val encoded = URLEncoder.encode(path, "UTF-8").replace("%2F", "/")
                        candidateUrls.add("$baseUrl/gradio_api/file=$encoded")
                        candidateUrls.add("$baseUrl/gradio_api/file=$path")
                        candidateUrls.add("$baseUrl/file=$encoded")
                        candidateUrls.add("$baseUrl/file=$path")
                    }
                    if (item.has("value")) extractFromAny(item.opt("value"))
                }
                is String -> {
                    if (item.startsWith("http://") || item.startsWith("https://")) {
                        candidateUrls.add(item)
                    } else if (item.contains("/") && (item.endsWith(".wav", true) || item.endsWith(".mp3", true) || item.endsWith(".flac", true))) {
                        val encoded = URLEncoder.encode(item, "UTF-8").replace("%2F", "/")
                        candidateUrls.add("$baseUrl/gradio_api/file=$encoded")
                        candidateUrls.add("$baseUrl/gradio_api/file=$item")
                        candidateUrls.add("$baseUrl/file=$encoded")
                        candidateUrls.add("$baseUrl/file=$item")
                    }
                }
                is JSONArray -> {
                    for (i in 0 until item.length()) {
                        extractFromAny(item.opt(i))
                    }
                }
            }
        }

        extractFromAny(dataArray)

        if (candidateUrls.isEmpty()) {
            throw IllegalStateException("Server response mein audio link nahi mila.")
        }

        var lastCode = 404
        for (url in candidateUrls) {
            try {
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    lastCode = resp.code
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.size > 500) {
                            return bytes
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        throw IllegalStateException(
            "Generated audio download fail (HTTP $lastCode). HF Space ka file link expire ho gaya — Colab Ultra-HD Server par 100% bina error chalega."
        )
    }

    private fun detectAudioMime(fileName: String): String {
        return when {
            fileName.endsWith(".mp3", true) -> "audio/mpeg"
            fileName.endsWith(".m4a", true) -> "audio/mp4"
            fileName.endsWith(".ogg", true) -> "audio/ogg"
            fileName.endsWith(".flac", true) -> "audio/flac"
            else -> "audio/wav"
        }
    }
}
