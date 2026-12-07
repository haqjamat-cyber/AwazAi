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

data class CloneResult(
    val file: File,
    val backendUsed: String,
    val partsCount: Int
)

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
                "Connected to Server!"
            }
        }
    }

    suspend fun cloneUnlimited(
        backend: CloneBackend,
        customUrl: String,
        hfToken: String,
        referenceAudio: File,
        preparedScript: PreparedMakhrajScript,
        sampleTranscript: String,
        expressiveness: Float,
        voiceSimilarity: Float,
        outputFile: File,
        onProgress: (String) -> Unit
    ): CloneResult = withContext(Dispatchers.IO) {
        if (!referenceAudio.exists() || referenceAudio.length() < 1000L) {
            throw IllegalArgumentException("Pehle kam se kam 6–15 second ki saaf voice save karein.")
        }
        val cleanedText = preparedScript.processedText.trim()
        if (cleanedText.isBlank()) {
            throw IllegalArgumentException("Cloned awaaz mein kya bulwana hai, wo script likhein.")
        }

        // Custom Colab Server mode
        if (backend == CloneBackend.COLAB_CUSTOM) {
            val activeUrl = customUrl.trim().trimEnd('/')
            if (!activeUrl.startsWith("http")) {
                throw IllegalArgumentException("Settings mein Custom Server URL daalein, ya Auto Smart Failover chunein.")
            }
            val f = cloneViaColabFastApi(
                baseUrl = activeUrl,
                referenceAudio = referenceAudio,
                text = cleanedText,
                languageCode = preparedScript.effectiveLangCode,
                expressiveness = expressiveness,
                voiceSimilarity = voiceSimilarity,
                outputFile = outputFile,
                onProgress = onProgress
            )
            return@withContext CloneResult(f, "Custom GPU Server", splitCloneChunks(cleanedText, 220).size)
        }

        // Build ordered failover chain when AUTO_SMART is selected
        val chain: List<CloneBackend> = when (backend) {
            CloneBackend.AUTO_SMART -> {
                val indicLangs = setOf("bn", "ta", "te", "gu")
                if (preparedScript.effectiveLangCode in indicLangs) {
                    listOf(CloneBackend.HF_INDICF5, CloneBackend.HF_CHATTERBOX, CloneBackend.HF_XTTS)
                } else {
                    listOf(CloneBackend.HF_CHATTERBOX, CloneBackend.HF_XTTS, CloneBackend.HF_INDICF5)
                }
            }
            else -> listOf(backend)
        }

        var lastError: Throwable? = null
        for ((attemptIdx, currentBackend) in chain.withIndex()) {
            try {
                if (attemptIdx > 0) {
                    onProgress("Pehla server busy tha — ${currentBackend.title} par switch kar rahe hain...")
                }
                val (file, parts) = cloneFullScriptViaGradioSpace(
                    backend = currentBackend,
                    baseUrl = currentBackend.defaultSpaceUrl.trimEnd('/'),
                    hfToken = hfToken.trim(),
                    referenceAudio = referenceAudio,
                    text = cleanedText,
                    languageCode = preparedScript.effectiveLangCode,
                    temperature = preparedScript.temperature,
                    sampleTranscript = sampleTranscript,
                    expressiveness = expressiveness,
                    voiceSimilarity = voiceSimilarity,
                    outputFile = outputFile,
                    onProgress = onProgress
                )
                return@withContext CloneResult(file, currentBackend.title, parts)
            } catch (e: Throwable) {
                lastError = e
            }
        }

        throw IllegalStateException(
            lastError?.message
                ?: "Sabhi free cloning servers abhi busy hain. 1 minute baad try karein ya Settings mein apna free HF Token save karein."
        )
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
        onProgress("Custom Server par aapki reference voice bhej rahe hain...")
        val mimeType = detectAudioMime(referenceAudio.name)

        val cfgWeight = (0.38f + voiceSimilarity.coerceIn(0f, 1f) * 0.54f)
        val exaggeration = (0.20f + expressiveness.coerceIn(0f, 1f) * 0.80f)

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

        onProgress("Poori script exact awaaz mein clone ho rahi hai...")
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string()?.take(200).orEmpty()
                throw IllegalStateException("Server error (HTTP ${resp.code}): $errBody")
            }
            val bytes = resp.body?.bytes()
                ?: throw IllegalStateException("Server se audio data nahi mila.")
            if (bytes.size < 500) {
                throw IllegalStateException("Invalid audio response mila.")
            }
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { it.write(bytes) }
            return outputFile
        }
    }

    private fun cloneFullScriptViaGradioSpace(
        backend: CloneBackend,
        baseUrl: String,
        hfToken: String,
        referenceAudio: File,
        text: String,
        languageCode: String,
        temperature: Double,
        sampleTranscript: String,
        expressiveness: Float,
        voiceSimilarity: Float,
        outputFile: File,
        onProgress: (String) -> Unit
    ): Pair<File, Int> {
        onProgress("${backend.title}: Reference voice upload ho rahi hai...")
        val uploadedPath = uploadToGradio(baseUrl, hfToken, referenceAudio)

        val fileDataObj = JSONObject().apply {
            put("path", uploadedPath)
            put("orig_name", referenceAudio.name)
            put("mime_type", detectAudioMime(referenceAudio.name))
            put("meta", JSONObject().put("_type", "gradio.FileData"))
        }

        val discovered = discoverGradioEndpoints(baseUrl, hfToken)
        // Safe ~190-character sentence chunks so long scripts NEVER cut off early and Makhraj stays crisp!
        val chunks = splitCloneChunks(text, 190)
        val tempDir = File(outputFile.parentFile, "clone_parts_${System.currentTimeMillis()}").apply { mkdirs() }
        val partFiles = mutableListOf<File>()

        try {
            chunks.forEachIndexed { idx, chunkText ->
                val partLabel = if (chunks.size > 1) " (Part ${idx + 1}/${chunks.size})" else ""
                onProgress("${backend.title}: Awaaz clone ho rahi hai$partLabel...")

                val (candidateEndpoints, payloadData) = when (backend) {
                    CloneBackend.HF_CHATTERBOX -> {
                        val cfgWeight = (0.38f + voiceSimilarity.coerceIn(0f, 1f) * 0.54f).toDouble()
                        val exag = (0.20f + expressiveness.coerceIn(0f, 1f) * 0.80f).toDouble()
                        val data = JSONArray().apply {
                            put(chunkText)
                            put(languageCode)
                            put(fileDataObj)
                            put(exag)
                            put(temperature)
                            put(0)
                            put(cfgWeight)
                        }
                        (listOf("generate_tts_audio", "generate", "predict") + discovered).distinct() to data
                    }

                    CloneBackend.HF_INDICF5 -> {
                        val refText = sampleTranscript.ifBlank {
                            "नमस्ते, यह मेरी असली आवाज़ का साफ़ सैंपल है।"
                        }
                        val data = JSONArray().apply {
                            put(chunkText)
                            put(fileDataObj)
                            put(refText)
                        }
                        (listOf("synthesize_speech", "generate", "predict") + discovered).distinct() to data
                    }

                    CloneBackend.HF_XTTS -> {
                        val xttsLang = when (languageCode) {
                            "hi", "ar", "en", "tr" -> languageCode
                            else -> "hi"
                        }
                        val data = JSONArray().apply {
                            put(chunkText)
                            put(xttsLang)
                            put(fileDataObj)
                            put(fileDataObj)
                            put(false)
                            put(false)
                            put(false)
                            put(true)
                        }
                        (listOf("predict", "generate") + discovered).distinct() to data
                    }

                    else -> error("Unsupported backend in Gradio runner")
                }

                val (workingPrefix, workingEndpoint, eventId) = startGradioCall(
                    baseUrl = baseUrl,
                    hfToken = hfToken,
                    endpoints = candidateEndpoints,
                    payloadData = payloadData
                )

                val sseUrl = "$baseUrl$workingPrefix/$workingEndpoint/$eventId"
                val resultJson = readGradioSseResult(sseUrl, hfToken, partLabel, onProgress)

                onProgress("Audio download ho raha hai$partLabel...")
                val audioBytes = downloadGradioAudioWithFallback(baseUrl, hfToken, resultJson)

                val partFile = File(tempDir, "clone_part_$idx.wav")
                FileOutputStream(partFile).use { it.write(audioBytes) }
                partFiles.add(partFile)
            }

            if (partFiles.size == 1) {
                AudioStitcher.stitchAudioFiles(partFiles, outputFile, pauseMsBetweenChunks = 0)
            } else {
                onProgress("Poori script ke ${partFiles.size} parts cleanly merge ho rahe hain...")
                AudioStitcher.stitchAudioFiles(partFiles, outputFile, pauseMsBetweenChunks = 190)
            }
            return outputFile to partFiles.size
        } finally {
            try {
                tempDir.deleteRecursively()
            } catch (_: Exception) {
            }
        }
    }

    fun splitCloneChunks(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        val sentences = text.split(Regex("(?<=[।.!?؟۔\\n])\\s+"))
        val buf = StringBuilder()
        for (s in sentences) {
            val clean = s.trim()
            if (clean.isEmpty()) continue
            if (clean.length > maxChars) {
                if (buf.isNotEmpty()) {
                    result.add(buf.toString().trim())
                    buf.clear()
                }
                // Split by comma/pause first before hard word split for natural makhraj breathing
                val subParts = clean.split(Regex("(?<=[,،;])\\s+"))
                for (sub in subParts) {
                    if (sub.length <= maxChars) {
                        if (buf.length + sub.length + 1 > maxChars && buf.isNotEmpty()) {
                            result.add(buf.toString().trim())
                            buf.clear()
                        }
                        if (buf.isNotEmpty()) buf.append(' ')
                        buf.append(sub)
                    } else {
                        if (buf.isNotEmpty()) {
                            result.add(buf.toString().trim())
                            buf.clear()
                        }
                        val words = sub.split(Regex("\\s+"))
                        val wBuf = StringBuilder()
                        for (w in words) {
                            if (wBuf.length + w.length + 1 > maxChars && wBuf.isNotEmpty()) {
                                result.add(wBuf.toString().trim())
                                wBuf.clear()
                            }
                            if (wBuf.isNotEmpty()) wBuf.append(' ')
                            wBuf.append(w)
                        }
                        if (wBuf.isNotEmpty()) result.add(wBuf.toString().trim())
                    }
                }
            } else {
                if (buf.length + clean.length + 1 > maxChars && buf.isNotEmpty()) {
                    result.add(buf.toString().trim())
                    buf.clear()
                }
                if (buf.isNotEmpty()) buf.append(' ')
                buf.append(clean)
            }
        }
        if (buf.isNotEmpty()) result.add(buf.toString().trim())
        return result.ifEmpty { listOf(text) }
    }

    private fun discoverGradioEndpoints(baseUrl: String, hfToken: String): List<String> {
        val out = mutableListOf<String>()
        for (infoUrl in listOf("$baseUrl/gradio_api/info", "$baseUrl/info")) {
            try {
                val req = Request.Builder().url(infoUrl).get().apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer $hfToken")
                }.build()
                client.newCall(req).execute().use { resp ->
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

    private fun uploadToGradio(baseUrl: String, hfToken: String, file: File): String {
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
            val req = Request.Builder().url(url).post(body).apply {
                if (hfToken.isNotBlank()) header("Authorization", "Bearer $hfToken")
            }.build()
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
        throw IllegalStateException("Server upload fail ($lastErr). Space abhi busy/sleep par hai.")
    }

    private fun startGradioCall(
        baseUrl: String,
        hfToken: String,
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
                    .apply {
                        if (hfToken.isNotBlank()) header("Authorization", "Bearer $hfToken")
                    }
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
        throw IllegalStateException("Server busy hai ($lastError).")
    }

    private fun readGradioSseResult(
        sseUrl: String,
        hfToken: String,
        partLabel: String,
        onProgress: (String) -> Unit
    ): JSONArray {
        val req = Request.Builder()
            .url(sseUrl)
            .header("Accept", "text/event-stream")
            .apply {
                if (hfToken.isNotBlank()) header("Authorization", "Bearer $hfToken")
            }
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
                            onProgress("GPU par exact voice ban rahi hai$partLabel...")
                        }
                    }
                    line.startsWith("data:") -> {
                        val payload = line.removePrefix("data:").trim()
                        if (currentEvent == "error") {
                            throw IllegalStateException(
                                "HF Space GPU quota/busy: ${payload.take(150)}. Settings mein free HF Token daalein (daily reset)."
                            )
                        }
                        if (currentEvent == "complete") {
                            return JSONArray(payload)
                        }
                    }
                }
            }
        }
        throw IllegalStateException("Server ne cloning complete nahi kiya.")
    }

    private fun downloadGradioAudioWithFallback(baseUrl: String, hfToken: String, dataArray: JSONArray): ByteArray {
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
                val req = Request.Builder().url(url).get().apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer $hfToken")
                }.build()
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
        throw IllegalStateException("Generated audio download fail (HTTP $lastCode).")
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
