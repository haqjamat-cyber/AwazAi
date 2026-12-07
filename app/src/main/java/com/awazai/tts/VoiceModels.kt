package com.awazai.tts

enum class VoiceGender(val label: String) {
    FEMALE("Female"),
    MALE("Male")
}

enum class TtsEngineMode(val id: String, val title: String, val subtitle: String, val badge: String) {
    AUTO_SMART(
        id = "auto",
        title = "Auto Smart (Best Quality)",
        subtitle = "Active API Key -> Microsoft Neural -> Kokoro-82M -> Backup",
        badge = "SMART"
    ),
    ELEVENLABS_API(
        id = "elevenlabs",
        title = "ElevenLabs Human AI",
        subtitle = "Ultra-Realistic Human Voice (API Key in Settings)",
        badge = "REALISTIC"
    ),
    SARVAM_API(
        id = "sarvam",
        title = "Sarvam AI (Indian)",
        subtitle = "Natural Desi Hindi, Hinglish, Bengali & Indian Accents",
        badge = "INDIAN"
    ),
    FISH_AUDIO_API(
        id = "fish",
        title = "Fish Audio AI",
        subtitle = "Expressive Multilingual Voice & Custom Voice IDs",
        badge = "EXPRESSIVE"
    ),
    ONLINE_ONLY(
        id = "online",
        title = "Free Online Neural Only",
        subtitle = "Microsoft Neural + Free Kokoro-82M (No API Key Needed)",
        badge = "FREE"
    ),
    OFFLINE_DEVICE(
        id = "offline",
        title = "Offline Built-in Voice",
        subtitle = "100% Offline Device Engine (Full Unlimited Script)",
        badge = "OFFLINE"
    );

    companion object {
        fun fromId(id: String?): TtsEngineMode =
            entries.firstOrNull { it.id == id } ?: AUTO_SMART
    }
}

data class ApiCredentials(
    val elevenLabsKey: String = "",
    val elevenLabsVoiceId: String = "",
    val sarvamApiKey: String = "",
    val fishApiKey: String = "",
    val fishReferenceId: String = "",
    val hfToken: String = ""
) {
    val hasElevenLabs: Boolean get() = elevenLabsKey.trim().isNotBlank()
    val hasSarvam: Boolean get() = sarvamApiKey.trim().isNotBlank()
    val hasFish: Boolean get() = fishApiKey.trim().isNotBlank()
    val hasHfToken: Boolean get() = hfToken.trim().isNotBlank()
    val activeCount: Int get() = listOf(hasElevenLabs, hasSarvam, hasFish, hasHfToken).count { it }
}

data class LanguageOption(
    val code: String,
    val name: String,
    val nativeName: String,
    val tag: String,
    val sampleText: String,
    val cloneLangCode: String,
    val googleTtsCode: String,
    val sarvamCode: String
)

data class NeuralVoice(
    val shortName: String,
    val displayName: String,
    val languageCode: String,
    val locale: String,
    val gender: VoiceGender,
    val style: String,
    val isMultilingual: Boolean = false
)

enum class CloneBackend(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val defaultSpaceUrl: String
) {
    HF_CHATTERBOX(
        id = "hf_chatterbox",
        title = "Chatterbox Multilingual AI",
        subtitle = "Zero-shot Realistic Clone (Hindi, Urdu, English, Arabic)",
        badge = "FREE HF",
        defaultSpaceUrl = "https://resembleai-chatterbox-multilingual-tts.hf.space"
    ),
    HF_INDICF5(
        id = "hf_indicf5",
        title = "IndicF5 Indian AI",
        subtitle = "Natural Hindi, Bengali, Tamil, Marathi & Indian Accents",
        badge = "INDIAN",
        defaultSpaceUrl = "https://ai4bharat-indicf5.hf.space"
    ),
    HF_XTTS(
        id = "hf_xtts",
        title = "XTTS-v2 Multilingual",
        subtitle = "Classic Realistic Multilingual Voice Cloning",
        badge = "FREE HF",
        defaultSpaceUrl = "https://coqui-xtts.hf.space"
    ),
    COLAB_ULTRA(
        id = "colab_ultra",
        title = "Colab Ultra-HD Server",
        subtitle = "100% Exact Realistic Clone • Unlimited Length • Zero Queue",
        badge = "COLAB",
        defaultSpaceUrl = ""
    )
}

