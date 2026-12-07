# AwazAI v7

Dedicated, Unlimited AI Voice Cloning Android App (Kotlin + Jetpack Compose) with Saved Voice Vault, Auto Audio Preprocessor, Full-Script Merger, and Makhraj Guard.

## What's New in v7
- **Pure Voice Cloning Focus:** Removed robotic standard TTS and paid API clutter; redesigned cleanly around **Clone**, **My Voices (Unlimited Vault)**, and **Library**.
- **Unlimited Saved Voice Vault:** Record or import unlimited voices, automatically cleaned & normalized to 24kHz mono WAV (`AudioStitcher.preprocessReferenceAudio`), name/tag/edit them, and reuse any saved voice anytime with 1 tap.
- **Makhraj Guard (`MakhrajHelper.kt`):** Auto-protects Urdu/Hindi Nukta words (`क़ ख़ ग़ ज़ फ़`), preserves Arabic Tashkeel/Harakaat (`َ ِ ُ ّ ْ`), auto-matches script & language code, and provides one-tap Makhraj chips + crisp articulation tuning.
- **Unlimited Script Merging + Smart Failover:** Splits long scripts at natural sentence pauses, auto-fails over across free cloning engines (`Chatterbox` / `XTTS-v2` / `IndicF5`), and merges all parts into one seamless WAV file.
