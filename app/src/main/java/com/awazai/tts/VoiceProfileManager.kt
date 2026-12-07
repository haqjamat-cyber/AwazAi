package com.awazai.tts

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class VoiceProfileManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("awazai_v6_prefs", Context.MODE_PRIVATE)

    val profilesDir: File
        get() = File(context.filesDir, "voice_profiles").apply { mkdirs() }

    val historyDir: File
        get() = File(context.filesDir, "audio_history").apply { mkdirs() }

    fun isDarkMode(): Boolean = prefs.getBoolean("is_dark_mode", false)

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean("is_dark_mode", enabled).apply()
    }

    fun getEngineMode(): TtsEngineMode =
        TtsEngineMode.fromId(prefs.getString("tts_engine_mode", TtsEngineMode.AUTO_SMART.id))

    fun setEngineMode(mode: TtsEngineMode) {
        prefs.edit().putString("tts_engine_mode", mode.id).apply()
    }

    fun getApiCredentials(): ApiCredentials = ApiCredentials(
        elevenLabsKey = prefs.getString("api_elevenlabs_key", "") ?: "",
        elevenLabsVoiceId = prefs.getString("api_elevenlabs_voice_id", "") ?: "",
        sarvamApiKey = prefs.getString("api_sarvam_key", "") ?: "",
        fishApiKey = prefs.getString("api_fish_key", "") ?: "",
        fishReferenceId = prefs.getString("api_fish_ref_id", "") ?: "",
        hfToken = prefs.getString("api_hf_token", "") ?: ""
    )

    fun saveApiCredentials(creds: ApiCredentials) {
        prefs.edit()
            .putString("api_elevenlabs_key", creds.elevenLabsKey.trim())
            .putString("api_elevenlabs_voice_id", creds.elevenLabsVoiceId.trim())
            .putString("api_sarvam_key", creds.sarvamApiKey.trim())
            .putString("api_fish_key", creds.fishApiKey.trim())
            .putString("api_fish_ref_id", creds.fishReferenceId.trim())
            .putString("api_hf_token", creds.hfToken.trim())
            .apply()
    }

    fun getColabUrl(): String = prefs.getString("colab_url", "") ?: ""

    fun saveColabUrl(url: String) {
        prefs.edit().putString("colab_url", url.trim()).apply()
    }

    fun getProfiles(): List<VoiceProfile> {
        val raw = prefs.getString("profiles_json", "[]") ?: "[]"
        val list = mutableListOf<VoiceProfile>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val path = obj.getString("filePath")
                if (File(path).exists()) {
                    list.add(
                        VoiceProfile(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            filePath = path,
                            sampleTranscript = obj.optString("sampleTranscript", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return list.sortedByDescending { it.createdAt }
    }

    fun addProfile(profile: VoiceProfile) {
        val current = getProfiles().filterNot { it.id == profile.id }.toMutableList()
        current.add(0, profile)
        saveProfiles(current)
    }

    fun deleteProfile(id: String) {
        val current = getProfiles().toMutableList()
        val target = current.find { it.id == id }
        if (target != null) {
            File(target.filePath).delete()
            current.remove(target)
            saveProfiles(current)
        }
    }

    private fun saveProfiles(list: List<VoiceProfile>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("filePath", p.filePath)
                    put("sampleTranscript", p.sampleTranscript)
                    put("createdAt", p.createdAt)
                }
            )
        }
        prefs.edit().putString("profiles_json", arr.toString()).apply()
    }

    fun getHistory(): List<GeneratedAudioItem> {
        val raw = prefs.getString("history_json", "[]") ?: "[]"
        val list = mutableListOf<GeneratedAudioItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val path = obj.getString("filePath")
                if (File(path).exists()) {
                    list.add(
                        GeneratedAudioItem(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            voiceLabel = obj.getString("voiceLabel"),
                            filePath = path,
                            isClone = obj.optBoolean("isClone", false),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return list.sortedByDescending { it.createdAt }
    }

    fun addHistory(item: GeneratedAudioItem) {
        val current = getHistory().toMutableList()
        current.add(0, item)
        saveHistory(current)
    }

    fun deleteHistoryItem(id: String) {
        val current = getHistory().toMutableList()
        val target = current.find { it.id == id }
        if (target != null) {
            File(target.filePath).delete()
            current.remove(target)
            saveHistory(current)
        }
    }

    fun clearAllHistory() {
        getHistory().forEach { File(it.filePath).delete() }
        prefs.edit().putString("history_json", "[]").apply()
    }

    private fun saveHistory(list: List<GeneratedAudioItem>) {
        val arr = JSONArray()
        list.forEach { h ->
            arr.put(
                JSONObject().apply {
                    put("id", h.id)
                    put("title", h.title)
                    put("voiceLabel", h.voiceLabel)
                    put("filePath", h.filePath)
                    put("isClone", h.isClone)
                    put("createdAt", h.createdAt)
                }
            )
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }
}