data class VoiceProfile(
    val id: String,
    val name: String,
    val filePath: String,
    val sampleTranscript: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class GeneratedAudioItem(
    val id: String,
    val title: String,
    val voiceLabel: String,
    val filePath: String,
    val isClone: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)

object VoiceCatalog {

    val languages = listOf(
        LanguageOption(
            code = "hi",
            name = "Hindi",
            nativeName = "हिन्दी (भारत)",
            tag = "IN",
            sampleText = "नमस्ते! आवाज़ एआई में आपका स्वागत है। यह सौ प्रतिशत फ्री और एकदम असली जैसी एआई आवाज़ है।",
            cloneLangCode = "hi",
            googleTtsCode = "hi",
            sarvamCode = "hi-IN"
        ),
        LanguageOption(
            code = "ur",
            name = "Urdu",
            nativeName = "اردو (ہندوستان / پاکستان)",
            tag = "UR",
            sampleText = "السلام علیکم! آواز اے آئی میں خوش آمدید۔ یہ بالکل قدرتی اور حقیقت پسندانہ اے آئی آواز ہے۔",
            cloneLangCode = "hi",
            googleTtsCode = "ur",
            sarvamCode = "hi-IN"
        ),
        LanguageOption(
            code = "bn",
            name = "Bengali",
            nativeName = "বাংলা (ভারত / বাংলাদেশ)",
            tag = "BN",
            sampleText = "নমস্কার! আওয়াজ এআই-তে আপনাকে স্বাগতম। এটি সম্পূর্ণ ফ্রি এবং একদম বাস্তবসম্মত এআই ভয়েস।",
            cloneLangCode = "bn",
            googleTtsCode = "bn",
            sarvamCode = "bn-IN"
        ),
        LanguageOption(
            code = "en-in",
            name = "English (India)",
            nativeName = "Indian English",
            tag = "IN",
            sampleText = "Welcome to AwazAI! Generate unlimited, realistic human voices directly from your phone.",
            cloneLangCode = "en",
            googleTtsCode = "en",
            sarvamCode = "en-IN"
        ),
        LanguageOption(
            code = "en-global",
            name = "English (US / UK)",
            nativeName = "Global English",
            tag = "EN",
            sampleText = "Experience clear artificial intelligence voice synthesis with natural pronunciation and emotion.",
            cloneLangCode = "en",
            googleTtsCode = "en",
            sarvamCode = "en-IN"
        ),
        LanguageOption(
            code = "ar",
            name = "Arabic",
            nativeName = "العربية",
            tag = "AR",
            sampleText = "مرحباً بكم في تطبيق آواز الذكي لتوليد الأصوات الطبيعية بدقة عالية.",
            cloneLangCode = "ar",
            googleTtsCode = "ar",
            sarvamCode = "en-IN"
        ),
        LanguageOption(
            code = "fa",
            name = "Persian",
            nativeName = "فارسی",
            tag = "FA",
            sampleText = "سلام! به آواز هوشمند خوش آمدید. این یک صدای طبیعی و باکیفیت است.",
            cloneLangCode = "ar",
            googleTtsCode = "fa",
            sarvamCode = "en-IN"
        ),
        LanguageOption(
            code = "tr",
            name = "Turkish",
            nativeName = "Türkçe",
            tag = "TR",
            sampleText = "Merhaba! AwazAI uygulamasına hoş geldiniz. Sınırsız ve gerçekçi sesler oluşturun.",
            cloneLangCode = "tr",
            googleTtsCode = "tr",
            sarvamCode = "en-IN"
        ),
        LanguageOption(
            code = "mr",
            name = "Marathi",
            nativeName = "मराठी",
            tag = "MR",
            sampleText = "नमस्कार! आवाज एआय मध्ये आपले स्वागत आहे.",
            cloneLangCode = "hi",
            googleTtsCode = "mr",
            sarvamCode = "mr-IN"
        ),
        LanguageOption(
            code = "ta",
            name = "Tamil",
            nativeName = "தமிழ்",
            tag = "TA",
            sampleText = "வணக்கம்! ஆவாஸ் ஏஐ செயலிக்கு உங்களை வரவேற்கிறோம்.",
            cloneLangCode = "ta",
            googleTtsCode = "ta",
            sarvamCode = "ta-IN"
        ),
        LanguageOption(
            code = "te",
            name = "Telugu",
            nativeName = "తెలుగు",
            tag = "TE",
            sampleText = "నమస్కారం! ఆవాజ్ ఏఐ లోకి స్వాగతం.",
            cloneLangCode = "te",
            googleTtsCode = "te",
            sarvamCode = "te-IN"
        ),
        LanguageOption(
            code = "gu",
            name = "Gujarati",
            nativeName = "ગુજરાતી",
            tag = "GU",
            sampleText = "નમસ્તે! આવાઝ એઆઈ માં તમારું સ્વાગત છે.",
            cloneLangCode = "gu",
            googleTtsCode = "gu",
            sarvamCode = "gu-IN"
        )
    )

    private val multilingualProVoices = listOf(
        NeuralVoice("en-US-AvaMultilingualNeural", "Ava Pro", "multi", "en-US", VoiceGender.FEMALE, "Ultra-HD • Natural", true),
        NeuralVoice("en-US-AndrewMultilingualNeural", "Andrew Pro", "multi", "en-US", VoiceGender.MALE, "Ultra-HD • Warm", true),
        NeuralVoice("en-US-EmmaMultilingualNeural", "Emma Pro", "multi", "en-US", VoiceGender.FEMALE, "Soft • Storytelling", true),
        NeuralVoice("en-US-BrianMultilingualNeural", "Brian Pro", "multi", "en-US", VoiceGender.MALE, "Deep • Documentary", true),
        NeuralVoice("de-DE-SeraphinaMultilingualNeural", "Seraphina Pro", "multi", "de-DE", VoiceGender.FEMALE, "HD • Smooth", true),
        NeuralVoice("de-DE-FlorianMultilingualNeural", "Florian Pro", "multi", "de-DE", VoiceGender.MALE, "Crisp • Expressive", true),
        NeuralVoice("fr-FR-VivienneMultilingualNeural", "Vivienne Pro", "multi", "fr-FR", VoiceGender.FEMALE, "Elegant • Calm", true),
        NeuralVoice("fr-FR-RemyMultilingualNeural", "Remy Pro", "multi", "fr-FR", VoiceGender.MALE, "Dynamic • Energetic", true)
    )

    val nativeVoices = listOf(
        NeuralVoice("hi-IN-SwaraNeural", "Swara", "hi", "hi-IN", VoiceGender.FEMALE, "Warm • Natural Hindi"),
        NeuralVoice("hi-IN-MadhurNeural", "Madhur", "hi", "hi-IN", VoiceGender.MALE, "Deep • Clear Hindi"),

        NeuralVoice("ur-IN-GulNeural", "Gul (India)", "ur", "ur-IN", VoiceGender.FEMALE, "Poetic • Indian Urdu"),
        NeuralVoice("ur-IN-SalmanNeural", "Salman (India)", "ur", "ur-IN", VoiceGender.MALE, "Calm • Indian Urdu"),
        NeuralVoice("ur-PK-UzmaNeural", "Uzma (PK)", "ur", "ur-PK", VoiceGender.FEMALE, "Expressive • Urdu"),
        NeuralVoice("ur-PK-AsadNeural", "Asad (PK)", "ur", "ur-PK", VoiceGender.MALE, "Rich • Narrative Urdu"),

        NeuralVoice("bn-IN-TanishaaNeural", "Tanishaa (IN)", "bn", "bn-IN", VoiceGender.FEMALE, "Sweet • Indian Bengali"),
        NeuralVoice("bn-IN-BashkarNeural", "Bashkar (IN)", "bn", "bn-IN", VoiceGender.MALE, "Clear • Indian Bengali"),
        NeuralVoice("bn-BD-NabanitaNeural", "Nabanita (BD)", "bn", "bn-BD", VoiceGender.FEMALE, "Warm • Bangladeshi"),
        NeuralVoice("bn-BD-PradeepNeural", "Pradeep (BD)", "bn", "bn-BD", VoiceGender.MALE, "Deep • Bangladeshi"),

        NeuralVoice("en-IN-NeerjaNeural", "Neerja", "en-in", "en-IN", VoiceGender.FEMALE, "Natural • Indian"),
        NeuralVoice("en-IN-NeerjaExpressiveNeural", "Neerja Expressive", "en-in", "en-IN", VoiceGender.FEMALE, "Lively • Conversational"),
        NeuralVoice("en-IN-PrabhatNeural", "Prabhat", "en-in", "en-IN", VoiceGender.MALE, "Professional • Indian"),

        NeuralVoice("en-US-AriaNeural", "Aria (US)", "en-global", "en-US", VoiceGender.FEMALE, "Conversational • Clear"),
        NeuralVoice("en-US-JennyNeural", "Jenny (US)", "en-global", "en-US", VoiceGender.FEMALE, "Friendly • Assistant"),
        NeuralVoice("en-US-MichelleNeural", "Michelle (US)", "en-global", "en-US", VoiceGender.FEMALE, "Pleasant • Smooth"),
        NeuralVoice("en-US-GuyNeural", "Guy (US)", "en-global", "en-US", VoiceGender.MALE, "News • Documentary"),
        NeuralVoice("en-US-ChristopherNeural", "Christopher (US)", "en-global", "en-US", VoiceGender.MALE, "Deep • Authority"),
        NeuralVoice("en-US-EricNeural", "Eric (US)", "en-global", "en-US", VoiceGender.MALE, "Confident • Rational"),
        NeuralVoice("en-US-RogerNeural", "Roger (US)", "en-global", "en-US", VoiceGender.MALE, "Energetic • Lively"),
        NeuralVoice("en-US-SteffanNeural", "Steffan (US)", "en-global", "en-US", VoiceGender.MALE, "Mature • Calm"),
        NeuralVoice("en-GB-SoniaNeural", "Sonia (UK)", "en-global", "en-GB", VoiceGender.FEMALE, "British • Polished"),
        NeuralVoice("en-GB-LibbyNeural", "Libby (UK)", "en-global", "en-GB", VoiceGender.FEMALE, "British • Warm"),
        NeuralVoice("en-GB-RyanNeural", "Ryan (UK)", "en-global", "en-GB", VoiceGender.MALE, "British • Crisp"),
        NeuralVoice("en-GB-ThomasNeural", "Thomas (UK)", "en-global", "en-GB", VoiceGender.MALE, "British • Narrator"),
        NeuralVoice("en-AU-NatashaNeural", "Natasha (AU)", "en-global", "en-AU", VoiceGender.FEMALE, "Australian • Clear"),
        NeuralVoice("en-AU-WilliamNeural", "William (AU)", "en-global", "en-AU", VoiceGender.MALE, "Australian • Rich"),

        NeuralVoice("ar-SA-ZariyahNeural", "Zariyah (SA)", "ar", "ar-SA", VoiceGender.FEMALE, "Classical • Clear"),
        NeuralVoice("ar-SA-HamedNeural", "Hamed (SA)", "ar", "ar-SA", VoiceGender.MALE, "Deep • Saudi Arabic"),
        NeuralVoice("ar-EG-SalmaNeural", "Salma (EG)", "ar", "ar-EG", VoiceGender.FEMALE, "Warm • Egyptian"),
        NeuralVoice("ar-EG-ShakirNeural", "Shakir (EG)", "ar", "ar-EG", VoiceGender.MALE, "Broadcast • Egyptian"),
        NeuralVoice("ar-AE-FatimaNeural", "Fatima (UAE)", "ar", "ar-AE", VoiceGender.FEMALE, "Modern • Gulf"),
        NeuralVoice("ar-AE-HamdanNeural", "Hamdan (UAE)", "ar", "ar-AE", VoiceGender.MALE, "Clear • Gulf"),

        NeuralVoice("fa-IR-DilaraNeural", "Dilara", "fa", "fa-IR", VoiceGender.FEMALE, "Smooth • Persian"),
        NeuralVoice("fa-IR-FaridNeural", "Farid", "fa", "fa-IR", VoiceGender.MALE, "Deep • Persian"),

        NeuralVoice("tr-TR-EmelNeural", "Emel", "tr", "tr-TR", VoiceGender.FEMALE, "Natural • Turkish"),
        NeuralVoice("tr-TR-AhmetNeural", "Ahmet", "tr", "tr-TR", VoiceGender.MALE, "Clear • Turkish"),

        NeuralVoice("mr-IN-AarohiNeural", "Aarohi", "mr", "mr-IN", VoiceGender.FEMALE, "Natural • Marathi"),
        NeuralVoice("mr-IN-ManoharNeural", "Manohar", "mr", "mr-IN", VoiceGender.MALE, "Deep • Marathi"),
        NeuralVoice("ta-IN-PallaviNeural", "Pallavi", "ta", "ta-IN", VoiceGender.FEMALE, "Natural • Tamil"),
        NeuralVoice("ta-IN-ValluvarNeural", "Valluvar", "ta", "ta-IN", VoiceGender.MALE, "Rich • Tamil"),
        NeuralVoice("te-IN-ShrutiNeural", "Shruti", "te", "te-IN", VoiceGender.FEMALE, "Smooth • Telugu"),
        NeuralVoice("te-IN-MohanNeural", "Mohan", "te", "te-IN", VoiceGender.MALE, "Clear • Telugu"),
        NeuralVoice("gu-IN-DhwaniNeural", "Dhwani", "gu", "gu-IN", VoiceGender.FEMALE, "Warm • Gujarati"),
        NeuralVoice("gu-IN-NiranjanNeural", "Niranjan", "gu", "gu-IN", VoiceGender.MALE, "Clear • Gujarati")
    )

    fun voicesForLanguage(langCode: String): List<NeuralVoice> {
        val native = nativeVoices.filter { it.languageCode == langCode }
        val pro = multilingualProVoices.map { it.copy(languageCode = langCode) }
        return native + pro
    }
}
