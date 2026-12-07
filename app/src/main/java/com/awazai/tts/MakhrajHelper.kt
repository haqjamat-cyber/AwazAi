package com.awazai.tts

import java.text.Normalizer

data class PreparedMakhrajScript(
    val processedText: String,
    val effectiveLangCode: String,
    val detectedScriptLabel: String,
    val makhrajApplied: Boolean,
    val temperature: Double
)

object MakhrajHelper {

    // Common Urdu/Arabic-origin words in Hindi Devanagari whose Nukta (क़ ख़ ग़ ज़ फ़) protects proper Makhraj
    private val nuktaCorrections: List<Pair<String, String>> = listOf(
        "खुदा" to "ख़ुदा",
        "जिंदगी" to "ज़िंदगी",
        "जिन्दगी" to "ज़िन्दगी",
        "कुरान" to "क़ुरआन",
        "कुरआन" to "क़ुरआन",
        "आवाज" to "आवाज़",
        "आवाजों" to "आवाज़ों",
        "गलत" to "ग़लत",
        "गलती" to "ग़लती",
        "फर्ज" to "फ़र्ज़",
        "मखरज" to "मख़रज",
        "मखारिज" to "मख़ारिज",
        "जमीन" to "ज़मीन",
        "जरूरी" to "ज़रूरी",
        "जरूरत" to "ज़रूरत",
        "ज्यादा" to "ज़्यादा",
        "इजाजत" to "इजाज़त",
        "खिदमत" to "ख़िदमत",
        "खूबसूरत" to "ख़ूबसूरत",
        "खबर" to "ख़बर",
        "खास" to "ख़ास",
        "खत्म" to "ख़त्म",
        "नमाज" to "नमाज़",
        "रोजा" to "रोज़ा",
        "ताकत" to "ताक़त",
        "वक्त" to "वक़्त",
        "कीमत" to "क़ीमत",
        "किस्मत" to "क़िस्मत",
        "कदम" to "क़दम",
        "फायदा" to "फ़ायदा",
        "सिर्फ" to "सिर्फ़",
        "माफ" to "माफ़",
        "साफ" to "साफ़",
        "हकीकत" to "हक़ीक़त",
        "मजबूत" to "मज़बूत",
        "इंतजार" to "इंतज़ार",
        "तारीफ" to "तारीफ़",
        "जवाब" to "जवाब",
        "गुलाम" to "ग़ुलाम",
        "गरीब" to "ग़रीब",
        "इल्म" to "इल्म",
        "कबूल" to "क़बूल",
        "काफी" to "काफ़ी",
        "फैसला" to "फ़ैसला",
        "तफसील" to "तफ़सील",
        "जज्बा" to "जज़्बा",
        "नजर" to "नज़र",
        "हजरत" to "हज़रत",
        "अजीम" to "अज़ीम",
        "अजीज" to "अज़ीज़",
        "इज्जत" to "इज़्ज़त",
        "जुबान" to "ज़ुबान",
        "जबान" to "ज़बान",
        "बजार" to "बाज़ार",
        "बाजार" to "बाज़ार",
        "हजार" to "हज़ार",
        "खुश" to "ख़ुश",
        "खुशी" to "ख़ुशी",
        "ख्याल" to "ख़याल",
        "खयाल" to "ख़याल",
        "खामोश" to "ख़ामोश",
        "ख्वाब" to "ख़्वाब",
        "गुस्सा" to "ग़ुस्सा",
        "गैर" to "ग़ैर",
        "गौर" to "ग़ौर",
        "फरमान" to "फ़रमान",
        "फिक्र" to "फ़िक्र",
        "फर्क" to "फ़र्क़",
        "तर्क" to "तर्क",
        "हक" to "हक़"
    )

    val hindiNuktaChips = listOf("क़", "ख़", "ग़", "ज़", "फ़", "।", "...")
    val arabicHarakaatChips = listOf("َ", "ِ", "ُ", "ّ", "ْ", "ً", "،")

