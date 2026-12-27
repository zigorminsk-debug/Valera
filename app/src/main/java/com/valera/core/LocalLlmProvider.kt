package com.valera.core

import android.content.Context
import com.valera.Config
import com.valera.ValeraState
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * On-device LLM (Gemma) via MediaPipe Tasks GenAI.
 * This is the offline fallback used when there is no Gemini key / no network.
 * The model file must be present at filesDir/<LOCAL_MODEL_FILENAME>; it can be
 * downloaded from the app settings (Large models are not bundled in the APK).
 */
class LocalLlmProvider(private val context: Context) {
    private var llm: LlmInference? = null
    private var initialized = false

    suspend fun ensureLoaded(): Boolean {
        if (initialized) return true
        return withContext(Dispatchers.IO) {
            val file = File(context.filesDir, Config.LOCAL_MODEL_FILENAME)
            if (!file.exists()) {
                ValeraState.log("Локальная модель не найдена: ${file.absolutePath}. Включите облако или скачайте модель в настройках.")
                return@withContext false
            }
            try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(file.absolutePath)
                    .setMaxTokens(1024)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build()
                llm = LlmInference.createFromOptions(context, options)
                initialized = true
                ValeraState.log("Локальная модель загружена.")
                true
            } catch (e: Exception) {
                ValeraState.log("Ошибка загрузки локальной модели: ${e.message}")
                false
            }
        }
    }

    fun generate(prompt: String): String {
        return try {
            llm?.generateResponse(prompt) ?: "Локальная модель недоступна."
        } catch (e: Exception) {
            "Ошибка локальной модели: ${e.message}"
        }
    }

    fun close() {
        try {
            llm?.close()
        } catch (_: Exception) {
        }
        llm = null
        initialized = false
    }
}
