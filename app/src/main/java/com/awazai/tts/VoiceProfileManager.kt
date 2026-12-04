package com.awazai.tts

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

class VoiceProfileManager(filesDir: File) {

    private val profilesDir = File(filesDir, "voice_profiles").apply { mkdirs() }

    fun listProfiles(): List<VoiceProfile> {
        return profilesDir.listFiles()
            ?.filter { it.isFile && it.length() > 1024 }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                VoiceProfile(
                    name = file.nameWithoutExtension.replace("_", " "),
                    file = file
                )
            }
            ?: emptyList()
    }

    fun targetWavFile(profileName: String): File {
        val safe = sanitizeName(profileName)
        return File(profilesDir, "$safe.wav")
    }

    fun importFromUri(contentResolver: ContentResolver, uri: Uri, profileName: String): VoiceProfile {
        val mime = contentResolver.getType(uri) ?: "audio/wav"
        val ext = when {
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("mp4") || mime.contains("m4a") -> "m4a"
            mime.contains("ogg") -> "ogg"
            else -> "wav"
        }
        val safe = sanitizeName(profileName)
        val outFile = File(profilesDir, "$safe.$ext")

        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Audio file read nahi ho payi.")

        if (outFile.length() < 1024) {
            outFile.delete()
            throw IllegalStateException("Selected audio file khali ya invalid hai.")
        }
        return VoiceProfile(name = safe.replace("_", " "), file = outFile)
    }

    fun deleteProfile(profile: VoiceProfile) {
        if (profile.file.exists()) {
            profile.file.delete()
        }
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
            .replace(Regex("\\s+"), "_")
            .take(28)
        return cleaned.ifBlank { "Voice_${System.currentTimeMillis() % 10000}" }
    }
}