    fun detectScript(text: String): String {
        var arabicCount = 0
        var devanagariCount = 0
        var bengaliCount = 0
        var latinCount = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0600..0x06FF, in 0x0750..0x077F -> arabicCount++
                in 0x0900..0x097F -> devanagariCount++
                in 0x0980..0x09FF -> bengaliCount++
                in 0x0041..0x007A -> latinCount++
            }
        }
        return when {
            arabicCount >= devanagariCount && arabicCount >= bengaliCount && arabicCount > 2 -> "Arabic/Urdu"
            devanagariCount >= bengaliCount && devanagariCount > 2 -> "Devanagari"
            bengaliCount > 2 -> "Bengali"
            latinCount > 2 -> "English/Latin"
            else -> "Auto"
        }
    }

    fun prepareScript(
        rawText: String,
        selectedLang: LanguageOption,
        makhrajGuardEnabled: Boolean,
        makhrajCrispness: Float
    ): PreparedMakhrajScript {
        var text = rawText
            .replace("\r\n", "\n")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

        val detected = detectScript(text)

        // Ensure script & clone language code NEVER conflict!
        // e.g., If user pasted Arabic/Urdu script while Hindi was selected, route to "ar" so Arabic letters (ق خ غ ع ح ض ص ط ظ) are read accurately.
        val effectiveLang = when {
            detected == "Arabic/Urdu" -> "ar"
            detected == "Devanagari" -> "hi"
            detected == "Bengali" -> "bn"
            detected == "English/Latin" && selectedLang.cloneLangCode in listOf("ar", "hi", "bn") -> "en"
            else -> selectedLang.cloneLangCode
        }

        if (makhrajGuardEnabled) {
            if (detected == "Devanagari") {
                // Canonical NFC normalization for Devanagari + Nukta word protection
                text = Normalizer.normalize(text, Normalizer.Form.NFC)
                for ((plain, withNukta) in nuktaCorrections) {
                    val pattern = Regex("(?<![\\p{L}\\p{M}])${Regex.escape(plain)}(?![\\p{L}\\p{M}])")
                    text = pattern.replace(text, withNukta)
                }
            } else if (detected == "Arabic/Urdu") {
                // Preserve full Arabic Tashkeel/Harakaat and normalize punctuation pauses
                text = text
                    .replace("۔", ".")
                    .replace(",", "،")
            }

            // Ensure clean terminal punctuation so final syllable Makhraj isn't cut short
            val lastChar = text.lastOrNull()
            if (lastChar != null && lastChar !in listOf('.', '!', '?', '।', '؟', '۔')) {
                text += when (detected) {
                    "Devanagari" -> "।"
                    "Arabic/Urdu" -> "."
                    else -> "."
                }
            }
        }

        // Higher makhraj crispness -> lower sampling temperature (0.50–0.80) for clear, non-slurred articulation
        val temp = if (makhrajGuardEnabled) {
            (0.78 - makhrajCrispness.coerceIn(0f, 1f) * 0.28).coerceIn(0.48, 0.82)
        } else {
            0.80
        }

        return PreparedMakhrajScript(
            processedText = text,
            effectiveLangCode = effectiveLang,
            detectedScriptLabel = detected,
            makhrajApplied = makhrajGuardEnabled,
            temperature = temp
        )
    }

    fun getMakhrajTip(selectedLangCode: String, detectedScript: String): String {
        return when {
            selectedLangCode == "ar" || detectedScript == "Arabic/Urdu" ->
                "Makhraj Tip: Arabic/Urdu mein zabar-zer-pesh (َ ِ ُ ّ ْ) lagane se ق، خ، غ، ح، ع، ض ka makhraj bilkul saaf nikalta hai."
            selectedLangCode == "hi" || selectedLangCode == "ur" ->
                "Makhraj Guard ON: ख़ुदा, ज़िंदगी, क़ुरआन, फ़र्ज़, ग़लत jaise alfaaz ke nukte auto-protect honge. Pause ke liye (,) ya (...) lagayein."
            else ->
                "Makhraj Tip: Saaf pronunciation ke liye commas (,) aur full stop (.) lagayein aur 10–15 sec ki bina shor wali reference voice save karein."
        }
    }
}
