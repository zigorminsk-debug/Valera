package com.valera.skills

import com.valera.core.LlmManager

/**
 * "Self-learning via Google AI search" — routes the query to Gemini with the
 * google_search grounding tool so the answer is based on live web results.
 */
class WebSearchSkill(private val llm: LlmManager) : Skill {
    override val name = "WebSearch"
    private val re = Regex("""(найди|поищи|узнай|загугли|погугли|google|web)\s+(.+)""", RegexOption.IGNORE_CASE)
    override fun canHandle(text: String) = re.containsMatchIn(text)
    override suspend fun execute(text: String): String {
        val q = re.find(text)?.groupValues?.get(2)?.trim() ?: text
        return llm.webSearch(q)
    }
}
