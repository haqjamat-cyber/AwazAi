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
        subtitle = "Bilkul wahi awaaz",
        similarity = 0.90f,
        expressiveness = 0.40f,
        makhrajCrispness = 0.85f
    ),
    NATURAL(
        title = "Natural",
        subtitle = "Saaf & balanced",
        similarity = 0.78f,
        expressiveness = 0.55f,
        makhrajCrispness = 0.75f
    ),
    EXPRESSIVE(
        title = "Bayan / Story",
        subtitle = "Asar-daar & deep",
        similarity = 0.72f,
        expressiveness = 0.75f,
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
        subtitle = "Best free model auto-select + backup agar server busy ho",
        badge = "BEST",
        defaultSpaceUrl = "https://resembleai-chatterbox-multilingual-tts.hf.space"
    ),
    HF_CHATTERBOX(
        id = "hf_chatterbox",
        title = "Chatterbox Multilingual AI",
        subtitle = "Exact voice match • Hindi, Urdu, Arabic, English, Turkish",
        badge = "EXACT",
        defaultSpaceUrl = "https://resembleai-chatterbox-multilingual-tts.hf.space"
    ),
    HF_INDICF5(
        id = "hf_indicf5",
        title = "IndicF5 Indian AI",
        subtitle = "Desi Indian accents • Hindi, Bengali, Tamil, Marathi, Gujarati",
        badge = "INDIAN",
        defaultSpaceUrl = "https://ai4bharat-indicf5.hf.space"
    ),
    HF_XTTS(
        id = "hf_xtts",
        title = "XTTS-v2 Multilingual",
        subtitle = "Smooth multilingual voice cloning backup (17+ languages)",
        badge = "BACKUP",
        defaultSpaceUrl = "https://coqui-xtts.hf.space"
    ),
    COLAB_CUSTOM(
        id = "colab_custom",
        title = "Custom / Colab Server",
        subtitle = "Apna private Colab/Cloudflare GPU URL (Optional)",
        badge = "CUSTOM",
        defaultSpaceUrl = ""
    );

    companion object {
        fun fromId(id: String?): CloneBackend =
            entries.firstOrNull { it.id == id } ?: AUTO_SMART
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
