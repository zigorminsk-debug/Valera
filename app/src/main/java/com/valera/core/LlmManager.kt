package com.valera.core

import android.content.Context
import com.valera.Config
import com.valera.ValeraState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Orchestrates the hybrid LLM: Gemini (cloud, grounded with Google Search) as primary,
 * on-device Gemma (MediaPipe) as offline fallback.
 *
 * "Self-learning via Google AI search" is implemented here as Retrieval-Augmented Generation:
 * when a query needs fresh information, Gemini is called with the google_search tool and answers
 * are grounded in live web results, then remembered in the conversation memory.
 */
class LlmManager(private val context: Context) {
    private val gemini = GeminiProvider()
    private val local = LocalLlmProvider(context)
    private val memory = ConversationMemory(context)
    private val mutex = Mutex()

    private val systemPrompt = """
        Ты — Валера, умный русскоязычный голосовой помощник.
        Отвечай кратко, естественно, живо. Соблюдай падежи, пунктуацию и интонации устной речи.
        Если нужна свежая информация из интернета — используй поиск.
        Помни контекст нашего разговора.
    """.trimIndent()

    suspend fun respond(userText: String): String = mutex.withLock {
        val history = memory.getHistory()
        val useSearch = needsSearch(userText)
        val answer = if (Config.geminiApiKey.isNotBlank() && Network.hasNetwork(context)) {
            try {
                gemini.generate(systemPrompt, history, userText, useSearch)
            } catch (e: Exception) {
                ValeraState.log("Gemini недоступен (${e.message}); локальная модель…")
                fallbackLocal(history, userText)
            }
        } else {
            fallbackLocal(history, userText)
        }
        memory.addTurn(userText, answer)
        answer
    }

    suspend fun webSearch(query: String): String = mutex.withLock {
        if (Config.geminiApiKey.isBlank() || !Network.hasNetwork(context)) {
            return@withLock "Для поиска нужен ключ Gemini и доступ в интернет."
        }
        try {
            gemini.generate(
                systemPrompt + "\nОтвечай, опираясь на свежие данные из интернета.",
                emptyList(),
                "Поиск: $query",
                true
            )
        } catch (e: Exception) {
            "Ошибка поиска: ${e.message}"
        }
    }

    private suspend fun fallbackLocal(history: List<ChatMessage>, userText: String): String {
        if (!local.ensureLoaded()) {
            return "Нет подключения к Gemini и локальная модель не загружена. " +
                "Добавьте ключ Gemini в настройках или скачайте локальную модель."
        }
        return withContext(Dispatchers.IO) {
            local.generate(buildLocalPrompt(history, userText))
        }
    }

    private fun buildLocalPrompt(history: List<ChatMessage>, userText: String): String {
        val sb = StringBuilder(systemPrompt).append("\n\n")
        for (m in history.takeLast(10)) {
            sb.append(if (m.role == Role.USER) "Пользователь: " else "Валера: ")
                .append(m.text).append("\n")
        }
        sb.append("Пользователь: ").append(userText).append("\nВалера:")
        return sb.toString()
    }

    private fun needsSearch(text: String): Boolean {
        val t = text.lowercase()
        val triggers = listOf(
            "кто", "что", "когда", "где", "почему", "сколько", "новост", "погод",
            "курс", "цена", "найди", "поиск", "актуальн", "сейчас", "сегодня",
            "последн", "как", "вики", "wikipedia", "загугли"
        )
        return triggers.any { t.contains(it) }
    }

    fun clearMemory() = memory.clear()

    fun close() = local.close()
}
