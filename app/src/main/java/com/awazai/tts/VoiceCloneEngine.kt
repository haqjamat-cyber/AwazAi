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
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.TimeUnit

class VoiceCloneEngine(private val cacheDir: File) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun testColabServer(serverUrl: String): String = withContext(Dispatchers.IO) {
        val base = cleanBaseUrl(serverUrl)
        require(base.startsWith("http")) { "Valid http/https URL daalo." }

        val req = Request.Builder().url("$base/health").get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Server HTTP ${resp.code}: $body")
            }
            val json = runCatching { JSONObject(body) }.getOrNull()
            val device = json?.optString("device", "GPU") ?: "OK"
            val model = json?.optString("model", "Chatterbox") ?: "Ready"
            "Connected! ($model on $device)"
        }
    }

    suspend fun cloneViaColab(
        serverUrl: String,
        referenceAudio: File,
        text: String,
        languageCode: String,
        exaggeration: Float = 0.5f,
        cfgWeight: Float = 0.5f
    ): File = withContext(Dispatchers.IO) {
        val base = cleanBaseUrl(serverUrl)
        require(base.startsWith("http")) { "Pehle apna Google Colab URL paste karo." }
        require(text.isNotBlank()) { "Text khali hai." }
        require(referenceAudio.exists()) { "Voice sample select ya record karo." }

        val audioMime = guessAudioMime(referenceAudio.name)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("text", text.trim())
            .addFormDataPart("language", languageCode)
            .addFormDataPart("exaggeration", String.format(Locale.US, "%.2f", exaggeration))
            .addFormDataPart("cfg_weight", String.format(Locale.US, "%.2f", cfgWeight))
            .addFormDataPart(
                "audio",
                referenceAudio.name,
                referenceAudio.asRequestBody(audioMime.toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url("$base/clone")
            .post(body)
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errText = resp.body?.string().orEmpty().take(300)
                throw IllegalStateException("Colab error (HTTP ${resp.code}): $errText")
            }
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (bytes.size < 1000) {
                throw IllegalStateException("Server ne valid audio return nahi kiya.")
            }
            saveCloneAudio(bytes, "wav")
        }
    }

    suspend fun cloneViaHuggingFaceSpace(
        spaceUrl: String,
        hfToken: String,
        referenceAudio: File,
        text: String,
        referenceText: String,
        languageCode: String,
        exaggeration: Float = 0.5f
    ): File = withContext(Dispatchers.IO) {
        val base = cleanBaseUrl(spaceUrl)
        require(base.startsWith("http")) { "Valid Hugging Face Space URL daalo." }
        require(text.isNotBlank()) { "Text khali hai." }
        require(referenceAudio.exists()) { "Voice sample select ya record karo." }

        val prefix = detectGradioPrefix(base, hfToken)
        val uploadedPath = uploadFileToGradio(base, prefix, hfToken, referenceAudio)
        val (endpoint, payloadData) = buildGradioRequest(
            base = base,
            prefix = prefix,
            hfToken = hfToken,
            uploadedPath = uploadedPath,
            text = text.trim(),
            referenceText = referenceText.trim(),
            languageCode = languageCode,
            exaggeration = exaggeration
        )

        val cleanEndpoint = if (endpoint.startsWith("/")) endpoint else "/$endpoint"
        val callUrl = "$base$prefix/call$cleanEndpoint"
        val jsonPayload = JSONObject().put("data", payloadData).toString()

        val postReq = Request.Builder()
            .url(callUrl)
            .applyAuth(hfToken)
            .post(jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val eventId = client.newCall(postReq).execute().use { resp ->
            val respText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HF Space submit failed (HTTP ${resp.code}): ${respText.take(220)}")
            }
            JSONObject(respText).optString("event_id")
                .ifBlank { throw IllegalStateException("HF Space ne event_id nahi diya.") }
        }

        val streamReq = Request.Builder()
            .url("$callUrl/$eventId")
            .applyAuth(hfToken)
            .get()
            .build()

        val audioUrl = client.newCall(streamReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HF Space stream error (HTTP ${resp.code})")
            }
            val stream = resp.body?.byteStream()
                ?: throw IllegalStateException("HF Space response empty hai.")
            parseGradioSseForAudioUrl(BufferedReader(InputStreamReader(stream)), base, prefix)
        }

        val downloadReq = Request.Builder()
            .url(audioUrl)
            .applyAuth(hfToken)
            .get()
            .build()

        client.newCall(downloadReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Generated audio download fail (HTTP ${resp.code})")
            }
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (bytes.size < 1000) {
                throw IllegalStateException("Downloaded audio khali hai.")
            }
            val ext = if (audioUrl.lowercase(Locale.US).contains(".mp3")) "mp3" else "wav"
            saveCloneAudio(bytes, ext)
        }
    }

    private fun detectGradioPrefix(base: String, hfToken: String): String {
        val req = Request.Builder()
            .url("$base/gradio_api/info")
            .applyAuth(hfToken)
            .get()
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) "/gradio_api" else ""
            }
        } catch (_: Exception) {
            "/gradio_api"
        }
    }

    private fun uploadFileToGradio(
        base: String,
        prefix: String,
        hfToken: String,
        audioFile: File
    ): String {
        val mime = guessAudioMime(audioFile.name)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "files",
                audioFile.name,
                audioFile.asRequestBody(mime.toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url("$base$prefix/upload")
            .applyAuth(hfToken)
            .post(body)
            .build()

        client.newCall(req).execute().use { resp ->
            val respText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Audio upload fail (HTTP ${resp.code}): ${respText.take(200)}")
            }
            val arr = JSONArray(respText)
            if (arr.length() == 0) {
                throw IllegalStateException("Upload path nahi mila.")
            }
            return arr.getString(0)
        }
    }

    private fun buildGradioRequest(
        base: String,
        prefix: String,
        hfToken: String,
        uploadedPath: String,
        text: String,
        referenceText: String,
        languageCode: String,
        exaggeration: Float
    ): Pair<String, JSONArray> {
        val infoReq = Request.Builder()
            .url("$base$prefix/info")
            .applyAuth(hfToken)
            .get()
            .build()

        val infoJson = client.newCall(infoReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException(
                    "HF Space info nahi mila (HTTP ${resp.code}). Space sleeping ho sakta hai — thodi der baad try karo ya Colab mode use karo."
                )
            }
            JSONObject(resp.body?.string().orEmpty())
        }

        val namedEndpoints = infoJson.optJSONObject("named_endpoints")
            ?: throw IllegalStateException("Space mein koi Gradio API endpoint nahi mila.")

        var chosenEndpoint: String? = null
        var chosenParams: JSONArray? = null

        val keys = namedEndpoints.keys()
        while (keys.hasNext()) {
            val ep = keys.next()
            val epObj = namedEndpoints.optJSONObject(ep) ?: continue
            val params = epObj.optJSONArray("parameters") ?: continue
            var hasAudio = false
            var hasText = false
            for (i in 0 until params.length()) {
                val p = params.optJSONObject(i) ?: continue
                val comp = p.optString("component").lowercase(Locale.US)
                if (comp.contains("audio")) hasAudio = true
                if (comp.contains("textbox") || comp.contains("text")) hasText = true
            }
            if (hasAudio && hasText) {
                chosenEndpoint = ep
                chosenParams = params
                if (ep.contains("tts", true) || ep.contains("generate", true) || ep.contains("synth", true)) {
                    break
                }
            }
        }

        val endpoint = chosenEndpoint
            ?: throw IllegalStateException("Is HF Space mein compatible Voice Clone endpoint nahi mila.")
        val params = chosenParams!!

        val audioFileData = JSONObject()
            .put("path", uploadedPath)
            .put("meta", JSONObject().put("_type", "gradio.FileData"))

        val dataArray = JSONArray()
        var primaryTextAssigned = false
        var audioAssigned = false

        for (i in 0 until params.length()) {
            val p = params.optJSONObject(i) ?: continue
            val comp = p.optString("component").lowercase(Locale.US)
            val label = (p.optString("label") + " " + p.optString("parameter_name")).lowercase(Locale.US)
            val hasDefault = p.optBoolean("parameter_has_default", false)
            val defaultVal = if (hasDefault && !p.isNull("parameter_default")) p.get("parameter_default") else JSONObject.NULL

            when {
                comp.contains("audio") && !audioAssigned -> {
                    dataArray.put(audioFileData)
                    audioAssigned = true
                }
                (comp.contains("textbox") || comp.contains("text")) -> {
                    val isRefText = label.contains("ref") || label.contains("transcript") || label.contains("prompt")
                    if (isRefText && !label.contains("target") && !label.contains("synthesize")) {
                        dataArray.put(referenceText.ifBlank { text })
                    } else if (!primaryTextAssigned) {
                        dataArray.put(text)
                        primaryTextAssigned = true
                    } else {
                        dataArray.put(if (defaultVal != JSONObject.NULL) defaultVal else "")
                    }
                }
                comp.contains("dropdown") && label.contains("lang") -> {
                    dataArray.put(languageCode)
                }
                comp.contains("slider") && label.contains("exagger") -> {
                    dataArray.put(exaggeration.toDouble())
                }
                else -> {
                    dataArray.put(defaultVal)
                }
            }
        }

        return endpoint to dataArray
    }

    private fun parseGradioSseForAudioUrl(
        reader: BufferedReader,
        base: String,
        prefix: String
    ): String {
        var currentEvent = ""
        reader.use { br ->
            while (true) {
                val line = br.readLine() ?: break
                when {
                    line.startsWith("event:") -> {
                        currentEvent = line.removePrefix("event:").trim()
                    }
                    line.startsWith("data:") -> {
                        val payload = line.removePrefix("data:").trim()
                        if (currentEvent == "error") {
                            val hint = if (payload.contains("quota", true) || payload.contains("ZeroGPU", true)) {
                                "HF public GPU quota full hai. Apna free HF Token daalo ya Google Colab tab par switch karo."
                            } else {
                                "HF Space error: ${payload.ifBlank { "Generation fail hui (quota ya server busy ho sakta hai)." }}"
                            }
                            throw IllegalStateException(hint)
                        }
                        if (currentEvent == "complete") {
                            val arr = JSONArray(payload)
                            for (i in 0 until arr.length()) {
                                val item = arr.opt(i)
                                if (item is JSONObject) {
                                    val directUrl = item.optString("url")
                                    if (directUrl.startsWith("http")) return directUrl
                                    val path = item.optString("path")
                                    if (path.isNotBlank()) return "$base$prefix/file=$path"
                                } else if (item is String && item.isNotBlank()) {
                                    return if (item.startsWith("http")) item else "$base$prefix/file=$item"
                                }
                            }
                            throw IllegalStateException("Response aaya par audio URL nahi mila.")
                        }
                    }
                }
            }
        }
        throw IllegalStateException("HF Space stream bina audio ke band ho gaya. Colab mode try karo.")
    }

    private fun saveCloneAudio(bytes: ByteArray, ext: String): File {
        val folder = File(cacheDir, "clone_cache").apply { mkdirs() }
        val out = File(folder, "clone_${System.currentTimeMillis()}.$ext")
        out.writeBytes(bytes)
        return out
    }

    private fun cleanBaseUrl(raw: String): String {
        return raw.trim().trimEnd('/')
    }

    private fun guessAudioMime(fileName: String): String {
        val lower = fileName.lowercase(Locale.US)
        return when {
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".ogg") -> "audio/ogg"
            else -> "audio/wav"
        }
    }

    private fun Request.Builder.applyAuth(hfToken: String): Request.Builder {
        val clean = hfToken.trim()
        if (clean.isNotEmpty()) {
            header("Authorization", "Bearer $clean")
        }
        return this
    }
}
