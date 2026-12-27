package com.valera

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.valera.BuildConfig

/**
 * Runtime configuration.
 *
 * - Compile-time defaults come from GitHub Secrets / local.properties (injected into BuildConfig).
 * - The user can also enter keys at runtime in the app UI; those override the compile-time values
 *   and are stored in private app preferences on the device.
 */
object Config {

    private lateinit var prefs: SharedPreferences

    var geminiApiKey: String = ""
        private set
    var googleTtsApiKey: String = ""
        private set
    var elevenLabsApiKey: String = ""
        private set
    var googleSearchApiKey: String = ""
        private set
    var googleSearchEngineId: String = ""
        private set
    var githubApiToken: String = ""
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("valera_keys", Context.MODE_PRIVATE)
        geminiApiKey = load("GEMINI_API_KEY", BuildConfig.GEMINI_API_KEY)
        googleTtsApiKey = load("GOOGLE_TTS_API_KEY", BuildConfig.GOOGLE_TTS_API_KEY)
        elevenLabsApiKey = load("ELEVENLABS_API_KEY", BuildConfig.ELEVENLABS_API_KEY)
        googleSearchApiKey = load("GOOGLE_SEARCH_API_KEY", BuildConfig.GOOGLE_SEARCH_API_KEY)
        googleSearchEngineId = load("GOOGLE_SEARCH_ENGINE_ID", BuildConfig.GOOGLE_SEARCH_ENGINE_ID)
        githubApiToken = load("GITHUB_API_TOKEN", BuildConfig.GITHUB_API_TOKEN)
    }

    private fun load(prefKey: String, buildConfigValue: String): String {
        val fromPrefs = prefs.getString(prefKey, "") ?: ""
        return fromPrefs.ifBlank { buildConfigValue }
    }

    fun getKey(prefKey: String): String = prefs.getString(prefKey, "") ?: ""

    fun setKey(prefKey: String, value: String) {
        prefs.edit { putString(prefKey, value) }
        when (prefKey) {
            "GEMINI_API_KEY" -> geminiApiKey = value
            "GOOGLE_TTS_API_KEY" -> googleTtsApiKey = value
            "ELEVENLABS_API_KEY" -> elevenLabsApiKey = value
            "GOOGLE_SEARCH_API_KEY" -> googleSearchApiKey = value
            "GOOGLE_SEARCH_ENGINE_ID" -> googleSearchEngineId = value
            "GITHUB_API_TOKEN" -> githubApiToken = value
        }
    }

    // ---- Static configuration ----

    const val GEMINI_MODEL = "gemini-2.0-flash"
    const val WAKE_WORD = "валера"
    const val GITHUB_REPO = "zigorminsk-debug/Valera"

    // On-device LLM (MediaPipe-compatible Gemma). Optional / offline fallback.
    const val LOCAL_MODEL_URL =
        "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task?download=true"
    const val LOCAL_MODEL_FILENAME = "gemma3-1b-it-int4.task"

    // Offline speech recognition model (Vosk, small Russian).
    const val VOSK_MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip"
    const val VOSK_MODEL_DIR = "vosk-model-small-ru-0.22"

    // Google TTS human-like voice (WaveNet / Neural2).
    const val TTS_LANGUAGE = "ru-RU"
    const val TTS_VOICE_RU = "ru-RU-Wavenet-D"
}
