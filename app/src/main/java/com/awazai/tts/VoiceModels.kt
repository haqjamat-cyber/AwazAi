package com.awazai.tts

import java.io.File

enum class AppLanguage(
    val label: String,
    val sampleText: String,
    val cloneLangCode: String
) {
    HINDI("Hindi", "नमस्ते! यह एक फ्री और रियलिस्टिक एआई आवाज़ है।", "hi"),
    URDU("Urdu", "السلام علیکم! یہ ایک مفت اور قدرتی اے آئی آواز ہے۔", "ar"),
    BENGALI("Bengali", "নমস্কার! এটি একটি বিনামূল্যে এবং স্বাভাবিক এআই ভয়েস।", "hi"),
    ENGLISH("English", "Hello! This is a free realistic AI voice running on Android.", "en")
}

enum class CloneBackend(val label: String, val subtitle: String) {
    HUGGINGFACE_SPACE(
        "Hugging Face Space",
        "Direct free cloud (Zero setup, public queue)"
    ),
    COLAB_SERVER(
        "Google Colab Server",
        "Unlimited fast GPU (Apna private Colab URL)"
    )
}

data class VoiceOption(
    val id: String,
    val displayName: String,
    val gender: String,
    val language: AppLanguage
)

data class VoiceProfile(
    val name: String,
    val file: File
)

data class SpacePreset(
    val label: String,
    val url: String,
    val needsRefText: Boolean
)

object VoiceCatalog {
    val onlineVoices = listOf(
        // Hindi
        VoiceOption("hi-IN-SwaraNeural", "Swara (Hindi)", "Female", AppLanguage.HINDI),
        VoiceOption("hi-IN-MadhurNeural", "Madhur (Hindi)", "Male", AppLanguage.HINDI),

        // Urdu
        VoiceOption("ur-IN-GulNeural", "Gul (Urdu IN)", "Female", AppLanguage.URDU),
        VoiceOption("ur-IN-SalmanNeural", "Salman (Urdu IN)", "Male", AppLanguage.URDU),
        VoiceOption("ur-PK-UzmaNeural", "Uzma (Urdu PK)", "Female", AppLanguage.URDU),
        VoiceOption("ur-PK-AsadNeural", "Asad (Urdu PK)", "Male", AppLanguage.URDU),

        // Bengali
        VoiceOption("bn-IN-TanishaaNeural", "Tanishaa (Bengali IN)", "Female", AppLanguage.BENGALI),
        VoiceOption("bn-IN-BashkarNeural", "Bashkar (Bengali IN)", "Male", AppLanguage.BENGALI),
        VoiceOption("bn-BD-NabanitaNeural", "Nabanita (Bengali BD)", "Female", AppLanguage.BENGALI),
        VoiceOption("bn-BD-PradeepNeural", "Pradeep (Bengali BD)", "Male", AppLanguage.BENGALI),

        // English
        VoiceOption("en-IN-NeerjaNeural", "Neerja (English IN)", "Female", AppLanguage.ENGLISH),
        VoiceOption("en-IN-PrabhatNeural", "Prabhat (English IN)", "Male", AppLanguage.ENGLISH),
        VoiceOption("en-US-AriaNeural", "Aria (English US)", "Female", AppLanguage.ENGLISH),
        VoiceOption("en-US-AndrewNeural", "Andrew (English US)", "Male", AppLanguage.ENGLISH)
    )

    val spacePresets = listOf(
        SpacePreset(
            label = "Chatterbox Multilingual",
            url = "https://resembleai-chatterbox-multilingual-tts.hf.space",
            needsRefText = false
        ),
        SpacePreset(
            label = "AI4Bharat IndicF5",
            url = "https://ai4bharat-indicf5.hf.space",
            needsRefText = true
        )
    )

    fun voicesFor(language: AppLanguage): List<VoiceOption> {
        return onlineVoices.filter { it.language == language }
    }
}
