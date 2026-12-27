package com.valera.core

import com.valera.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Cloud LLM via the Gemini REST API (with optional Google Search grounding). */
class GeminiProvider {

    suspend fun generate(
        system: String,
        history: List<ChatMessage>,
        userPrompt: String,
        useSearch: Boolean
    ): String = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${Config.GEMINI_MODEL}" +
            ":generateContent"

        val contents = JSONArray()
        for (m in history) {
            contents.put(
                JSONObject().apply {
                    put("role", if (m.role == Role.USER) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", m.text)))
                }
            )
        }
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
            }
        )

        val root = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", system)))
            })
            put("contents", contents)
            if (useSearch) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.7)
                put("maxOutputTokens", 1024)
                put("topP", 0.9)
                put("topK", 40)
            })
        }

        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", Config.geminiApiKey)
            .post(root.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val resp = Network.client.newCall(req).execute()
        val body = resp.body?.string().orEmpty()
        parse(body)
    }

    private fun parse(body: String): String {
        return try {
            val obj = JSONObject(body)
            if (obj.has("error")) {
                return "Ошибка: ${obj.getJSONObject("error").optString("message", "неизвестно")}"
            }
            val candidates = obj.getJSONArray("candidates")
            val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.getJSONObject(i).optString("text", ""))
                }
            }
        } catch (e: Exception) {
            "Не удалось разобрать ответ модели: ${e.message}"
        }
    }
}
