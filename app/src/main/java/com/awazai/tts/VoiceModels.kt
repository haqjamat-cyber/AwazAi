package com.awazai.tts

enum class ClonePreset(
    val title: String,
    val subtitle: String,
    val similarity: Float,
    val expressiveness: Float,
    val makhrajCrispness: Float
) {
    EXACT_MATCH(
        title = "Exact Match",
        subtitle = "Same awaaz",
        similarity = 0.88f,
        expressiveness = 0.42f,
        makhrajCrispness = 0.82f
    ),
    NATURAL(
        title = "Natural",
        subtitle = "Balanced",
        similarity = 0.76f,
        expressiveness = 0.55f,
        makhrajCrispness = 0.74f
    ),
    EXPRESSIVE(
        title = "Bayan",
        subtitle = "Deep & rich",
        similarity = 0.72f,
        expressiveness = 0.74f,
        makhrajCrispness = 0.80f
    )
}

enum class CloneBackend(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val defaultSpaceUrl: String
) {
    AUTO_SMART(
        id = "auto_smart",
        title = "Auto Smart Failover",
        subtitle = "Auto-schema detection + multi-server backup",
        badge = "BEST",
        defaultSpaceUrl = "https://resembleai-chatterbox-multilingual-tts.hf.space"
    ),
    HF_CHATTERBOX(
        id = "hf_chatterbox",
        title = "Chatterbox Multilingual",
        subtitle = "Exact voice match • Hindi, Urdu, Arabic, English",
        badge = "EXACT",
        defaultSpaceUrl = "https://resembleai-chatterbox-multilingual-tts.hf.space"
    ),
    HF_INDICF5(
        id = "hf_indicf5",
        title = "IndicF5 Indian AI",
        subtitle = "Natural Hindi, Bengali, Tamil, Marathi, Gujarati",
        badge = "INDIAN",
        defaultSpaceUrl = "https://ai4bharat-indicf5.hf.space"
    ),
    HF_F5TTS(
        id = "hf_f5tts",
        title = "F5-TTS Zero-Shot",
        subtitle = "Fast realistic cloning with auto-transcription",
        badge = "FAST",
        defaultSpaceUrl = "https://mrfakename-e2-f5-tts.hf.space"
    ),
    HF_XTTS(
        id = "hf_xtts",
        title = "XTTS-v2 Multilingual",
        subtitle = "Classic multilingual voice cloning backup",
        badge = "BACKUP",
        defaultSpaceUrl = "https://coqui-xtts.hf.space"
    ),
    COLAB_CUSTOM(
        id = "colab_custom",
        title = "Colab Unlimited GPU",
        subtitle = "100% Free T4 GPU • Unlimited Script • Exact Match",
        badge = "UNLIMITED",
        defaultSpaceUrl = ""
    );

    companion object {
        fun fromId(id: String?): CloneBackend =
            entries.firstOrNull { it.id == id } ?: COLAB_CUSTOM
    }
}

data class LanguageOption(
    val code: String,
    val name: String,
    val nativeName: String,
    val tag: String,
    val sampleText: String,
    val cloneLangCode: String
)

data class VoiceProfile(
    val id: String,
    val name: String,
    val tag: String = "Personal",
    val filePath: String,
    val durationSec: Int = 10,
    val isCleanedHd: Boolean = true,
    val sampleTranscript: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class GeneratedAudioItem(
    val id: String,
    val title: String,
    val voiceLabel: String,
    val filePath: String,
    val partsCount: Int = 1,
    val createdAt: Long = System.currentTimeMillis()
)

object VoiceCatalog {

    val voiceTags = listOf("Personal", "Bayan / Urdu", "Arabic / Qirat", "Storytelling", "Custom")

    val languages = listOf(
        LanguageOption(
            code = "hi",
            name = "Hindi / Hindustani",
            nativeName = "हिन्दी (नुक़्ता व साफ़ मख़रज)",
            tag = "HI",
            sampleText = "अस्सलामु अलैकुम! आवाज़ एआई में आपका ख़ैर-मक़दम है। अब आप अपनी ख़ुद की असली आवाज़ में जितना चाहें लंबा ऑडियो बना सकते हैं।",
            cloneLangCode = "hi"
        ),
        LanguageOption(
            code = "ur",
            name = "Urdu",
            nativeName = "اردو (صاف تلفظ اور مخارج)",
            tag = "UR",
            sampleText = "اَلسَّلَامُ عَلَیْکُمْ! آواز اے آئی میں خوش آمدید۔ اب آپ اپنی بالکل اصلی آواز میں جتنا چاہیں لمبا آڈیو بنا سکتے ہیں۔",
            cloneLangCode = "ar"
        ),
        LanguageOption(
            code = "ar",
            name = "Arabic",
            nativeName = "العربية (مع الحركات والمخارج)",
            tag = "AR",
            sampleText = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ. مَرْحَباً بِكُمْ فِي تَطْبِيقِ آوَازَ الذَّكِيِّ لِاسْتِنْسَاخِ الْأَصْوَاتِ بِدِقَّةٍ وَمَخَارِجَ وَاضِحَةٍ.",
            cloneLangCode = "ar"
        ),
        LanguageOption(
            code = "en",
            name = "English",
            nativeName = "Natural English",
            tag = "EN",
            sampleText = "Welcome to AwazAI. Save your voice once, select it anytime, and generate unlimited realistic audio with crystal clear pronunciation.",
            cloneLangCode = "en"
        ),
        LanguageOption(
            code = "bn",
            name = "Bengali",
            nativeName = "বাংলা (পরিষ্কার উচ্চারণ)",
            tag = "BN",
            sampleText = "আসসালামু আলাইকুম! আওয়াজ এআই-তে আপনাকে স্বাগতম। এখন আপনার নিজের আসল কণ্ঠে যত ইচ্ছা লম্বা অডিও তৈরি করুন।",
            cloneLangCode = "bn"
        ),
        LanguageOption(
            code = "tr",
            name = "Turkish",
            nativeName = "Türkçe",
            tag = "TR",
            sampleText = "Merhaba! AwazAI ile kendi sesinizi bir kez kaydedin ve istediğiniz kadar gerçekçi ses oluşturun.",
            cloneLangCode = "tr"
        ),
        LanguageOption(
            code = "mr",
            name = "Marathi",
            nativeName = "मराठी",
            tag = "MR",
            sampleText = "नमस्कार! आवाज एआय मध्ये आपले स्वागत आहे.",
            cloneLangCode = "hi"
        ),
        LanguageOption(
            code = "ta",
            name = "Tamil",
            nativeName = "தமிழ்",
            tag = "TA",
            sampleText = "வணக்கம்! ஆவாஸ் ஏஐ செயலிக்கு உங்களை வரவேற்கிறோம்.",
            cloneLangCode = "ta"
        ),
        LanguageOption(
            code = "te",
            name = "Telugu",
            nativeName = "తెలుగు",
            tag = "TE",
            sampleText = "నమస్కారం! ఆవాజ్ ఏఐ లోకి స్వాగతం.",
            cloneLangCode = "te"
        ),
        LanguageOption(
            code = "gu",
            name = "Gujarati",
            nativeName = "ગુજરાતી",
            tag = "GU",
            sampleText = "નમસ્તે! આવાઝ એઆઈ માં તમારું સ્વાગત છે.",
            cloneLangCode = "gu"
        )
    )
}
