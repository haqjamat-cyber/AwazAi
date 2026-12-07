# AwazAI v6

100% Free & Human-Quality AI Voice Generator & Voice Cloning Native Android App (Kotlin + Jetpack Compose).

## What's New in v6
- **Full-Script Clean Audio Stitcher (`AudioStitcher.kt`):** Decodes all MP3/WAV chunks via Android `MediaExtractor` + `MediaCodec` to a unified 24 kHz mono WAV with an exact RIFF header — fixes early cut-off completely for both TTS and Voice Cloning.
- **Ultra-Realistic Human AI APIs (Optional in Settings):** Built-in support for **ElevenLabs**, **Sarvam AI (Indian accents)**, **Fish Audio**, and **Hugging Face Token (daily quota reset)**.
- **Free Realistic Kokoro-82M Fallback:** Added open-source Kokoro-82M neural voices before falling back to online/offline backup.
- **Zero-Friction Voice Cloning:** Defaults to Free HF Models (`Chatterbox Multilingual AI`, `IndicF5`, `XTTS-v2`) with automatic long-script chunking & merging.
