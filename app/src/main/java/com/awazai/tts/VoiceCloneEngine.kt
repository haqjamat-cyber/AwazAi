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

private data class GradioEndpointSchema(
    val apiPrefix: String,
    val endpointName: String,
    val parameters: JSONArray
)

class VoiceCloneEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(40, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val languageAliases = mapOf(
        "hi" to listOf("hi", "hindi", "hi-in", "हिन्दी"),
        "ar" to listOf("ar", "arabic", "ar-sa", "العربية"),
        "ur" to listOf("ur", "urdu", "hi", "ar", "hindi", "arabic"),
        "en" to listOf("en", "english", "en-us", "en-in"),
        "bn" to listOf("bn", "bengali", "bangla", "bn-in"),
        "tr" to listOf("tr", "turkish", "türkçe"),
        "mr" to listOf("mr", "marathi", "hi"),
        "ta" to listOf("ta", "tamil"),
        "te" to listOf("te", "telugu"),
        "gu" to listOf("gu", "gujarati")
    )

    suspend fun testCustomServer(serverUrl: String, hfToken: String = ""): String = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeSpaceOrServerUrl(serverUrl)
        if (!cleanUrl.startsWith("http")) {
            throw IllegalArgumentException("Valid URL daalein (https://...)")
        }

        // Check if it's a Hugging Face Gradio Space first
        if (cleanUrl.contains(".hf.space", true)) {
            val schema = discoverBestAudioEndpoint(cleanUrl, hfToken.trim())
            if (schema != null) {
                return@withContext "HF Space Ready: /${schema.endpointName} (${schema.parameters.length()} params)"
            }
            throw IllegalStateException("HF Space sleep/offline hai ya Gradio API nahi mila.")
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

        val cleanToken = hfToken.trim()

        // Custom Server / Custom HF Space mode
        if (backend == CloneBackend.COLAB_CUSTOM) {
            val activeUrl = normalizeSpaceOrServerUrl(customUrl)
            if (!activeUrl.startsWith("http")) {
                throw IllegalArgumentException("Pehle upar Open Colab GPU par tap karke Colab chalayein aur uska https://...trycloudflare.com link yahan Paste karein.")
            }
            if (activeUrl.contains(".hf.space", true)) {
                val (f, parts) = cloneFullScriptViaGradioSpace(
                    backendName = "Custom HF Space",
                    backend = CloneBackend.COLAB_CUSTOM,
                    baseUrl = activeUrl,
                    hfToken = cleanToken,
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
                return@withContext CloneResult(f, "Custom HF Space", parts)
            } else {
                val f = cloneViaColabFastApi(
                    baseUrl = activeUrl,
                    referenceAudio = referenceAudio,
                    text = cleanedText,
                    languageCode = preparedScript.effectiveLangCode,
                    temperature = preparedScript.temperature,
                    expressiveness = expressiveness,
                    voiceSimilarity = voiceSimilarity,
                    outputFile = outputFile,
                    onProgress = onProgress
                )
                return@withContext CloneResult(f, "Colab Unlimited GPU", splitCloneChunks(cleanedText, 220).size)
            }
        }

        // Build ordered failover chain when AUTO_SMART is selected
        val chain: List<CloneBackend> = when (backend) {
            CloneBackend.AUTO_SMART -> {
                val indicLangs = setOf("bn", "ta", "te", "gu")
                if (preparedScript.effectiveLangCode in indicLangs) {
                    listOf(
                        CloneBackend.HF_INDICF5,
                        CloneBackend.HF_CHATTERBOX,
                        CloneBackend.HF_F5TTS,
                        CloneBackend.HF_XTTS
                    )
                } else {
                    listOf(
                        CloneBackend.HF_CHATTERBOX,
                        CloneBackend.HF_INDICF5,
                        CloneBackend.HF_F5TTS,
                        CloneBackend.HF_XTTS
                    )
                }
            }
            else -> listOf(backend)
        }

        val failureReport = mutableListOf<String>()
        for ((attemptIdx, currentBackend) in chain.withIndex()) {
            try {
                if (attemptIdx > 0) {
                    onProgress("Switching to ${currentBackend.title}...")
                }
                val (file, parts) = cloneFullScriptViaGradioSpace(
                    backendName = currentBackend.title,
                    backend = currentBackend,
                    baseUrl = currentBackend.defaultSpaceUrl.trimEnd('/'),
                    hfToken = cleanToken,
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
                val shortMsg = (e.message ?: "failed").take(95)
                failureReport.add("${currentBackend.title}: $shortMsg")
            }
        }

        val summary = failureReport.joinToString(" | ")
        throw IllegalStateException(
            "Clone servers fail hue — $summary"
        )
    }

    private fun normalizeSpaceOrServerUrl(raw: String): String {
        val t = raw.trim().trimEnd('/')
        // Convert https://huggingface.co/spaces/user/space -> https://user-space.hf.space
        val hfSpaceRegex = Regex("^https?://huggingface\\.co/spaces/([^/]+)/([^/?#]+)", RegexOption.IGNORE_CASE)
        val match = hfSpaceRegex.find(t)
        if (match != null) {
            val owner = match.groupValues[1].lowercase(Locale.US).replace("_", "-")
            val name = match.groupValues[2].lowercase(Locale.US).replace("_", "-")
            return "https://$owner-$name.hf.space"
        }
        return t
    }

    private fun cloneViaColabFastApi(
        baseUrl: String,
        referenceAudio: File,
        text: String,
        languageCode: String,
        temperature: Double,
        expressiveness: Float,
        voiceSimilarity: Float,
        outputFile: File,
        onProgress: (String) -> Unit
    ): File {
        onProgress("Custom Server par reference voice bhej rahe hain...")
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
            .addFormDataPart("temperature", String.format(Locale.US, "%.2f", temperature))
            .build()

        val req = Request.Builder()
            .url("$baseUrl/clone")
            .post(multipart)
            .build()

        onProgress("Poori script exact awaaz mein clone ho rahi hai...")
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string()?.take(200).orEmpty()
                throw IllegalStateException("HTTP ${resp.code}: $errBody")
            }
            val bytes = resp.body?.bytes()
                ?: throw IllegalStateException("Empty audio data")
            if (bytes.size < 500) {
                throw IllegalStateException("Invalid audio response")
            }
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { it.write(bytes) }
            return outputFile
        }
    }

    private fun cloneFullScriptViaGradioSpace(
        backendName: String,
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
        onProgress("$backendName: Server schema check ho raha hai...")
        // If user's token causes 401 on a public space, automatically retry without token
        var activeToken = hfToken
        var schema = discoverBestAudioEndpoint(baseUrl, activeToken)
        if (schema == null && activeToken.isNotBlank()) {
            val withoutToken = discoverBestAudioEndpoint(baseUrl, "")
            if (withoutToken != null) {
                activeToken = ""
                schema = withoutToken
            }
        }

        onProgress("$backendName: Reference voice upload ho rahi hai...")
        val (uploadedPath, filePrefix) = uploadToGradio(baseUrl, activeToken, referenceAudio)

        val encodedUploadedPath = URLEncoder.encode(uploadedPath, "UTF-8").replace("%2F", "/")
        val fileDataObj = JSONObject().apply {
            put("path", uploadedPath)
            put("url", "$baseUrl$filePrefix$encodedUploadedPath")
            put("orig_name", referenceAudio.name)
            put("size", referenceAudio.length())
            put("mime_type", detectAudioMime(referenceAudio.name))
            put("is_stream", false)
            put("meta", JSONObject().put("_type", "gradio.FileData"))
        }

        val chunks = splitCloneChunks(text, 190)
        val tempDir = File(outputFile.parentFile, "clone_parts_${System.currentTimeMillis()}").apply { mkdirs() }
        val partFiles = mutableListOf<File>()

        try {
            chunks.forEachIndexed { idx, chunkText ->
                val partLabel = if (chunks.size > 1) " (Part ${idx + 1}/${chunks.size})" else ""
                onProgress("$backendName: Awaaz clone ho rahi hai$partLabel...")

                val rs = schema
                val (workingPrefix, workingEndpoint, eventId) = if (rs != null) {
                    val dynamicPayload = buildPayloadFromSchema(
                        parameters = rs.parameters,
                        chunkText = chunkText,
                        languageCode = languageCode,
                        fileDataObj = fileDataObj,
                        sampleTranscript = sampleTranscript,
                        expressiveness = expressiveness,
                        voiceSimilarity = voiceSimilarity,
                        temperature = temperature,
                        backend = backend
                    )
                    startGradioCall(
                        baseUrl = baseUrl,
                        hfToken = activeToken,
                        preferredPrefix = rs.apiPrefix,
                        endpoints = listOf(rs.endpointName),
                        payloadData = dynamicPayload
                    )
                } else {
                    val (fallbackEndpoints, fallbackPayload) = buildFallbackPayload(
                        backend = backend,
                        chunkText = chunkText,
                        languageCode = languageCode,
                        fileDataObj = fileDataObj,
                        sampleTranscript = sampleTranscript,
                        expressiveness = expressiveness,
                        voiceSimilarity = voiceSimilarity,
                        temperature = temperature
                    )
                    startGradioCall(
                        baseUrl = baseUrl,
                        hfToken = activeToken,
                        preferredPrefix = "/gradio_api",
                        endpoints = fallbackEndpoints,
                        payloadData = fallbackPayload
                    )
                }

                val sseUrl = "$baseUrl$workingPrefix/call/$workingEndpoint/$eventId"
                val resultJson = readGradioSseResult(sseUrl, activeToken, backendName, partLabel, onProgress)

                onProgress("Audio download ho raha hai$partLabel...")
                val audioBytes = downloadGradioAudioWithFallback(baseUrl, activeToken, resultJson)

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

    /**
     * Dynamically reads /gradio_api/info (or /info) and selects the exact voice-cloning endpoint
     * whose inputs take Audio + Text and whose output returns Audio.
     */
    private fun discoverBestAudioEndpoint(baseUrl: String, hfToken: String): GradioEndpointSchema? {
        val infoCandidates = listOf(
            "/gradio_api" to "$baseUrl/gradio_api/info",
            "" to "$baseUrl/info"
        )
        for ((prefix, infoUrl) in infoCandidates) {
            try {
                val req = Request.Builder().url(infoUrl).get().apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer $hfToken")
                }.build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val raw = resp.body?.string().orEmpty()
                    val json = JSONObject(raw)
                    val named = json.optJSONObject("named_endpoints") ?: return@use

                    var bestSchema: GradioEndpointSchema? = null
                    var bestScore = Int.MIN_VALUE

                    val keys = named.keys()
                    while (keys.hasNext()) {
                        val rawKey = keys.next()
                        val epName = rawKey.removePrefix("/")
                        val epObj = named.optJSONObject(rawKey) ?: continue
                        val params = epObj.optJSONArray("parameters") ?: continue
                        val returns = epObj.optJSONArray("returns") ?: JSONArray()

                        var hasAudioReturn = false
                        for (r in 0 until returns.length()) {
                            val rObj = returns.optJSONObject(r) ?: continue
                            val rComp = rObj.optString("component", "").lowercase(Locale.US)
                            val rLabel = rObj.optString("label", "").lowercase(Locale.US)
                            val rPy = rObj.optJSONObject("python_type")?.optString("type", "")?.lowercase(Locale.US).orEmpty()
                            if (rComp.contains("audio") || rLabel.contains("audio") || rLabel.contains("speech") || rPy.contains("filepath")) {
                                hasAudioReturn = true
                            }
                        }

                        var hasAudioInput = false
                        var hasTextInput = false
                        for (p in 0 until params.length()) {
                            val pObj = params.optJSONObject(p) ?: continue
                            val pComp = pObj.optString("component", "").lowercase(Locale.US)
                            val pPy = pObj.optJSONObject("python_type")?.optString("type", "")?.lowercase(Locale.US).orEmpty()
                            val pType = pObj.optJSONObject("type")?.optString("type", "")?.lowercase(Locale.US).orEmpty()
                            if (pComp.contains("audio") || pComp.contains("file") || pPy.contains("filepath") || pPy.contains("filedata")) {
                                hasAudioInput = true
                            } else if (pComp.contains("text") || pType == "string") {
                                hasTextInput = true
                            }
                        }

                        if (!hasAudioReturn || !hasTextInput) continue

                        var score = 0
                        if (hasAudioReturn) score += 50
                        if (hasAudioInput) score += 40
                        if (hasTextInput) score += 20

                        val lowerEp = epName.lowercase(Locale.US)
                        if (lowerEp.contains("generate") || lowerEp.contains("tts") || lowerEp.contains("synth") || lowerEp.contains("clone") || lowerEp.contains("infer")) {
                            score += 30
                        }
                        if (lowerEp == "predict") score += 10
                        if (lowerEp.contains("example") || lowerEp.contains("change") || lowerEp.contains("update") || lowerEp.contains("load") || lowerEp.contains("clear")) {
                            score -= 80
                        }
                        if (lowerEp.contains("multi_speech") || lowerEp.contains("podcast") || lowerEp.contains("batch")) {
                            score -= 25
                        }

                        if (score > bestScore) {
                            bestScore = score
                            bestSchema = GradioEndpointSchema(prefix, epName, params)
                        }
                    }

                    if (bestSchema != null) return bestSchema
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    /**
     * Automatically builds the exact positional data array expected by the live Gradio Space.
     * Prevents "event: error / data: null" caused by Space UI parameter additions or reordering.
     */
    private fun buildPayloadFromSchema(
        parameters: JSONArray,
        chunkText: String,
        languageCode: String,
        fileDataObj: JSONObject,
        sampleTranscript: String,
        expressiveness: Float,
        voiceSimilarity: Float,
        temperature: Double,
        backend: CloneBackend
    ): JSONArray {
        val cfgWeight = (0.38f + voiceSimilarity.coerceIn(0f, 1f) * 0.54f).toDouble()
        val exag = (0.20f + expressiveness.coerceIn(0f, 1f) * 0.80f).toDouble()
        val data = JSONArray()

        var primaryAudioAssigned = false
        var mainTextAssigned = false

        for (i in 0 until parameters.length()) {
            val pObj = parameters.optJSONObject(i)
            if (pObj == null) {
                data.put(JSONObject.NULL)
                continue
            }

            val pName = pObj.optString("parameter_name", "").lowercase(Locale.US)
            val pLabel = pObj.optString("label", "").lowercase(Locale.US)
            val combined = "$pName $pLabel"
            val pComp = pObj.optString("component", "").lowercase(Locale.US)
            val pTypeObj = pObj.optJSONObject("type")
            val pType = pTypeObj?.optString("type", "")?.lowercase(Locale.US).orEmpty()
            val pEnum = pTypeObj?.optJSONArray("enum")
            val pPy = pObj.optJSONObject("python_type")?.optString("type", "")?.lowercase(Locale.US).orEmpty()
            val hasDefault = pObj.optBoolean("parameter_has_default", false)
            val defaultVal: Any? = if (hasDefault && !pObj.isNull("parameter_default")) {
                pObj.opt("parameter_default")
            } else null

            // 1. Audio / File inputs
            if (pComp.contains("audio") || pComp.contains("file") || pPy.contains("filepath") || pPy.contains("filedata")) {
                if (!primaryAudioAssigned) {
                    data.put(fileDataObj)
                    primaryAudioAssigned = true
                } else if (combined.contains("mic")) {
                    data.put(JSONObject.NULL)
                } else {
                    data.put(fileDataObj)
                }
                continue
            }

            // 2. Language selector (matches exact enum option if present!)
            if (combined.contains("lang")) {
                val chosenLang = resolveLanguageForSchema(languageCode, pEnum, defaultVal)
                data.put(chosenLang)
                continue
            }

            // 3. Reference transcript / prompt text (IndicF5, F5-TTS)
            if (
                pName.contains("ref_text") ||
                pName.contains("prompt_text") ||
                combined.contains("reference text") ||
                combined.contains("transcript") ||
                (combined.contains("ref") && combined.contains("text"))
            ) {
                val refText = when {
                    sampleTranscript.isNotBlank() -> sampleTranscript.trim()
                    backend == CloneBackend.HF_INDICF5 -> "नमस्ते, यह मेरी असली आवाज़ का साफ़ सैंपल है।"
                    defaultVal is String -> defaultVal
                    else -> ""
                }
                data.put(refText)
                continue
            }

            // 4. Dropdown / Radio / Enum string parameter (not language) -> keep Space default
            if (pEnum != null && pEnum.length() > 0) {
                data.put(defaultVal ?: pEnum.opt(0) ?: JSONObject.NULL)
                continue
            }

            // 5. Boolean / Checkbox parameters
            if (pType == "boolean" || pComp.contains("checkbox")) {
                val boolVal = when {
                    combined.contains("agree") || combined.contains("term") || combined.contains("license") -> true
                    combined.contains("mic") -> false
                    defaultVal is Boolean -> defaultVal
                    else -> false
                }
                data.put(boolVal)
                continue
            }

            // 6. Numeric / Slider parameters
            if (pType == "number" || pType == "integer" || pComp.contains("slider") || pComp.contains("number")) {
                val numVal: Any = when {
                    combined.contains("exag") -> exag
                    combined.contains("cfg") -> cfgWeight
                    combined.contains("temp") -> temperature
                    combined.contains("seed") -> 0
                    defaultVal != null -> defaultVal
                    else -> 0
                }
                data.put(numVal)
                continue
            }

            // 7. Main text-to-synthesize parameter
            if (pType == "string" || pComp.contains("text")) {
                val isExplicitText = combined.contains("text") ||
                    combined.contains("gen") ||
                    combined.contains("prompt") ||
                    combined.contains("script") ||
                    combined.contains("input") ||
                    combined.contains("synth")
                if (!mainTextAssigned && (isExplicitText || pComp.contains("textbox"))) {
                    data.put(chunkText)
                    mainTextAssigned = true
                } else if (defaultVal != null) {
                    data.put(defaultVal)
                } else if (!mainTextAssigned) {
                    data.put(chunkText)
                    mainTextAssigned = true
                } else {
                    data.put("")
                }
                continue
            }

            // 8. Anything else (State, JSON, etc.)
            data.put(defaultVal ?: JSONObject.NULL)
        }

        return data
    }

    private fun resolveLanguageForSchema(
        languageCode: String,
        enumArr: JSONArray?,
        defaultVal: Any?
    ): Any {
        if (enumArr != null && enumArr.length() > 0) {
            val aliases = languageAliases[languageCode] ?: listOf(languageCode)
            val options = (0 until enumArr.length()).mapNotNull { enumArr.optString(it, "").takeIf { s -> s.isNotBlank() } }

            // Exact match first
            for (alias in aliases) {
                val exact = options.firstOrNull { it.equals(alias, ignoreCase = true) }
                if (exact != null) return exact
            }
            // Prefix / token match (e.g. "hi - Hindi" or "Hindi (hi)")
            for (alias in aliases) {
                val partial = options.firstOrNull { opt ->
                    val low = opt.lowercase(Locale.US)
                    low.startsWith("$alias ") || low.startsWith("$alias-") || low.contains("($alias)") || low.contains(alias)
                }
                if (partial != null) return partial
            }
            if (defaultVal != null) return defaultVal
            return options.firstOrNull() ?: languageCode
        }
        return languageCode
    }

    private fun buildFallbackPayload(
        backend: CloneBackend,
        chunkText: String,
        languageCode: String,
        fileDataObj: JSONObject,
        sampleTranscript: String,
        expressiveness: Float,
        voiceSimilarity: Float,
        temperature: Double
    ): Pair<List<String>, JSONArray> {
        return when (backend) {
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
                listOf("generate_tts_audio", "generate", "predict") to data
            }

            CloneBackend.HF_INDICF5 -> {
                val refText = sampleTranscript.ifBlank { "नमस्ते, यह मेरी असली आवाज़ का साफ़ सैंपल है।" }
                val data = JSONArray().apply {
                    put(chunkText)
                    put(fileDataObj)
                    put(refText)
                }
                listOf("synthesize_speech", "generate", "predict") to data
            }

            CloneBackend.HF_F5TTS -> {
                val data = JSONArray().apply {
                    put(fileDataObj)
                    put(sampleTranscript)
                    put(chunkText)
                    put(false)
                    put(0.15)
                    put(32)
                    put(1.0)
                }
                listOf("basic_tts", "infer", "predict") to data
            }

            CloneBackend.HF_XTTS -> {
                val xttsLang = if (languageCode in setOf("hi", "ar", "en", "tr")) languageCode else "hi"
                val data = JSONArray().apply {
                    put(chunkText)
                    put(xttsLang)
                    put(fileDataObj)
                    put(JSONObject.NULL)
                    put(false)
                    put(false)
                    put(false)
                    put(true)
                }
                listOf("predict", "generate") to data
            }

            else -> {
                val data = JSONArray().apply {
                    put(chunkText)
                    put(fileDataObj)
                }
                listOf("predict", "generate") to data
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

    private fun uploadToGradio(baseUrl: String, hfToken: String, file: File): Pair<String, String> {
        val mime = detectAudioMime(file.name)
        val uploadEndpoints = listOf(
            "$baseUrl/gradio_api/upload" to "/gradio_api/file=",
            "$baseUrl/upload" to "/file="
        )
        var lastErr = ""
        for ((url, filePrefix) in uploadEndpoints) {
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
                    if (arr.length() > 0) return arr.getString(0) to filePrefix
                } else {
                    lastErr = "HTTP ${resp.code}"
                }
            }
        }
        throw IllegalStateException("Upload fail ($lastErr)")
    }

    private fun startGradioCall(
        baseUrl: String,
        hfToken: String,
        preferredPrefix: String,
        endpoints: List<String>,
        payloadData: JSONArray
    ): Triple<String, String, String> {
        val prefixes = listOf(preferredPrefix, "/gradio_api", "").distinct()
        val jsonBody = JSONObject().put("data", payloadData).toString()
        var lastError = ""

        for (prefix in prefixes) {
            for (ep in endpoints) {
                val url = "$baseUrl$prefix/call/$ep"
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
                        lastError = "HTTP ${resp.code} ($ep)"
                    }
                }
            }
        }
        throw IllegalStateException("Call fail ($lastError)")
    }

    private fun readGradioSseResult(
        sseUrl: String,
        hfToken: String,
        backendName: String,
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
                throw IllegalStateException("Stream HTTP ${resp.code}")
            }
            val source = resp.body?.source()
                ?: throw IllegalStateException("Empty stream")

            var currentEvent = ""
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                when {
                    line.startsWith("event:") -> {
                        currentEvent = line.removePrefix("event:").trim()
                        if (currentEvent == "heartbeat") {
                            onProgress("$backendName GPU queue mein process ho raha hai$partLabel...")
                        }
                    }
                    line.startsWith("data:") -> {
                        val payload = line.removePrefix("data:").trim()
                        if (currentEvent == "error") {
                            val cleanErr = if (payload == "null" || payload.isBlank()) {
                                "Space runtime/GPU error (null)"
                            } else {
                                payload.take(140)
                            }
                            throw IllegalStateException(cleanErr)
                        }
                        if (currentEvent == "complete") {
                            return JSONArray(payload)
                        }
                    }
                }
            }
        }
        throw IllegalStateException("Stream incomplete")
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
            throw IllegalStateException("No audio link in response")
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
        throw IllegalStateException("Audio download fail (HTTP $lastCode)")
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
