package com.awazai.tts

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class VoiceProfileManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("awazai_v7_prefs", Context.MODE_PRIVATE)

    val profilesDir: File
        get() = File(context.filesDir, "voice_profiles").apply { mkdirs() }

    val historyDir: File
        get() = File(context.filesDir, "audio_history").apply { mkdirs() }

    fun isDarkMode(): Boolean = prefs.getBoolean("is_dark_mode", false)
    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean("is_dark_mode", enabled).apply()
    }

    fun isMakhrajGuardEnabled(): Boolean = prefs.getBoolean("makhraj_guard", true)
    fun setMakhrajGuardEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("makhraj_guard", enabled).apply()
    }

    fun getCloneBackend(): CloneBackend {
        if (!prefs.getBoolean("v9_colab_default_migrated", false)) {
            prefs.edit()
                .putString("clone_backend", CloneBackend.COLAB_CUSTOM.id)
                .putBoolean("v9_colab_default_migrated", true)
                .apply()
            return CloneBackend.COLAB_CUSTOM
        }
        return CloneBackend.fromId(prefs.getString("clone_backend", CloneBackend.COLAB_CUSTOM.id))
    }

    fun setCloneBackend(backend: CloneBackend) {
        prefs.edit().putString("clone_backend", backend.id).apply()
    }

    fun getHfToken(): String = prefs.getString("hf_token", "") ?: ""
    fun saveHfToken(token: String) {
        prefs.edit().putString("hf_token", token.trim()).apply()
    }

    fun getColabUrl(): String = prefs.getString("colab_url", "") ?: ""
    fun saveColabUrl(url: String) {
        prefs.edit().putString("colab_url", url.trim()).apply()
    }

    fun getSelectedProfileId(): String = prefs.getString("selected_profile_id", "") ?: ""
    fun setSelectedProfileId(id: String) {
        prefs.edit().putString("selected_profile_id", id).apply()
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
                            tag = obj.optString("tag", "Personal"),
                            filePath = path,
                            durationSec = obj.optInt("durationSec", 10),
                            isCleanedHd = obj.optBoolean("isCleanedHd", true),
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

    fun addOrUpdateProfile(profile: VoiceProfile) {
        val current = getProfiles().filterNot { it.id == profile.id }.toMutableList()
        current.add(0, profile)
        saveProfiles(current)
        setSelectedProfileId(profile.id)
    }

    fun renameProfile(id: String, newName: String, newTag: String, newTranscript: String) {
        val updated = getProfiles().map { p ->
            if (p.id == id) {
                p.copy(
                    name = newName.trim().ifBlank { p.name },
                    tag = newTag.ifBlank { p.tag },
                    sampleTranscript = newTranscript.trim()
                )
            } else p
        }
        saveProfiles(updated)
    }

    fun deleteProfile(id: String) {
        val current = getProfiles().toMutableList()
        val target = current.find { it.id == id }
        if (target != null) {
            File(target.filePath).delete()
            current.remove(target)
            saveProfiles(current)
            if (getSelectedProfileId() == id) {
                setSelectedProfileId(current.firstOrNull()?.id ?: "")
            }
        }
    }

    private fun saveProfiles(list: List<VoiceProfile>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("tag", p.tag)
                    put("filePath", p.filePath)
                    put("durationSec", p.durationSec)
                    put("isCleanedHd", p.isCleanedHd)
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
                            partsCount = obj.optInt("partsCount", 1),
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
                    put("partsCount", h.partsCount)
                    put("createdAt", h.createdAt)
                }
            )
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }
}
